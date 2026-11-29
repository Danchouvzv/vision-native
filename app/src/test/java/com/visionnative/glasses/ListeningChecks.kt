package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.listening.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.model.*
import com.visionnative.glasses.voice.*
import java.nio.file.Files
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

/** Local PCM/JSON/storage fixtures, NOT real speech, microphone, AI or Rokid tests. */
object ListeningChecks {
    private var count=0
    private fun test(name:String,action:()->Unit){action();count++;println("PASS $name")}
    private fun rejects(action:()->Unit){var failed=false;try{action()}catch(_:IllegalArgumentException){failed=true};check(failed)}
    private fun segment(i:Int,text:String="",status:String=if(text.isEmpty())"PENDING" else "DONE")=AudioSegment(i,ListeningRules.fileName(i),16000,640000,status,text)
    private fun session(n:Int=2)=ListeningSession(segments=(0 until n).map{segment(it)})
    private fun photo():Photo {val id=UUID.randomUUID().toString();return Photo(id,"$id.jpg","$id.thumb.jpg",640,480,1000)}
    private fun ready():ListeningSession=ListeningRules.commitTranscript(ListeningRules.commitTranscript(session(),1,"The train leaves at six."),0,"Welcome to this English practice.").copy(photos=listOf(photo()),attemptedAnswers="Question 1: six")
    private fun feedback(s:ListeningSession,quote:String="The train leaves at six.",index:Int=1)=JsonObject().apply{
        addProperty("schema_version",1);addProperty("session_id",s.id)
        add("items",JsonArray().apply{add(JsonObject().apply{addProperty("question_number","1");addProperty("exercise_type","gap_filling");addProperty("attempted_answer","six");addProperty("feedback","The attempt matches the transcript.");addProperty("explanation","The departure time is explicitly stated.");add("evidence",JsonArray().apply{add(JsonObject().apply{addProperty("segment_index",index);addProperty("quote",quote)})})})})
        addProperty("follow_up_answer","");add("warnings",JsonArray())
    }
    private fun temp(action:(File)->Unit){val dir=Files.createTempDirectory("listening-local-fixture").toFile();try{action(dir)}finally{check(dir.deleteRecursively())}}
    @JvmStatic fun main(args:Array<String>){
        test("Listening nested under Subjects English only"){val gate=StateMachine();check(!gate.move(Screen.LISTENING_HOME));check(gate.move(Screen.SUBJECTS)&&gate.move(Screen.ENGLISH_MENU)&&gate.move(Screen.LISTENING_HOME))}
        test("English photo flow remains non-mathematical"){check(!LearningSubject.ENGLISH.isMath&&!LearningSubject.GENERAL.isMath&&LearningSubject.GEOMETRY.isMath&&LearningSubject.MATHEMATICS.isMath);check(StateMachine(Screen.ENGLISH_MENU).move(Screen.HOME))}
        test("Listening camera returns to its session"){check(StateMachine(Screen.LISTENING_HOME).move(Screen.CAMERA_OPENING));check(StateMachine(Screen.CAPTURE_SUCCESS).move(Screen.LISTENING_HOME))}
        test("new session unique ID and zero audio"){val a=ListeningSession();val b=ListeningSession();check(a.id!=b.id&&a.segments.isEmpty()&&a.photos.isEmpty());ListeningRules.validate(a)}
        test("20-second chunks and 60-minute bounded recording"){check(ListeningRules.CHUNK_SECONDS==20&&ListeningRules.MAX_SECONDS>=2400&&ListeningRules.MAX_SECONDS<=3600)}
        test("segment append ordered and sequential"){val s=ListeningRules.append(ListeningSession(),segment(0));check(ListeningRules.append(s,segment(1)).segments.map{it.index}==listOf(0,1))}
        test("out-of-sequence append rejected"){rejects{ListeningRules.append(ListeningSession(),segment(1))}}
        test("duplicate segment IDs rejected"){rejects{ListeningRules.validate(session().copy(segments=listOf(segment(0),segment(0))))}}
        test("out-of-order segment array rejected"){rejects{ListeningRules.validate(session().copy(segments=listOf(segment(1),segment(0))))}}
        test("unsafe audio paths rejected"){rejects{ListeningRules.validate(session(1).copy(segments=listOf(segment(0).copy(file="../other.wav"))))}}
        test("invalid rate and odd PCM size rejected"){rejects{ListeningRules.validate(session(1).copy(segments=listOf(segment(0).copy(sampleRate=8000))))};rejects{ListeningRules.validate(session(1).copy(segments=listOf(segment(0).copy(pcmBytes=3))))}}
        test("pending audio cannot already contain transcript"){rejects{ListeningRules.validate(session(1).copy(segments=listOf(segment(0).copy(text="invented"))))}}
        test("out-of-order completion preserves chronological transcript"){val s=ready();check(ListeningRules.transcript(s)=="Welcome to this English practice.\nThe train leaves at six.")}
        test("pending gap blocks feedback"){check(!ListeningRules.complete(ListeningRules.commitTranscript(session(),1,"later")))}
        test("missing initial segment blocks completeness"){check(!ListeningRules.complete(ListeningSession(segments=listOf(segment(1,"later")))))}
        test("same completed segment is idempotent"){val s=ready();check(ListeningRules.commitTranscript(s,1,"The train leaves at six.")==s)}
        test("different retry cannot overwrite completed transcript"){rejects{ListeningRules.commitTranscript(ready(),1,"changed")}}
        test("empty actual API transcription is uncertain, not fabricated"){val s=ListeningRules.commitTranscript(session(1),0,"");check(s.segments[0].status=="DONE"&&s.segments[0].uncertain&&s.segments[0].text=="")}
        test("listening parser preserves blank output without fake speech"){val r=TranscriptionProtocol.parse("""{"text":""}""",200,true);check(r.text.isEmpty());check(runCatching{TranscriptionProtocol.parse("""{"text":""}""",200)}.isFailure)}
        test("English text punctuation preserved verbatim"){val t="Well, it's six—not seven.\nYes?";val json=JsonObject().apply{addProperty("text",t)};check(TranscriptionProtocol.parse(json.toString(),200,true).text==t)}
        test("network failures create bounded delayed retry"){val a=ListeningRules.failed(segment(0),1000,"DNS");check(a.status=="FAILED"&&a.attempts==1&&a.retryAt==6000L);check(ListeningRules.next(ListeningSession(segments=listOf(a)),5999)==null);check(ListeningRules.next(ListeningSession(segments=listOf(a)),6000)!=null)}
        test("five failed attempts stop automatic requests"){var a=segment(0);repeat(5){a=ListeningRules.failed(a,0,"TIMEOUT")};check(ListeningRules.next(ListeningSession(segments=listOf(a)),Long.MAX_VALUE)==null)}
        test("manual retry preserves successful segments and transcript"){val s=ready().copy(segments=listOf(ready().segments[0],ListeningRules.failed(segment(1),0,"NETWORK_IO")));val retry=ListeningRules.retry(s);check(retry.segments[0]==s.segments[0]&&retry.segments[1].attempts==0&&retry.segments[1].retryAt==0L)}
        test("taking additional photos retains transcript and attempts"){val s=ready();val next=ListeningRules.validate(s.copy(photos=s.photos+photo()));check(next.segments==s.segments&&next.attemptedAnswers==s.attemptedAnswers)}
        test("more than six question photos rejected"){rejects{ListeningRules.validate(ready().copy(photos=(0..6).map{photo()}))}}
        test("session codec survives restart including pending retries"){val s=ready().copy(interrupted=true);check(ListeningCodec.decode(ListeningCodec.encode(s))==s)}
        test("unknown session version rejected"){val r=JsonParser.parseString(ListeningCodec.encode(ready())).asJsonObject;r.addProperty("version",2);rejects{ListeningCodec.decode(r.toString())}}
        test("unknown session fields rejected"){val r=JsonParser.parseString(ListeningCodec.encode(ready())).asJsonObject;r.addProperty("extra",true);rejects{ListeningCodec.decode(r.toString())}}
        test("malformed session JSON rejected"){rejects{ListeningCodec.decode("{bad")}}
        test("exact transcript evidence accepted"){val s=ready();check(ListeningFeedback.parse(feedback(s).toString(),s.id,s.segments).contains("[Segment 2] The train leaves at six."))}
        test("invented transcript quotation rejected"){val s=ready();rejects{ListeningFeedback.parse(feedback(s,"The train leaves at seven.").toString(),s.id,s.segments)}}
        test("undefined evidence segment rejected"){val s=ready();rejects{ListeningFeedback.parse(feedback(s,index=99).toString(),s.id,s.segments)}}
        test("feedback from another session rejected"){val s=ready();rejects{ListeningFeedback.parse(feedback(s).toString(),UUID.randomUUID().toString(),s.segments)}}
        test("unsupported exercise type rejected"){val s=ready();val r=feedback(s);r.getAsJsonArray("items")[0].asJsonObject.addProperty("exercise_type","invented");rejects{ListeningFeedback.parse(r.toString(),s.id,s.segments)}}
        test("feedback history persists without altering original transcript"){val s=ready();val t=PracticeTurn(UUID.randomUUID().toString(),"Explain time",s.attemptedAnswers,feedback(s).toString(),ListeningRules.transcriptHash(s),s.photos.map{it.id},"gpt-6.2-sol");val next=s.copy(history=listOf(t));check(ListeningCodec.decode(ListeningCodec.encode(next))==next&&next.segments==s.segments)}
        test("request contains all transcript and actual attempted answers"){val s=ready();val out=StringBuilder();ListeningFeedback.request(s,"Explain my answer","gpt-6.2-sol",{byteArrayOf(-1,-40,-1,-39)}){out.append(it)};val r=JsonParser.parseString(out.toString()).asJsonObject;val c=JsonParser.parseString(r.getAsJsonArray("input")[1].asJsonObject.getAsJsonArray("content")[0].asJsonObject["text"].asString).asJsonObject;check(c["attempted_answers"].asString==s.attemptedAnswers);check(c.getAsJsonArray("transcript_segments").size()==2);check(c.getAsJsonArray("transcript_segments")[1].asJsonObject["text"].asString==s.segments[1].text);check(!r["store"].asBoolean&&r.getAsJsonObject("text").getAsJsonObject("format")["strict"].asBoolean)}
        test("pending transcripts never open image upload path"){var called=false;rejects{ListeningFeedback.request(session().copy(photos=listOf(photo()),attemptedAnswers="1 A"),"feedback","gpt-6.2-sol",{called=true;byteArrayOf()}){}};check(!called)}
        test("missing attempts prevent feedback request"){rejects{ListeningFeedback.request(ready().copy(attemptedAnswers=""),"feedback","gpt-6.2-sol",{byteArrayOf()}){}}}
        test("request includes real follow-up history"){val s=ready();val t=PracticeTurn(UUID.randomUUID().toString(),"prior learner question",s.attemptedAnswers,feedback(s).toString(),ListeningRules.transcriptHash(s),s.photos.map{it.id},"gpt-6.2-sol");val out=StringBuilder();ListeningFeedback.request(s.copy(history=listOf(t)),"explain again","gpt-6.2-sol",{byteArrayOf(-1,-40,-1,-39)}){out.append(it)};check(out.contains("prior learner question")&&out.contains("explain again"))}
        test("rolling backup writes valid PCM WAV and bounded header"){temp{dir->val w=AudioBackup(dir,0,16000);w.append(ByteArray(32000){1},32000);val a=w.finish()!!;check(a.pcmBytes==32000&&a.durationMs==1000L&&AudioBackup.inspect(File(dir,a.file))==a);check(w.finish()==null)}}
        test("short final recording tail is retained"){temp{dir->val w=AudioBackup(dir,0,48000);w.append(ByteArray(9600),9600);val a=w.finish()!!;check(a.durationMs==100L)}}
        test("partial audio backup repaired after interrupted header write"){temp{dir->val part=File(dir,"chunk-000000.part");RandomAccessFile(part,"rw").use{it.write(WaveFormat.header(16000,2));it.write(ByteArray(32000))};val recovered=AudioBackup.recover(dir);check(recovered.single().pcmBytes==32000&&!part.exists());val data=File(dir,recovered.single().file).readBytes();check(java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(40)==32000)}}
        test("zero-audio partial removed without deleting other files"){temp{dir->File(dir,"chunk-000000.part").writeBytes(WaveFormat.header(16000,2));val other=File(dir,"preserved.txt").apply{writeText("keep")};check(AudioBackup.recover(dir).isEmpty()&&!File(dir,"chunk-000000.part").exists()&&other.exists())}}
        test("invalid nonempty audio retained for recovery, not transcribed"){temp{dir->val bad=File(dir,"chunk-000000.part").apply{writeBytes(ByteArray(100))};check(AudioBackup.recover(dir).isEmpty()&&bad.exists())}}
        test("backup writer does not overwrite existing audio"){temp{dir->val w=AudioBackup(dir,0,16000);w.append(ByteArray(2),2);w.finish();check(runCatching{AudioBackup(dir,0,16000)}.isFailure)}}
        test("file backup can resume with next chronological chunk"){temp{dir->repeat(2){i->val w=AudioBackup(dir,i,16000);w.append(ByteArray(3200),3200);w.finish()};check(AudioBackup.recover(dir).map{it.index}==listOf(0,1))}}
        test("40-minute synthetic PCM backup uses bounded 20-second files"){temp{dir->var s=ListeningSession();val pcm=ByteArray(640000);repeat(120){i->val w=AudioBackup(dir,i,16000);w.append(pcm,pcm.size);s=ListeningRules.append(s,w.finish()!!)};check(s.segments.sumOf{it.durationMs}==2400000L);check(dir.listFiles()!!.size==120);val restored=AudioBackup.recover(dir);check(restored==s.segments);check(ListeningCodec.decode(ListeningCodec.encode(s))==s)}}
        test("all 120 segments retained in long-session request"){val s=ListeningSession(segments=(0 until 120).map{segment(it,"English segment $it")},photos=listOf(photo()),attemptedAnswers="Question 1 A");val out=StringBuilder();ListeningFeedback.request(s,"feedback","gpt-6.2-sol",{byteArrayOf(-1,-40,-1,-39)}){out.append(it)};check(out.contains("English segment 0")&&out.contains("English segment 119"));val context=JsonParser.parseString(JsonParser.parseString(out.toString()).asJsonObject.getAsJsonArray("input")[1].asJsonObject.getAsJsonArray("content")[0].asJsonObject["text"].asString).asJsonObject;check(context.getAsJsonArray("transcript_segments").size()==120)}
        test("60-minute session limit enforced"){rejects{ListeningRules.validate(ListeningSession(segments=(0..180).map{segment(it)}))}}
        test("corrupt local backup blocks a complete transcript claim"){check(!ListeningRules.complete(ready().copy(audioProblem=true)))}
        test("invalid finalized WAV header retained but excluded from recovery"){temp{dir->val w=AudioBackup(dir,0,16000);w.append(ByteArray(32000),32000);val a=w.finish()!!;val file=File(dir,a.file);RandomAccessFile(file,"rw").use{it.seek(40);it.write(byteArrayOf(0,0,0,0))};check(AudioBackup.recover(dir).isEmpty()&&file.exists())}}
        test("odd interrupted PCM tail repaired at complete sample boundary"){temp{dir->val f=File(dir,"chunk-000000.part");RandomAccessFile(f,"rw").use{it.write(WaveFormat.header(16000,2));it.write(ByteArray(32001))};val a=AudioBackup.recover(dir).single();check(a.pcmBytes==32000&&File(dir,a.file).length()==32044L)}}
        test("empty structured feedback never passes as actual success"){val s=ready();val r=feedback(s);r.add("items",JsonArray());rejects{ListeningFeedback.parse(r.toString(),s.id,s.segments)}}
        test("follow-up targets the feedback the learner is viewing"){val s=ready();val first=PracticeTurn(UUID.randomUUID().toString(),"first question","first attempt",feedback(s).toString(),ListeningRules.transcriptHash(s),s.photos.map{it.id},"gpt-6.2-sol");val second=first.copy(id=UUID.randomUUID().toString(),attempts="new attempt");val out=StringBuilder();ListeningFeedback.request(s.copy(history=listOf(first,second)),"explain this","gpt-6.2-sol",{byteArrayOf(-1,-40,-1,-39)},0){out.append(it)};val c=JsonParser.parseString(JsonParser.parseString(out.toString()).asJsonObject.getAsJsonArray("input")[1].asJsonObject.getAsJsonArray("content")[0].asJsonObject["text"].asString).asJsonObject;check(c["currently_viewed_feedback_index"].asInt==0&&c["currently_viewed_attempts"].asString=="first attempt")}
        test("restart selects the saved session rather than a newer unrelated recording"){val old=ListeningSession(createdAt=1000);val recent=ListeningSession(createdAt=2000);check(ListeningRules.chooseActive(listOf(recent,old),old.id)==old);check(ListeningRules.chooseActive(listOf(old,recent),"missing")==recent)}
        test("voice recording does not alter primary photo state machine"){check(StateMachine(Screen.CAMERA_READY).move(Screen.CAPTURING));check(!StateMachine(Screen.CAMERA_READY).move(Screen.LISTENING_RECORDING))}
        println("$count listening checks passed (synthetic PCM/local fixtures; NOT real microphone, API or hardware)")
    }
}
