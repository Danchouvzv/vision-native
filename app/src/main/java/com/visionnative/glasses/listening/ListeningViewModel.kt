package com.visionnative.glasses.listening

import android.app.Application
import androidx.lifecycle.*
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.photos.PhotoStore
import com.visionnative.glasses.photos.MediaGalleryExporter
import com.visionnative.glasses.network.ServiceFailure
import com.visionnative.glasses.voice.RecordedClip
import com.visionnative.glasses.voice.TranscriptionReply
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import com.visionnative.glasses.util.Diagnostics

data class ListeningUi(val session:ListeningSession?=null,val sessions:List<ListeningSession> = emptyList(),val recording:Boolean=false,val transcribing:Boolean=false,val durationMs:Long=0,val peak:Int=0,val message:String="Open a Listening session",val feedbackIndex:Int=-1,val voicePhase:String="READY",val voicePurpose:String="ATTEMPT",val draft:String="",val feedbackBusy:Boolean=false,val transcriptPage:Int=0)
class ListeningViewModel(application:Application):AndroidViewModel(application){
    private val galleryExporter=MediaGalleryExporter(application)
    val configuration=CredentialVault(application)
    private val provisioning=CredentialProvisioner(configuration)
    val storage by lazy{ListeningStore(application.noBackupFilesDir)}
    private val preferences=application.getSharedPreferences("listening-view",0)
    private val api=ListeningClient(application,configuration)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val mutex=Mutex()
    private val mutable=MutableLiveData(ListeningUi())
    val ui:LiveData<ListeningUi> = mutable
    val state get()=mutable.value!!
    private var microphone:ContinuousRecorder?=null
    private var recordJob:Job?=null
    private var worker:Job?=null
    private var feedbackJob:Job?=null
    private var questionPhotos:PhotoStore?=null
    private var loading=false
    var visible=false;private set
    private var allowedSync=false
    fun status(text:String){mutable.value=state.copy(message=text)}
    val pending get()=state.session?.segments?.count{it.status!="DONE"} ?: 0
    fun photoStore()=questionPhotos ?: error("Listening session not loaded")
    fun open(){visible=true;if(state.session!=null){resumeSync();return};if(loading)return;loading=true;scope.launch{try{val all=withContext(Dispatchers.IO){storage.sessions()};val chosen=ListeningRules.chooseActive(all,preferences.getString("active",null)) ?: withContext(Dispatchers.IO){storage.create()};selectLoaded(chosen,all);status("LISTENING PRACTICE\nRecording retains a local WAV backup. Ready segments are uploaded to OpenAI directly while this section is open.")}
        catch(_:Exception){status("LISTENING STORAGE UNAVAILABLE — COLLECT LOGS")}finally{loading=false}}}
    private suspend fun selectLoaded(s:ListeningSession,all:List<ListeningSession>){
        preferences.edit().putString("active",s.id).apply()
        questionPhotos=withContext(Dispatchers.IO){storage.photos(s.id).also{it.load()}}
        mutable.value=ListeningUi(session=s,sessions=(all.filter{it.id!=s.id}+s).sortedByDescending{it.createdAt},durationMs=s.segments.sumOf{it.durationMs},message=if(s.interrupted)"RECOVERED SAVED AUDIO — TAP START TO CONTINUE" else if(s.audioProblem)"AUDIO BACKUP NEEDS RECOVERY — FILES RETAINED" else "SESSION READY",feedbackIndex=s.history.lastIndex)
        allowedSync=s.segments.isNotEmpty();resumeSync()
    }
    fun choose(id:String){if(state.recording||state.feedbackBusy)return;worker?.cancel();scope.launch{mutex.withLock{try{val s=withContext(Dispatchers.IO){storage.load(id)};selectLoaded(s,state.sessions)}catch(_:Exception){status("SESSION RECOVERY FAILED — AUDIO FILES RETAINED")}}}}
    fun newSession(){if(state.recording||state.feedbackBusy)return;worker?.cancel();scope.launch{mutex.withLock{try{val s=withContext(Dispatchers.IO){storage.create()};val all=withContext(Dispatchers.IO){storage.sessions()};selectLoaded(s,all)}catch(_:Exception){status("NEW SESSION FAILED — CHECK STORAGE / DELETE OLD SESSION")}}}}
    fun deleteSession(){if(state.recording||state.feedbackBusy)return;worker?.cancel();scope.launch{mutex.withLock{try{val id=state.session?.id ?: return@withLock;withContext(Dispatchers.IO){storage.delete(id)};val all=withContext(Dispatchers.IO){storage.sessions()};val next=all.firstOrNull() ?: withContext(Dispatchers.IO){storage.create()};selectLoaded(next,all);status("LISTENING SESSION DELETED")}
        catch(_:Exception){status("SESSION DELETE FAILED — RETRY")}}}}
    private suspend fun update(action:(ListeningSession)->ListeningSession){mutex.withLock{val s=state.session ?: return@withLock;val next=withContext(Dispatchers.IO){ListeningRules.validate(action(s)).also(storage::save)};mutable.value=state.copy(session=next,sessions=(state.sessions.filter{it.id!=next.id}+next).sortedByDescending{it.createdAt})}}
    fun startRecording(){
        if(state.recording||state.feedbackBusy||loading||recordJob?.isActive==true)return
        val s=state.session ?: return
        if(s.audioProblem){status("AUDIO BACKUP NEEDS RECOVERY — START A NEW SESSION; FILES KEPT");return}
        if(s.segments.sumOf{it.durationMs}>=ListeningRules.MAX_SECONDS*1000L){status("60-MINUTE LIMIT — START A NEW SESSION");return}
        microphone=ContinuousRecorder(getApplication());allowedSync=true
        mutable.value=state.copy(recording=true,peak=0,message="● RECORDING — MICROPHONE ON\n20-second transcript segments / local backup retained")
        recordJob=scope.launch{
            try{microphone!!.record(storage.audio(s.id),(s.segments.lastOrNull()?.index ?: -1)+1,s.segments.sumOf{it.durationMs},
                {segment->withContext(Dispatchers.Main){update{current->require(current.id==s.id);ListeningRules.append(current,segment)}}},
                {duration,peak->withContext(Dispatchers.Main){mutable.value=state.copy(durationMs=duration,peak=peak)}})}
            catch(e:CancellationException){throw e}
            catch(e:ServiceFailure){status(e.message ?: "RECORDING FAILED — AUDIO SAVED")}
            catch(_:Exception){status("RECORDING / STORAGE ERROR — SAVED AUDIO RETAINED")}
            finally{withContext(NonCancellable+Dispatchers.Main){microphone=null;mutable.value=state.copy(recording=false,peak=0,durationMs=state.session?.segments?.sumOf{it.durationMs} ?: state.durationMs);resumeSync()}}
        };resumeSync()
    }
    fun stopRecording(){microphone?.stop();if(state.recording)status("STOPPING MICROPHONE — SEALING AUDIO BACKUP")}
    fun activate(){visible=true;resumeSync()}
    fun resumeSync(){if(!visible||!allowedSync||worker?.isActive==true)return
        worker=scope.launch{try{while(isActive&&visible){
            val s=state.session
            if(s==null||!api.configured()||!api.connected()){if(s!=null&&s.segments.any{it.status!="DONE"})status(if(!api.configured())"OPENAI KEY NOT SET — LOCAL AUDIO SAVED" else "OFFLINE — LOCAL AUDIO SAVED / RETRYING");delay(5000);continue}
            val segment=ListeningRules.next(s,System.currentTimeMillis())
            if(segment==null){if(!state.recording&&pending==0)break;delay(2000);continue}
            mutable.value=state.copy(transcribing=true)
            try{Diagnostics.event("LISTENING_TRANSCRIPTION_START","index=${segment.index}");val reply=withTimeout(65000){api.transcribe(java.io.File(storage.audio(s.id),segment.file))}
                update{current->require(current.id==s.id);ListeningRules.commitTranscript(current,segment.index,reply.text,reply.text.isBlank())};Diagnostics.event("LISTENING_TRANSCRIPTION_DONE","index=${segment.index} characters=${reply.text.length}");status("SEGMENT ${segment.index+1} TRANSCRIBED — $pending PENDING")}
            catch(e:CancellationException){if(e is TimeoutCancellationException)update{current->current.copy(segments=current.segments.map{if(it.index==segment.index)ListeningRules.failed(it,System.currentTimeMillis(),"TIMEOUT")else it})}else throw e}
            catch(e:Exception){val code=(e as? ServiceFailure)?.code ?: "AUDIO_FILE";update{current->current.copy(segments=current.segments.map{if(it.index==segment.index)ListeningRules.failed(it,System.currentTimeMillis(),code)else it})};status((e as? ServiceFailure)?.message ?: "TRANSCRIPTION FAILED — AUDIO SAVED");if(code in setOf("AUTHENTICATION","ACCESS_DENIED","KEY_UNREADABLE","KEY_MISSING","TRANSCRIBE_MODEL","QUOTA_BILLING")){allowedSync=false;break}}
            finally{mutable.value=state.copy(transcribing=false)}
        }}catch(e:CancellationException){throw e}catch(_:Exception){status("TRANSCRIPTION QUEUE ERROR — AUDIO SAVED — RETRY")}finally{mutable.value=state.copy(transcribing=false)}}
    }
    fun retryTranscription(){if(state.session==null)return;scope.launch{try{update(ListeningRules::retry);allowedSync=true;resumeSync();status("TRANSCRIBING SAVED WAV FILES — COMPLETED SEGMENTS SKIPPED")}catch(_:Exception){status("TRANSCRIPTION QUEUE SAVE FAILED — AUDIO KEPT")}}}
    /** Task photos may be saved while the long recording continues; the session mutex orders them with audio parts. */
    suspend fun saveQuestion(jpeg:ByteArray):Boolean {
        if(state.feedbackBusy)return false
        return try{mutex.withLock{val s=state.session ?: return@withLock false;val photos=withContext(Dispatchers.IO){photoStore().save(jpeg,null)};val next=s.copy(photos=photos);withContext(Dispatchers.IO){storage.save(next)};val exported=withContext(Dispatchers.IO){galleryExporter.publish(photos.last().id,jpeg)};mutable.value=state.copy(session=next,sessions=(state.sessions.filter{it.id!=next.id}+next).sortedByDescending{it.createdAt},message="${photos.size} QUESTION PHOTOS SAVED — TRANSCRIPT KEPT\n${exported.display()}");true}}catch(_:Exception){status("QUESTION SAVE FAILED — TRANSCRIPT KEPT");false}
    }
    fun deleteLastQuestion(){if(state.recording||state.feedbackBusy)return;scope.launch{mutex.withLock{try{val s=state.session ?: return@withLock;val last=s.photos.lastOrNull() ?: return@withLock;val photos=withContext(Dispatchers.IO){photoStore().delete(last.id)};val next=s.copy(photos=photos);withContext(Dispatchers.IO){storage.save(next)};mutable.value=state.copy(session=next,sessions=(state.sessions.filter{it.id!=next.id}+next).sortedByDescending{it.createdAt},message="LAST QUESTION DELETED — TRANSCRIPT KEPT")}catch(_:Exception){status("QUESTION DELETE FAILED")}}}}
    fun prepareVoice(purpose:String){if(state.recording||state.feedbackBusy)return;mutable.value=state.copy(voicePhase="READY",voicePurpose=purpose,draft="",message="TAP TO SPEAK — ${if(purpose=="ATTEMPT")"YOUR ATTEMPTED ANSWERS" else "FOLLOW-UP QUESTION"}\nRecording is transcribed before you confirm.")}
    fun voiceStart(){mutable.value=state.copy(voicePhase="LISTENING",message="● MICROPHONE ON — TAP STOP WHEN FINISHED")}
    fun voiceProcessing(){mutable.value=state.copy(voicePhase="PROCESSING",message="PROCESSING AUDIO — TUTOR NOT CALLED")}
    fun transcript(reply:TranscriptionReply){if(!com.visionnative.glasses.voice.TranscriptRules.valid(reply.text)){voiceError("EMPTY TRANSCRIPT — RETRY");return};mutable.value=state.copy(voicePhase="CONFIRM",draft=reply.text,message="REVIEW BEFORE CONFIRMING:\n${reply.text}")}
    suspend fun transcribeVoice(clip:RecordedClip){try{if(state.session==null)return;transcript(withTimeout(150000){api.transcribe(clip.file)})}catch(e:CancellationException){if(e is TimeoutCancellationException)voiceError("VOICE TRANSCRIPTION TIMEOUT — RETRY")else throw e}catch(e:Exception){voiceError((e as? ServiceFailure)?.message ?: "VOICE TRANSCRIPTION FAILED")}finally{clip.file.delete()}}
    fun voiceError(text:String){mutable.value=state.copy(voicePhase="ERROR",message=text)}
    fun saveAttempt(){if(state.voicePhase!="CONFIRM"||state.voicePurpose!="ATTEMPT")return;val draft=state.draft;mutable.value=state.copy(voicePhase="SAVING");scope.launch{try{update{it.copy(attemptedAnswers=(it.attemptedAnswers+"\n"+draft).trim())};mutable.value=state.copy(voicePhase="READY",draft="",message="ATTEMPT SAVED — SELECT GET FEEDBACK WHEN READY")}catch(_:Exception){voiceError("ATTEMPT SAVE FAILED / MAXIMUM LENGTH REACHED")}}}
    fun clearAttempts(){if(state.recording||state.feedbackBusy)return;scope.launch{try{update{it.copy(attemptedAnswers="")};status("ATTEMPTS CLEARED — TRANSCRIPT KEPT")}catch(_:Exception){status("ATTEMPT CLEAR FAILED")}}}
    fun canFeedback():Boolean {val s=state.session ?: return false;return !state.recording&&!state.feedbackBusy&&s.history.size<ListeningRules.MAX_TURNS&&ListeningRules.complete(s)&&ListeningRules.transcript(s).isNotBlank()&&s.photos.isNotEmpty()}
    /** Why the AI answers cannot be requested yet, or null when ready. */
    fun answersBlocker():String? {val s=state.session ?: return "LISTENING SESSION NOT LOADED";return when{state.recording->"STOP RECORDING FIRST";state.feedbackBusy->"AI IS ALREADY ANSWERING";s.segments.isEmpty()->"RECORD THE AUDIO FIRST";pending>0->"WAIT: $pending PART(S) STILL TRANSCRIBING";!ListeningRules.complete(s)||ListeningRules.transcript(s).isBlank()->"TRANSCRIPT EMPTY / INCOMPLETE — CHECK MORE > TRANSCRIPTION STATUS";s.photos.isEmpty()->"TAKE A PHOTO OF THE TASKS FIRST";s.history.size>=ListeningRules.MAX_TURNS->"20-ANSWER LIMIT — START A NEW SESSION";else->null}}
    /** True when the newest AI reply already covers exactly this transcript and these task photos. */
    fun answersCurrent():Boolean {val s=state.session ?: return false;val t=s.history.lastOrNull() ?: return false;return t.transcriptHash==ListeningRules.transcriptHash(s)&&t.photoIds==s.photos.map{it.id}&&t.attempts==s.attemptedAnswers}
    fun getFeedback(model:String,followUp:Boolean=false){
        if((state.session?.history?.size ?: 0)>=ListeningRules.MAX_TURNS){status("20-FEEDBACK LIMIT — KEEP THIS HISTORY AND START A NEW SESSION");return}
        if(!canFeedback()){status(answersBlocker() ?: "STOP RECORDING AND FINISH TRANSCRIPTION FIRST");return}
        val s=state.session!!;val viewed=state.feedbackIndex;val prompt=if(followUp)state.draft else if(s.attemptedAnswers.isBlank())"Answer every question in the task photos using the transcript. Give the answer for each question first, then a short reason with transcript evidence." else "Give feedback on my attempted listening-practice answers using transcript evidence."
        if(followUp&&(state.voicePhase!="CONFIRM"||state.voicePurpose!="FOLLOWUP"))return
        mutable.value=state.copy(feedbackBusy=true,message=if(s.attemptedAnswers.isBlank()&&!followUp)"AI IS ANSWERING THE TASKS — UP TO 3 MINUTES" else "GETTING PRACTICE FEEDBACK — LIMIT 180 SECONDS")
        feedbackJob=scope.launch{try{val reply=withTimeout(180000){api.feedback(s,prompt,model,photoStore(),viewed)};val t=PracticeTurn(UUID.randomUUID().toString(),prompt,s.attemptedAnswers,reply.answer,ListeningRules.transcriptHash(s),s.photos.map{it.id},model)
            withContext(NonCancellable){update{current->require(current.id==s.id);current.copy(history=current.history+t)}};mutable.value=state.copy(feedbackIndex=state.session!!.history.lastIndex,draft="",voicePhase="READY",message="AI ANSWERS READY — SWIPE TO READ")}
            catch(e:CancellationException){if(e is TimeoutCancellationException)status("FEEDBACK TIMEOUT — SESSION KEPT")else throw e}
            catch(e:Exception){status((e as? ServiceFailure)?.message ?: "FEEDBACK INVALID / SAVE FAILED — SESSION KEPT")}
            finally{mutable.value=state.copy(feedbackBusy=false)}}
    }
    fun cancelFeedback(){feedbackJob?.cancel();feedbackJob=null;mutable.value=state.copy(feedbackBusy=false,message="FEEDBACK REQUEST CANCELLED — SESSION KEPT")}
    fun transcriptPage(delta:Int){val last=((state.session?.segments?.size ?: 0)-1).coerceAtLeast(0)/5;mutable.value=state.copy(transcriptPage=(state.transcriptPage+delta).coerceIn(0,last))}
    fun transcriptText():String {val s=state.session ?: return "NO SESSION";val page=s.segments.drop(state.transcriptPage*5).take(5);return "TRANSCRIPT — PAGE ${state.transcriptPage+1}/${((s.segments.size+4)/5).coerceAtLeast(1)}\n"+page.joinToString("\n\n"){a->"SEGMENT ${a.index+1} / ${a.durationMs/1000}s / ${a.status}${if(a.uncertain)" — UNCERTAIN / NO SPEECH" else ""}\n"+a.text}}
    fun feedback(delta:Int){val last=state.session?.history?.lastIndex ?: -1;mutable.value=state.copy(feedbackIndex=if(last<0)-1 else(state.feedbackIndex+delta).coerceIn(0,last))}
    fun feedbackText():String {val s=state.session ?: return "NO SESSION";val turn=s.history.getOrNull(state.feedbackIndex) ?: return "NO FEEDBACK YET";val head=if(turn.attempts.isBlank()&&turn.prompt.startsWith("Answer every question"))"AI ANSWERS ${state.feedbackIndex+1}/${s.history.size}\n\n" else "FEEDBACK ${state.feedbackIndex+1}/${s.history.size}\nYOUR QUESTION: ${turn.prompt}\nYOUR ATTEMPTS: ${turn.attempts.ifBlank{"none"}}\n\n"
        return head+ListeningFeedback.parse(turn.response,s.id,s.segments)}
    fun setup(){val code=provisioning.start(scope){status(it)};status("LISTENING USB SETUP CODE: $code\nRun scripts/provision-api-key.py on Mac. Uses the same encrypted OpenAI key as existing features.")}
    fun closeSetup(){provisioning.close()}
    fun connectionStatus()=if(configuration.hasKey())"OPENAI KEY STORED (ENCRYPTED) — DIRECT HTTPS / NO BACKEND" else "OPENAI KEY NOT SET"
    fun pause(){visible=false;stopRecording();worker?.cancel();worker=null;mutable.value=state.copy(transcribing=false);provisioning.close()}
    override fun onCleared(){microphone?.stop();provisioning.close();scope.cancel();super.onCleared()}
}
