package com.visionnative.glasses.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.visionnative.glasses.model.*
import com.visionnative.glasses.network.OpenAiClient
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.network.ServiceFailure
import com.visionnative.glasses.network.OpenAiConnectivityProbe
import com.visionnative.glasses.photos.PhotoStore
import com.visionnative.glasses.photos.MediaGalleryExporter
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import com.visionnative.glasses.voice.*
import java.util.UUID

class SessionViewModel(application: Application) : AndroidViewModel(application) {
    val store = PhotoStore(application.filesDir)
    private val galleryExporter=MediaGalleryExporter(application)
    val vault = CredentialVault(application)
    val aiSettings = AiSettings(application)
    private val ai = OpenAiClient(application, vault)
    private val provisioner = CredentialProvisioner(vault)
    private var analysisPhotos = emptyList<Photo>()
    var mathDemo = false; private set
    /** Offline computer-science sample shown on RESULT: no API call, no voice or history actions. */
    var csDemo = false; private set
    private var solidDemo=false
    private var physicsDemo=false
    private var algebraDemo=false
    private var term2Demo=false
    private var probeDemo=false
    val demoTitle get()=if(probeDemo)"PROBNIK 2-TERM — NOT AI" else if(term2Demo)"MATH TEST SAMPLE — NOT AI" else if(algebraDemo)"ALGEBRA SAMPLE — NOT AI" else if(physicsDemo)"PHYSICS SAMPLE — NOT AI" else "LOCAL MATH DEMO — NOT AI"
    private val localDemo get()=if(probeDemo)MathDemo.probe else if(term2Demo)MathDemo.term2 else if(algebraDemo)MathDemo.algebra else if(physicsDemo)MathDemo.physics else if(solidDemo)MathDemo.stereometry else MathDemo.document
    var lastUsage: ApiUsage? = null; private set
    private val receipts=MathReceiptStore(application.noBackupFilesDir)
    private var receivedMath:MathReceipt?=null
    val canReplayMath get()=receivedMath?.matches(state.photos.map{it.id})==true
    private val conversations=ConversationStore(application)
    private val viewPrefs=application.getSharedPreferences("tutor-view",0)
    var conversation:ConversationSession?=null;private set
    private val followCache=mutableMapOf<String,FollowUpAnswer>()
    var activeTurnId:String?=null;private set
    var selectedQuestion=0;private set
    val currentFollowUp get()=activeTurnId?.let{followCache[it]}
    val answerLabel get()=if(mathDemo)"LOCAL DEMO — NOT AI" else "Q${conversation?.let{ConversationRules.questionNumber(it,selectedQuestion)} ?: state.mathematics?.questions?.getOrNull(selectedQuestion)?.number ?: "1"} | "+(activeTurnId?.let{id->"FOLLOW-UP ${conversation?.turns?.indexOfFirst{it.id==id}?.plus(1)}"} ?: "ORIGINAL ANSWER")
    val displayedMath: MathDocument? get() = if(mathDemo)localDemo else if(activeTurnId!=null)currentFollowUp?.math else state.mathematics
    val displayedText: String get() = if(csDemo)com.visionnative.glasses.ai.CsSample.json else if(mathDemo)localDemo.readableText()else currentFollowUp?.let{listOf(it.explanation,it.answerText,it.math?.readableText().orEmpty(),if(it.requiresVisualReview)"REATTACH PHOTO TO CHECK: ${it.visualReason}" else "").filter{part->part.isNotBlank()}.joinToString("\n\n")} ?: state.result
    var transcript="";private set
    var transcriptionUsage:String?=null;private set
    var attachVoicePhotos=false;private set
    var voiceLanguage="auto";private set
    var voiceForceAudio=false;private set
    private var draftSessionId:String?=null
    private var draftQuestion=0
    private var draftParent:String?=null
    private val transcriptGate=TranscriptGate()
    private val voiceScreens=setOf(Screen.VOICE_READY,Screen.VOICE_LISTENING,Screen.VOICE_PROCESSING,Screen.VOICE_CONFIRMATION,Screen.VOICE_THINKING,Screen.VOICE_ERROR)
    private fun rememberView(){viewPrefs.edit().putString("session",conversation?.id).putInt("question",selectedQuestion).putString("turn",activeTurnId).apply()}
    val viewedDiagram:com.visionnative.glasses.geometry.GeometryScene? get(){
        val c=conversation ?: return state.mathematics?.questions?.getOrNull(selectedQuestion)?.scene
        val revised=ConversationRules.ancestry(c,selectedQuestion,activeTurnId).asReversed().firstNotNullOfOrNull{followCache[it.id]?.takeIf{a->a.kind=="diagram_update"}?.math?.questions?.singleOrNull()?.scene}
        return revised ?: state.mathematics?.questions?.getOrNull(selectedQuestion)?.scene
    }
    val displayedUsage:String get(){val turn=conversation?.turns?.firstOrNull{it.id==activeTurnId};return listOf(turn?.transcriptionUsage ?: "Transcription usage unavailable / system recognition.",MathUsage.display(turn?.responseUsage ?: lastUsage)).joinToString("\n")}
    val diagramVersionLabel:String get(){
        val c=conversation ?: return "ORIGINAL DIAGRAM"
        val revised=ConversationRules.ancestry(c,selectedQuestion,activeTurnId).lastOrNull{followCache[it.id]?.kind=="diagram_update"}
        return if(revised==null)"ORIGINAL DIAGRAM" else "REVISED DIAGRAM — FOLLOW-UP ${c.turns.indexOf(revised)+1} / ORIGINAL KEPT"
    }
    fun selectQuestion(index:Int){if(activeTurnId==null&&!mathDemo){selectedQuestion=index;rememberView()}}
    private fun invalidateConversation(){receivedMath=null;runCatching{receipts.clear()};pendingAnswer=null;analysisNotice="";conversation=null;activeTurnId=null;selectedQuestion=0;followCache.clear();runCatching{conversations.delete()}}

    fun showProbeDemo(){csDemo=false;probeDemo=true;term2Demo=false;algebraDemo=false;physicsDemo=false;solidDemo=false;mathDemo=true;move(Screen.MATH_RESULT,"PROBNIK 2-TERM — NOT AI")}
    fun showTerm2Demo(){probeDemo=false;csDemo=false;term2Demo=true;algebraDemo=false;physicsDemo=false;solidDemo=false;mathDemo=true;move(Screen.MATH_RESULT,"MATH TEST SAMPLE — NOT AI")}
    fun showAlgebraDemo(){probeDemo=false;csDemo=false;term2Demo=false;algebraDemo=true;physicsDemo=false;solidDemo=false;mathDemo=true;move(Screen.MATH_RESULT,"ALGEBRA SAMPLE — NOT AI")}
    fun showPhysicsDemo(){probeDemo=false;csDemo=false;term2Demo=false;algebraDemo=false;physicsDemo=true;solidDemo=false;mathDemo=true;move(Screen.MATH_RESULT,"PHYSICS SAMPLE — NOT AI")}
    fun showStereometryDemo(){probeDemo=false;term2Demo=false;algebraDemo=false;physicsDemo=false;solidDemo=true;mathDemo=true;move(Screen.MATH_RESULT,"OFFLINE STEREOMETRY CHECK — NOT AI")}
    fun showCsDemo(){csDemo=true;mathDemo=false;move(Screen.RESULT,"COMPUTER SCIENCE SAMPLE — NOT AI")}
    fun showMathDemo() {probeDemo=false; csDemo=false;term2Demo=false;algebraDemo=false;physicsDemo=false;solidDemo=false;mathDemo=true;move(Screen.MATH_RESULT,"LOCAL DEMO — NOT AI OUTPUT") }
    fun setSubject(value:LearningSubject) { aiSettings.subject=value;message("SUBJECT: ${value.title}\nModel: ${aiSettings.currentModel}") }
    fun showSavedResult() { move(if(displayedMath!=null)Screen.MATH_RESULT else Screen.RESULT) }
    private val openAiProbe = OpenAiConnectivityProbe(application)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableLiveData(UiState())
    val ui: LiveData<UiState> = mutable
    val state: UiState get() = mutable.value!!
    private val machine = StateMachine()
    private var operation: Job? = null
    private var storageBusy = false
    private data class PendingAnswer(val prepared:PreparedAnalysis,val subject:LearningSubject,val photos:List<Photo>,val model:String,val responseId:String)
    private var pendingAnswer:PendingAnswer?=null
    var analysisNotice="";private set
    val needsAnswerSave get()=pendingAnswer!=null
    private fun saveReceived(answer:PendingAnswer):CommitOutcome<ConversationSession> = AnalysisRecovery.commit(answer.prepared,
        {store.saveAnswer(it)},
        {ConversationRules.create(answer.subject,answer.photos,answer.prepared.saved,answer.model,answer.responseId)},
        {conversations.save(it)},
        {phase,error->Diagnostics.failure("ANALYSIS_SAVE_FAILED",phase.name,error)})
    private fun applyReceived(answer:PendingAnswer,outcome:CommitOutcome<ConversationSession>){
        conversation=outcome.context;followCache.clear();activeTurnId=null;selectedQuestion=0
        pendingAnswer=if(outcome.answerSaved&&outcome.contextSaved)null else answer
        analysisNotice=when{!outcome.answerSaved->"RECEIVED AI ANSWER NOT SAVED — USE SAVE RECEIVED ANSWER";!outcome.contextSaved->"ANSWER SAVED — VOICE HISTORY NOT SAVED / RETRY SAVE";else->""}
        runCatching{rememberView()}.onFailure{Diagnostics.failure("CONTEXT_VIEW_SAVE_FAILED",AnalysisPhase.SAVING_CONTEXT.name,it)}
        val target=if(answer.prepared.mathematics!=null)Screen.MATH_RESULT else Screen.RESULT
        if(!machine.move(target)){Diagnostics.event("TRANSITION_REJECTED","from=${state.screen} to=$target");return}
        mutable.value=state.copy(screen=target,result=answer.prepared.readable,mathematics=answer.prepared.mathematics,message=analysisNotice.ifBlank{"ANALYSIS COMPLETE"})
    }
    fun retryReceivedSave(){
        val answer=pendingAnswer ?: return
        if(storageBusy||operation?.isActive==true)return
        if(answer.photos!=state.photos){pendingAnswer=null;analysisNotice="";message("PHOTOS CHANGED — RECEIVED ANSWER CANNOT BE REBOUND");return}
        storageBusy=true
        scope.launch{try{withContext(NonCancellable){val outcome=withContext(Dispatchers.IO){saveReceived(answer)};storageBusy=false;applyReceived(answer,outcome)}}finally{storageBusy=false}}
    }
    var replacement: String? = null
        private set
    init {
        scope.launch {
            try {
                val restored = withContext(Dispatchers.IO) { val loaded=store.load();receivedMath=receipts.load(loaded.first.map{it.id}); runCatching{WaveRecorder.cleanup(getApplication())}; val math=runCatching { MathSavedResult.decode(loaded.second) }.getOrNull();
                    conversation=runCatching{conversations.load()?.takeIf{ConversationRules.matches(it,loaded.first,loaded.second)}}.getOrNull()
                    if(conversation==null&&loaded.second.isNotBlank()&&loaded.first.isNotEmpty()){
                        conversation=runCatching{ConversationRules.create(if(math!=null)aiSettings.subject.takeIf{it.isMath} ?: LearningSubject.MATHEMATICS else LearningSubject.GENERAL,loaded.first,loaded.second,aiSettings.currentModel,null)}.getOrNull()
                        conversation?.let{runCatching{conversations.save(it)}}
                    }
                    conversation?.let{c->c.turns.forEach{followCache[it.id]=FollowUpContract.parse(it.response,it.questionIndex,ConversationRules.questionNumber(c,it.questionIndex))}
                        if(viewPrefs.getString("session",null)==c.id){selectedQuestion=viewPrefs.getInt("question",0).coerceIn(0,ConversationRules.questionCount(c)-1);activeTurnId=viewPrefs.getString("turn",null)?.takeIf{id->c.turns.any{it.id==id&&it.questionIndex==selectedQuestion}}}}
                    Triple(loaded.first,if(loaded.second.startsWith(MathSavedResult.PREFIX))math?.readableText() ?: "SAVED MATH UNREADABLE — PHOTOS KEPT" else loaded.second,math) }
                mutable.value=state.copy(photos=restored.first,result=restored.second,mathematics=restored.third,loaded=true,message="${restored.first.size} PHOTOS SAVED")
            }
            catch (e: Exception) { mutable.value = state.copy(message = "SESSION READ ERROR — preserve files and collect logs", loaded = false); Diagnostics.event("SESSION_READ_FAILED", e.javaClass.simpleName) }
        }
    }
    fun move(screen: Screen, message: String = "") {
        if (storageBusy) return
        if(screen!=Screen.MATH_RESULT&&screen!=Screen.RESULT)mathDemo=false
        if(screen!=Screen.RESULT)csDemo=false
        if (state.screen == Screen.API_KEY_SETTINGS && screen != Screen.API_KEY_SETTINGS) provisioner.close()
        if (!machine.move(screen)) { Diagnostics.event("TRANSITION_REJECTED", "from=${state.screen} to=$screen"); return }
        mutable.value = state.copy(screen = screen, message = message)
    }
    var externalCapture=false;private set
    fun beginCamera(id: String? = null,external:Boolean=false): Boolean {
        if ((!state.loaded&&!external) || storageBusy || state.screen in setOf(Screen.ANALYZING, Screen.NETWORK_CHECK)) return false
        if (!external && id == null && state.photos.size >= com.visionnative.glasses.BuildConfig.MAX_PHOTOS) { message("PHOTO LIMIT REACHED — delete or retake"); return false }
        replacement = id;externalCapture=external
        move(Screen.CAMERA_OPENING, "OPENING CAMERA…")
        return state.screen == Screen.CAMERA_OPENING
    }
    fun externalCaptureSaved(){if(state.screen!=Screen.CAPTURING)return;move(Screen.CAPTURE_SUCCESS);externalCapture=false;move(Screen.LISTENING_HOME)}
    fun cancelExternalCapture(){externalCapture=false;move(Screen.LISTENING_HOME)}
    fun cameraReady(message: String) { if (state.screen == Screen.CAMERA_OPENING) move(Screen.CAMERA_READY, message) }
    fun captureStarted(): Boolean { if (state.screen != Screen.CAMERA_READY || storageBusy) return false; move(Screen.CAPTURING, "CAPTURING…"); return true }
    fun cameraError(reason: String) {
        if (storageBusy || state.screen !in setOf(Screen.CAMERA_OPENING, Screen.CAMERA_READY, Screen.CAPTURING)) return
        Diagnostics.event("VN_CAPTURE_FAILED", reason.take(120)); Diagnostics.event("CAPTURE_FAILURE")
        move(Screen.CAPTURE_ERROR, reason)
    }
    suspend fun saveCapture(bytes: ByteArray) {
        // The short disk transaction runs to completion even if the camera Activity is destroyed.
        storageBusy = true
        try {
            withContext(NonCancellable) {
                val oldIds=state.photos.map{it.id}.toSet()
                val photos = withContext(Dispatchers.IO) { store.save(bytes, replacement).also{invalidateConversation()} }
                val saved=photos.first{it.id !in oldIds}
                val exported=withContext(Dispatchers.IO){galleryExporter.publish(saved.id,bytes)}
                mutable.value = state.copy(photos = photos, result = "", mathematics = null, selectedPhoto = state.selectedPhoto.coerceIn(0, photos.lastIndex.coerceAtLeast(0)))
                storageBusy = false
                move(Screen.CAPTURE_SUCCESS, "${photos.size} PHOTO${if (photos.size == 1) "" else "S"} SAVED\n${exported.display()}")
                Diagnostics.event("CAPTURE_SUCCESS", "count=${photos.size}")
                move(Screen.HOME, state.message)
            }
        } catch (e: Exception) { storageBusy = false; cameraError("SAVE FAILED — ${e.javaClass.simpleName}") }
        finally { storageBusy = false; replacement = null }
    }
    fun exportSessionPhotos(){
        if(storageBusy||operation?.isActive==true||state.photos.isEmpty())return
        val photos=state.photos.toList();storageBusy=true
        scope.launch{try{
            val results=withContext(Dispatchers.IO){photos.map{photo->galleryExporter.publish(photo.id,store.file(photo).readBytes())}}
            val ready=results.count{it.state in setOf(com.visionnative.glasses.photos.PhotoExportState.READY_FOR_IMPORT,com.visionnative.glasses.photos.PhotoExportState.ALREADY_EXPORTED)}
            message("$ready/${photos.size} PHOTOS EXPORTED OR PREVIOUSLY EXPORTED\nIMPORT IN HI ROKID — IPHONE SAVE NOT VERIFIED")
        }catch(e:CancellationException){throw e}catch(e:Exception){message("GALLERY EXPORT FAILED — PRIVATE PHOTOS KEPT")}finally{storageBusy=false}}
    }
    fun selectPhoto(index: Int) { if (state.photos.isEmpty()) return; mutable.value = state.copy(selectedPhoto = index.coerceIn(0, state.photos.lastIndex)); move(Screen.PHOTO_DETAIL) }
    fun deleteSelected() = mutate { store.delete(state.photos[state.selectedPhoto].id) }
    fun restart() = mutate { store.restart() }
    private fun mutate(action: () -> List<Photo>) {
        if (storageBusy || !state.loaded) return
        storageBusy = true
        scope.launch {
            try { val photos = withContext(Dispatchers.IO) { action().also{invalidateConversation()} }; mutable.value = state.copy(photos = photos, result = "", mathematics = null, selectedPhoto = 0); storageBusy = false; move(Screen.HOME, "${photos.size} PHOTOS SAVED") }
            catch (e: Exception) { message("STORAGE ERROR — ${e.javaClass.simpleName}") }
            finally { storageBusy = false }
        }
    }
    fun message(text: String) { mutable.value = state.copy(message = text) }
    fun checkOpenAi() {
        if (operation?.isActive == true || storageBusy) return
        move(Screen.OPENAI_DIAGNOSTICS, "CHECKING api.openai.com…\nDNS / TLS / HTTPS — up to 15 seconds\nNO KEY OR PHOTOS SENT")
        if (state.screen != Screen.OPENAI_DIAGNOSTICS) return
        operation = scope.launch {
            try { message(openAiProbe.run().display()) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { message("OPENAI CHECK FAILED — RETRY / BACK") }
        }
    }
    fun openKeySettings() { move(Screen.API_KEY_SETTINGS, "API KEY: ${if (vault.hasKey()) "STORED (ENCRYPTED)" else "NOT SET"}\nThe full key is never displayed.") }
    fun startProvisioning() {
        if (state.screen != Screen.API_KEY_SETTINGS || operation?.isActive == true) return
        try {
            val code = provisioner.start(scope) { status -> if (state.screen == Screen.API_KEY_SETTINGS) message(status) }
            message("USB SETUP CODE: $code\nExpires in 120 seconds.\nRun scripts/provision-api-key.py on your Mac.\nThe API key is entered privately there.")
        } catch (_: Exception) { message("USB SETUP UNAVAILABLE — RETRY") }
    }
    fun stopProvisioning() { provisioner.close(); if (state.screen == Screen.API_KEY_SETTINGS) message("USB WINDOW CLOSED — KEY ${if (vault.hasKey()) "STORED" else "NOT SET"}") }
    fun deleteCredential() {
        if (operation?.isActive == true) return
        provisioner.close()
        operation = scope.launch {
            try { withContext(Dispatchers.IO) { vault.delete() }; move(Screen.API_KEY_SETTINGS, "API KEY DELETED — PHOTOS KEPT") }
            catch (e: ServiceFailure) { move(Screen.API_KEY_SETTINGS, e.message ?: "KEY DELETE FAILED") }
        }
    }
    fun setModel(model: String) {
        try { aiSettings.currentModel = model; message("MODEL: ${aiSettings.currentModel}") }
        catch (_: Exception) { message("MODEL SETTING FAILED — RETRY") }
    }
    fun openAiConnectionTest() { move(Screen.AI_CONNECTION_TEST, "AI CONNECTION TEST\nModel: ${aiSettings.currentModel}\nRUN TEST sends a short text-only Responses request using your key.\nUses API quota. No photos are sent.") }
    fun runAiConnectionTest() {
        if (state.screen != Screen.AI_CONNECTION_TEST || operation?.isActive == true) return
        message("TESTING OPENAI WITH SAVED KEY…\nNO PHOTOS SENT — limit 45 seconds")
        operation = scope.launch {
            try {
                val reply = withTimeout(45_000) { ai.test(aiSettings.currentModel) }
                message("AI TEST SUCCEEDED\nActual API text:\n${reply.answer.take(160)}\nNo photos sent.")
            } catch (_: TimeoutCancellationException) { message("AI TEST TIMEOUT — RETRY / BACK") }
            catch (e: CancellationException) { throw e }
            catch (e: ServiceFailure) { message(e.message ?: "AI TEST FAILED"); Diagnostics.event("AI_REQUEST_FAILED", "code=${e.code} credentialTest=true") }
            catch (_: Exception) { message("AI TEST FAILED — RETRY / BACK") }
        }
    }
    /** Analyze All prepares a confirmation screen; it performs no HTTP request. */
    fun analyze() {
        if (!state.loaded || storageBusy || operation?.isActive == true || state.photos.isEmpty()) { message("Capture a photo before analysis"); return }
        analysisPhotos = state.photos.toList()
        move(Screen.ANALYSIS_CONFIRMATION, "SEND ${analysisPhotos.size} SAVED PHOTO${if (analysisPhotos.size == 1) "" else "S"} TO OPENAI?\nModel: ${aiSettings.currentModel}\nUses your API quota. Photos stay on the glasses.")
    }
    fun confirmAnalysis() {
        if (state.screen != Screen.ANALYSIS_CONFIRMATION || operation?.isActive == true || storageBusy) return
        val photos = analysisPhotos.toList()
        if (photos.isEmpty() || photos.map { it.id } != state.photos.map { it.id }) { back(); message("PHOTOS CHANGED — SELECT ANALYZE AGAIN"); return }
        move(Screen.NETWORK_CHECK, "CHECKING NETWORK AND SAVED KEY…")
        if (state.screen != Screen.NETWORK_CHECK) return
        val subject=aiSettings.subject
        val model=aiSettings.currentModel
        operation = scope.launch {
            val phase=java.util.concurrent.atomic.AtomicReference(AnalysisPhase.VALIDATING_PHOTOS)
            fun checkpoint(value:AnalysisPhase){phase.set(value);Diagnostics.event("ANALYSIS_PHASE","stage=${value.name}")}
            try {
                val limitMs=if(subject.structured)(OpenAiClient.MATH_WAIT_SECONDS+30)*1000 else 180_000L
                val answer=withTimeout(limitMs) {
                    if (!ai.connected()) throw ServiceFailure("NO_NETWORK", "NO NETWORK — PHOTOS SAVED")
                    if (!vault.hasKey()) throw ServiceFailure("KEY_MISSING", "API KEY NOT SET — OPEN API KEY SETTINGS")
                    move(Screen.ANALYZING, "ANALYZING ${photos.size} PHOTO${if (photos.size == 1) "" else "S"}…\nBACK: CANCEL — limit ${if(subject.structured)"10 minutes (a whole test paper can take several)" else "180 seconds"}")
                    val reply=ai.analyze(photos,store,model,subject,::checkpoint)
                    checkpoint(AnalysisPhase.PARSING_MATH)
                    val prepared=withContext(Dispatchers.IO){
                        if(subject.isMath){
                            val receipt=MathReceipt(photos.map{it.id},subject,model,reply);receivedMath=receipt
                            runCatching{receipts.save(receipt)}.onFailure{Diagnostics.failure("MATH_RECEIPT_SAVE_FAILED","PARSING_MATH",it)}
                        }
                        AnalysisRecovery.prepare(reply,subject)
                    }
                    lastUsage=reply.usage
                    PendingAnswer(prepared,subject,photos,model,reply.requestId)
                }
                // The request deadline must not replace a received answer with a timeout during local persistence.
                storageBusy=true
                try{withContext(NonCancellable){
                    checkpoint(AnalysisPhase.SAVING_ANSWER)
                    val outcome=withContext(Dispatchers.IO){saveReceived(answer)}
                    storageBusy=false
                    checkpoint(AnalysisPhase.SHOWING_RESULT)
                    applyReceived(answer,outcome)
                }}finally{storageBusy=false}
            }catch(_:TimeoutCancellationException){failAnalysis("ANALYSIS TIMEOUT [${phase.get().name}] — RETRY / BACK","TIMEOUT")}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                Diagnostics.failure("ANALYSIS_EXCEPTION",phase.get().name,e)
                val failure=AnalysisRecovery.failure(phase.get(),e)
                failAnalysis("${failure.message}\nCODE: ${failure.code} | STAGE: ${phase.get().name}",failure.code)
            }
        }
    }

    /** Reprocess an actual received response locally, including after installing a parser update. */
    fun replayReceivedMath(){
        val receipt=receivedMath?.takeIf{it.matches(state.photos.map{p->p.id})} ?: return
        if(storageBusy||operation?.isActive==true)return
        val photos=state.photos.toList()
        operation=scope.launch{
            try{
                val prepared=withContext(Dispatchers.IO){AnalysisRecovery.prepare(receipt.reply,receipt.subject)}
                lastUsage=receipt.reply.usage
                val answer=PendingAnswer(prepared,receipt.subject,photos,receipt.model,receipt.reply.requestId)
                storageBusy=true
                try{withContext(NonCancellable){val outcome=withContext(Dispatchers.IO){saveReceived(answer)};storageBusy=false;applyReceived(answer,outcome)}}finally{storageBusy=false}
                Diagnostics.event("MATH_LOCAL_REPLAY","networkRequest=false")
            }catch(e:CancellationException){throw e}
            catch(e:Exception){val failure=AnalysisRecovery.failure(AnalysisPhase.PARSING_MATH,e);if(state.screen==Screen.ANALYSIS_ERROR)failAnalysis("${failure.message}\nLOCAL REPLAY — NO API REQUEST",failure.code)else message("${failure.message}\nLOCAL REPLAY — NO API REQUEST")}
        }
    }

    fun openVoice(){
        if(needsAnswerSave){message("SAVE RECEIVED ANSWER BEFORE VOICE FOLLOW-UP");return}
        if(mathDemo||state.result.isBlank()||operation?.isActive==true||storageBusy){message("OPEN A SAVED REAL ANSWER BEFORE ASKING BY VOICE");return}
        if(conversation==null){
            operation=scope.launch{try{conversation=withContext(Dispatchers.IO){val saved=store.load();ConversationRules.create(if(state.mathematics!=null)aiSettings.subject.takeIf{it.isMath} ?: LearningSubject.MATHEMATICS else LearningSubject.GENERAL,saved.first,saved.second,aiSettings.currentModel,null).also{conversations.save(it)}};prepareVoice()}
                catch(_:Exception){message("CONVERSATION SAVE FAILED — ORIGINAL PHOTOS KEPT")}}
            return
        }
        prepareVoice()
    }
    private fun prepareVoice(){
        draftSessionId=conversation!!.id;draftQuestion=selectedQuestion;draftParent=activeTurnId
        transcript="";transcriptionUsage=null;attachVoicePhotos=false;transcriptGate.cancel()
        move(Screen.VOICE_READY,"TAP TO SPEAK\n$answerLabel\nSpeech is transcribed first. You confirm the text before asking AI.\nOpenAI audio mode uploads only the short recording; system recognition may use its provider.")
    }
    fun setVoiceLanguage(){val languages=listOf("auto","ru-RU","kk-KZ","en-US");voiceLanguage=languages[(languages.indexOf(voiceLanguage)+1)%languages.size];message("VOICE LANGUAGE: $voiceLanguage\nThis does not translate your transcript.")}
    fun toggleVoiceAudio(){voiceForceAudio=!voiceForceAudio;message(if(voiceForceAudio)"OPENAI AUDIO: ON\nTap to record, then STOP. Short WAV is sent to transcription only; tutor waits for confirmation." else "SYSTEM / ON-DEVICE FIRST; OPENAI AUDIO IF UNAVAILABLE")}
    fun voiceListening():Boolean {
        if(state.screen!=Screen.VOICE_READY||operation?.isActive==true||storageBusy)return false
        transcriptGate.listen();move(Screen.VOICE_LISTENING,"● LISTENING — MICROPHONE ON\nTAP STOP WHEN FINISHED\nMaximum 4 minutes")
        return state.screen==Screen.VOICE_LISTENING
    }
    fun voiceProcessing(){if(state.screen==Screen.VOICE_LISTENING){transcriptGate.processing();move(Screen.VOICE_PROCESSING,"PROCESSING AUDIO — UP TO 55 SECONDS\nNo tutor question sent yet. BACK cancels.")}}
    fun voiceTranscript(reply:TranscriptionReply){
        if(state.screen !in setOf(Screen.VOICE_LISTENING,Screen.VOICE_PROCESSING))return
        try{transcriptGate.transcript(reply.text);transcript=transcriptGate.text;transcriptionUsage=reply.usage;Diagnostics.event("VOICE_TRANSCRIPT_READY","characters=${transcript.length}");move(Screen.VOICE_CONFIRMATION,"TRANSCRIPT READY — WAITING FOR CONFIRMATION\nYOUR QUESTION:\n$transcript\n\n$answerLabel")}
        catch(_:Exception){voiceError("EMPTY TRANSCRIPT — RETRY VOICE")}
    }
    suspend fun transcribeClip(clip:RecordedClip){
        try{val reply=withTimeout(150_000){ai.transcribe(clip.file)};voiceTranscript(reply)}
        catch(e:CancellationException){if(e is TimeoutCancellationException)voiceError("TRANSCRIPTION TIMEOUT — RETRY VOICE")else throw e}
        catch(e:ServiceFailure){voiceError(e.message ?: "TRANSCRIPTION FAILED — RETRY")}
        catch(_:Exception){voiceError("TRANSCRIPTION FAILED — RETRY VOICE")}
        finally{clip.file.delete()}
    }
    fun voiceError(text:String){if(state.screen !in voiceScreens)return;transcriptGate.error();move(Screen.VOICE_ERROR,text)}
    fun retryVoice(){if(state.screen !in setOf(Screen.VOICE_ERROR,Screen.VOICE_CONFIRMATION))return;transcript="";transcriptionUsage=null;attachVoicePhotos=false;transcriptGate.cancel();move(Screen.VOICE_READY,"TAP TO SPEAK — $answerLabel")}
    fun toggleVoicePhotos(){if(state.screen==Screen.VOICE_CONFIRMATION){attachVoicePhotos=!attachVoicePhotos;message("YOUR QUESTION:\n$transcript\nATTACH ALL ${state.photos.size} ORIGINAL PHOTOS: $attachVoicePhotos\nUploads sampled copies only when you select SEND.")}}
    fun cancelVoice(){
        if(storageBusy)return
        operation?.cancel();operation=null;transcriptGate.cancel();transcript="";attachVoicePhotos=false
        move(if(displayedMath!=null)Screen.MATH_RESULT else Screen.RESULT,"ANSWER READY — VOICE CANCELLED")
    }
    fun interruptVoice(){if(state.screen in setOf(Screen.VOICE_LISTENING,Screen.VOICE_PROCESSING,Screen.VOICE_THINKING)){operation?.cancel();operation=null;voiceError("VOICE INTERRUPTED — MICROPHONE CLOSED — RETRY")}}
    fun sendFollowUp(){
        if(state.screen!=Screen.VOICE_CONFIRMATION||operation?.isActive==true||storageBusy)return
        val c=conversation ?: return
        if(c.id!=draftSessionId||c.turns.size>=ConversationRules.MAX_TURNS){voiceError("CONVERSATION CHANGED OR HISTORY LIMIT REACHED — DELETE HISTORY TO START AGAIN");return}
        val text=runCatching{transcriptGate.send()}.getOrElse{return}
        val index=draftQuestion;val parent=draftParent;val attach=attachVoicePhotos;val model=aiSettings.currentModel
        Diagnostics.event("VOICE_QUESTION_CONFIRMED","questionIndex=$index attachPhotos=$attach historyTurns=${c.turns.size}")
        move(Screen.VOICE_THINKING,"AI THINKING — Q${ConversationRules.questionNumber(c,index)}\nOriginal context included. ${if(attach)"${c.photos.size} PHOTOS ATTACHED" else "NO PHOTOS RESENT"}\nBACK: CANCEL — limit 5 minutes")
        operation=scope.launch{
            try{withTimeout((OpenAiClient.FOLLOW_UP_WAIT_SECONDS+30)*1000){
                val reply=ai.followUp(c,index,parent,text,model,store,attach)
                if(reply.refused)throw ServiceFailure("FOLLOWUP_DECLINED","AI DID NOT RETURN A FOLLOW-UP — ORIGINAL KEPT")
                val parsed=withContext(Dispatchers.IO){try{FollowUpContract.parse(reply.answer,index,ConversationRules.questionNumber(c,index))}catch(_:Exception){throw ServiceFailure("FOLLOWUP_FORMAT","FOLLOW-UP FORMAT INVALID — ORIGINAL ANSWER / DIAGRAM KEPT")}}
                val turn=FollowUpTurn(UUID.randomUUID().toString(),index,parent,text,reply.answer,model,reply.requestId,transcriptionUsage,reply.usage)
                storageBusy=true
                try{withContext(NonCancellable){
                    val next=withContext(Dispatchers.IO){ConversationRules.append(c,turn).also{conversations.save(it)}}
                    Diagnostics.event("FOLLOWUP_RESPONSE_RECEIVED","questionIndex=$index kind=${parsed.kind} hasMath=${parsed.math!=null}")
                    conversation=next;followCache[turn.id]=parsed;activeTurnId=turn.id;selectedQuestion=index;lastUsage=reply.usage;rememberView();storageBusy=false
                    move(if(parsed.math!=null)Screen.MATH_RESULT else Screen.RESULT,"FOLLOW-UP ANSWER${if(parsed.kind=="correction")" — CORRECTION" else if(parsed.kind=="diagram_update")" — REVISED DIAGRAM / ORIGINAL KEPT" else ""}")
                }}finally{storageBusy=false}
            }}catch(e:CancellationException){if(e is TimeoutCancellationException)voiceError("FOLLOW-UP TIMEOUT — TRANSCRIPT KEPT — RETRY")else throw e}
            catch(e:ServiceFailure){voiceError(e.message ?: "FOLLOW-UP FAILED — ORIGINAL KEPT")}
            catch(_:Exception){voiceError("FOLLOW-UP SAVE / REQUEST FAILED — ORIGINAL KEPT")}
        }
    }
    fun retryConfirmedTranscript(){if(state.screen==Screen.VOICE_ERROR&&TranscriptRules.valid(transcript)){transcriptGate.cancel();transcriptGate.listen();transcriptGate.transcript(transcript);move(Screen.VOICE_CONFIRMATION,"REVIEW AGAIN BEFORE SENDING:\n$transcript")}}
    fun navigateAnswer(delta:Int){val c=conversation ?: return;val ids=listOf<String?>(null)+c.turns.filter{it.questionIndex==selectedQuestion}.map{it.id};val index=ids.indexOf(activeTurnId).coerceAtLeast(0);showTurn(ids[(index+delta).coerceIn(0,ids.lastIndex)])}
    fun history(){move(Screen.CONVERSATION_HISTORY,"$answerLabel\nORIGINAL AND REVISED ANSWERS ARE KEPT SEPARATELY")}
    fun showTurn(id:String?){
        val c=conversation ?: run{cancelVoice();return}
        val turn=id?.let{key->c.turns.firstOrNull{it.id==key}};if(id!=null&&turn==null)return
        activeTurnId=turn?.id;if(turn!=null)selectedQuestion=turn.questionIndex
        mathDemo=false;lastUsage=turn?.responseUsage;rememberView()
        move(if(displayedMath!=null)Screen.MATH_RESULT else Screen.RESULT,answerLabel)
    }
    fun deleteConversation(){
        if(operation?.isActive==true||storageBusy)return
        storageBusy=true;scope.launch{try{withContext(Dispatchers.IO){conversations.delete();WaveRecorder.cleanup(getApplication())};conversation=null;activeTurnId=null;followCache.clear();selectedQuestion=0;storageBusy=false;move(if(state.mathematics!=null)Screen.MATH_RESULT else Screen.RESULT,"CONVERSATION DELETED — ORIGINAL ANSWER AND PHOTOS KEPT")}
        catch(_:Exception){message("CONVERSATION DELETE FAILED — RETRY")}finally{storageBusy=false}}
    }
    fun clearAudioFiles(){scope.launch{try{withContext(Dispatchers.IO){WaveRecorder.cleanup(getApplication())};message("TEMPORARY AUDIO DELETED")}catch(_:Exception){message("TEMPORARY AUDIO CLEANUP FAILED — RETRY")}}}
    private fun failAnalysis(message: String, code: String) { Diagnostics.event("AI_REQUEST_FAILED", "code=$code"); move(Screen.ANALYSIS_ERROR, message) }
    fun back() { if (storageBusy) return; provisioner.close(); operation?.cancel(); operation = null; move(Screen.HOME, "${state.photos.size} PHOTOS SAVED") }
    override fun onCleared() { provisioner.close(); scope.cancel(); super.onCleared() }
}
