package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.voice.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.model.*
import com.visionnative.glasses.network.ServiceFailure
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.UUID

/** Local fixtures and state/protocol checks. Not microphone or speech-recognition verification. */
object VoiceChecks {
    private var count=0
    private fun test(name:String,f:()->Unit){f();count++;println("PASS $name")}
    private fun rejects(f:()->Unit){var bad=false;try{f()}catch(_:IllegalArgumentException){bad=true};check(bad)}
    private fun code(expected:String,f:()->Unit){try{f();error("Expected failure")}catch(e:ServiceFailure){check(e.code==expected)}}
    fun math():JsonObject=JsonParser.parseString("""{"schema_version":1,"subject":"mathematics","questions":[{"question_number":"2","language":"en","topic":"geometry","problem_statement":"AB = 6 cm, BC = 8 cm, angle B = 90 degrees. Find AC.","givens":["AB = 6 cm","BC = 8 cm"],"find":"AC","steps":[{"id":1,"explanation":"Use the Pythagorean theorem.","latex":"AC^2=AB^2+BC^2","diagram_highlight":[]},{"id":2,"explanation":"Substitute 6 and 8.","latex":"AC=\\sqrt{6^2+8^2}=10","diagram_highlight":[]}],"final_answer_latex":"AC=10\\text{ cm}","final_answer_text":"AC = 10 cm","essential_formula_latex":"a^2+b^2=c^2","diagram":null,"warnings":[],"readability":"readable"}]}""").asJsonObject
    fun scene()=JsonParser.parseString("""{"width":100,"height":100,"projection":"2d","approximate":false,"description":"Altitude AB from A to BC, foot B","objects":[{"type":"point","id":"A","x":15,"y":20,"label":"A"},{"type":"point","id":"B","x":15,"y":80,"label":"B"},{"type":"point","id":"C","x":95,"y":80,"label":"C"},{"type":"highlighted_edge","id":"AB","from":"A","to":"B"},{"type":"segment","id":"BC","from":"B","to":"C"},{"type":"segment","id":"AC","from":"A","to":"C"},{"type":"right_angle","id":"rightB","vertex":"B","from":"A","to":"C","label":null}],"constraints":[{"type":"perpendicular","first":"AB","second":"BC","value":null,"source":"derived"}]}""").asJsonObject
    fun conversation():ConversationSession {
        val m=math();val q=m.getAsJsonArray("questions")[0].deepCopy().asJsonObject;q.addProperty("question_number","3");q.addProperty("problem_statement","Question three is a DIFFERENT exercise; do not use question two's steps.");m.getAsJsonArray("questions").add(q)
        val id="a1234567-1234-1234-1234-123456789abc"
        return ConversationRules.create(LearningSubject.GEOMETRY,listOf(Photo(id,"$id.jpg","$id.thumb.jpg",640,480,1000)),MathSavedResult.encode(m.toString()),"gpt-6.2-sol","resp_original_fixture")
    }
    fun answer(index:Int=0,kind:String="explanation",diagram:Boolean=false):String {
        val m=math();m.getAsJsonArray("questions")[0].asJsonObject.apply{addProperty("question_number",if(index==0)"2" else "3");if(diagram)add("diagram",scene())}
        return JsonObject().apply{addProperty("schema_version",1);addProperty("question_index",index);addProperty("kind",kind);addProperty("explanation","Step two substitutes the given lengths 6 and 8 into the theorem.");addProperty("answer_text","The square root of 36 + 64 is 10 cm.");add("mathematics",m);addProperty("requires_visual_review",false);addProperty("visual_reason","")}.toString()
    }
    fun turn(index:Int=0,parent:String?=null,kind:String="explanation")=FollowUpTurn(UUID.randomUUID().toString(),index,parent,"Explain the second step",answer(index,kind,kind=="diagram_update"),"gpt-6.2-sol","resp_followup_fixture",null,null)
    @JvmStatic fun main(args:Array<String>){
        test("microphone permission blocks every recording route"){check(VoicePolicy.route(false,true,true,true)==VoiceRoute.PERMISSION_REQUIRED)}
        test("on-device recognition preferred"){check(VoicePolicy.route(true,true,true,false)==VoiceRoute.ON_DEVICE)}
        test("available system recognizer selected"){check(VoicePolicy.route(true,false,true,false)==VoiceRoute.SYSTEM)}
        test("recognition service unavailable selects WAV fallback"){check(VoicePolicy.route(true,false,false,false)==VoiceRoute.OPENAI_WAV)}
        test("explicit audio mode selects direct transcription"){check(VoicePolicy.route(true,true,true,true)==VoiceRoute.OPENAI_WAV)}
        test("tap-to-speak cannot send question"){rejects{TranscriptGate().send()}}
        test("listening cannot send question"){val g=TranscriptGate();g.listen();rejects{g.send()}}
        test("audio processing cannot send question"){val g=TranscriptGate();g.listen();g.processing();rejects{g.send()}}
        test("empty transcript rejected"){val g=TranscriptGate();g.listen();rejects{g.transcript("   ")}}
        test("multilingual transcripts preserved without translation"){listOf("Explain the second step","Объясни второй шаг","Мына есепті қазақша түсіндір.").forEach{t->val g=TranscriptGate();g.listen();g.transcript(t);check(g.text==t&&g.stage==VoiceStage.WAITING_FOR_CONFIRMATION)}}
        test("explicit transcript confirmation required once"){val g=TranscriptGate();g.listen();g.processing();g.transcript("Why this formula?");check(g.send()=="Why this formula?");rejects{g.send()}}
        test("recording cancellation erases draft and disallows send"){val g=TranscriptGate();g.listen();g.cancel();check(g.text.isEmpty());rejects{g.send()}}
        test("recognition interrupted to retry state"){val g=TranscriptGate();g.listen();g.error();g.listen();check(g.stage==VoiceStage.LISTENING)}
        test("oversized and control-character transcripts rejected"){rejects{TranscriptRules.clean("a".repeat(6001))};check(TranscriptRules.clean("a".repeat(6000)).length==6000);run{};rejects{TranscriptRules.clean("bad\u0000text")}}
        test("25-second PCM16 WAV header exact"){val h=WaveFormat.header(16000,32000);val b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);check(h.size==44&&String(h,0,4)=="RIFF"&&String(h,8,8)=="WAVEfmt "&&b.getInt(4)==32036&&b.getInt(24)==16000&&b.getShort(22).toInt()==1&&b.getShort(34).toInt()==16&&b.getInt(40)==32000)}
        test("WAV size/sample limits enforced"){rejects{WaveFormat.header(8000,32000)};rejects{WaveFormat.header(16000,3)};rejects{WaveFormat.header(16000,16000*2*241)};check(WaveFormat.header(16000,16000*2*240).size==44)}
        test("temporary recording cleanup leaves photos intact"){val dir=Files.createTempDirectory("vision-voice-fixture").toFile();try{val wav=java.io.File(dir,"test.wav").apply{writeBytes(WaveFormat.header(16000,2)+byteArrayOf(1,0))};val jpg=java.io.File(dir,"photo.jpg").apply{writeText("not a photo; cleanup boundary fixture")};check(AudioFiles.cleanup(dir)==1&&!wav.exists()&&jpg.exists());check(AudioFiles.cleanup(dir)==0)}finally{dir.deleteRecursively()}}
        test("transcription endpoint/model use current documented API"){check(TranscriptionProtocol.ENDPOINT=="https://api.openai.com/v1/audio/transcriptions"&&TranscriptionProtocol.MODEL=="gpt-transcribe")}
        test("actual Russian transcription JSON parsed"){check(TranscriptionProtocol.parse("""{"text":"Объясни второй шаг","languages":[{"code":"ru"}]}""",200).text=="Объясни второй шаг")}
        test("actual Kazakh transcription JSON parsed"){check(TranscriptionProtocol.parse("""{"text":"Сызбаны қайта сал.","languages":[{"code":"kk"}]}""",200).text=="Сызбаны қайта сал.")}
        test("empty speech and invalid transcription fail clearly"){code("EMPTY_TRANSCRIPT"){TranscriptionProtocol.parse("""{"text":""}""",200)};code("TRANSCRIPTION_FORMAT"){TranscriptionProtocol.parse("<html>",200)}}
        test("transcription authentication separate from rate limit"){code("AUTHENTICATION"){TranscriptionProtocol.parse("{}",401)};code("RATE_LIMIT"){TranscriptionProtocol.parse("{}",429)}}
        test("transcription quota failure retained"){code("QUOTA_BILLING"){TranscriptionProtocol.parse("""{"error":{"code":"insufficient_quota"}}""",429)}}
        test("transcription usage separate from response usage"){val r=TranscriptionProtocol.parse("""{"text":"Why?","usage":{"type":"tokens","input_tokens":12,"output_tokens":3,"total_tokens":15}}""",200);check(r.usage!!.contains("15"));check(TranscriptionProtocol.parse("""{"text":"Why?"}""",200).usage==null)}
        test("unavailable transcription model never silently changes models"){code("TRANSCRIBE_MODEL"){TranscriptionProtocol.parse("{}",404)}}
        test("audio upload limits reported as audio errors"){code("AUDIO_TOO_LARGE"){TranscriptionProtocol.parse("{}",413)}}
        val c=conversation()
        test("original photographs recognized problem formulas and steps saved"){check(c.photos.size==1&&ConversationRules.questionCount(c)==2);check(c.original.contains("Substitute 6 and 8"));check(c.original.contains("sqrt"));check(c.responseId=="resp_original_fixture")}
        test("local context binds correct exercise"){val ctx=FollowUpProtocol.context(c,0,null);check(ctx["question_number"].asString=="2"&&ctx.toString().contains("AB = 6")&&!ctx.toString().contains("DIFFERENT exercise"))}
        test("selected second exercise never receives first question context"){val ctx=FollowUpProtocol.context(c,1,null);check(ctx["question_number"].asString=="3"&&ctx.toString().contains("DIFFERENT exercise"))}
        test("step two refers to exact original solution"){val ctx=FollowUpProtocol.context(c,0,null);check(ctx.getAsJsonObject("original_problem_and_solution").getAsJsonArray("steps")[1].asJsonObject["explanation"].asString=="Substitute 6 and 8.")}
        test("manual request contains confirmed transcript and schema"){val out=StringBuilder();FollowUpProtocol.write(c,0,null,"Explain the second step","gpt-6.2-sol"){out.append(it)};val r=JsonParser.parseString(out.toString()).asJsonObject;check(out.contains("Explain the second step")&&out.contains("Substitute 6 and 8"));check(r.getAsJsonObject("text").getAsJsonObject("format")["strict"].asBoolean);check(!r["store"].asBoolean&&!r.has("previous_response_id"));check(!out.contains("input_image"))}
        test("photos attached only on explicit reattachment path"){val out=StringBuilder();FollowUpProtocol.write(c,0,null,"Check label on photo","gpt-6.2-sol",1,{byteArrayOf(-1,-40,-1,-39)}){out.append(it)};check(Regex("input_image").findAll(out).count()==1)}
        test("out-of-range selected question rejected"){rejects{FollowUpProtocol.context(c,2,null)}}
        test("valid structured follow-up renders math document"){val a=FollowUpContract.parse(answer(),0,"2");check(a.math?.questions?.single()?.steps?.size==2)}
        test("follow-up pinned to the selected exercise, never re-targeted"){val a=FollowUpContract.parse(answer(1),0,"2");check(a.questionIndex==0&&a.math!!.questions.single().number=="2");check(FollowUpContract.parse(answer(),0,"3").math!!.questions.single().number=="3")}
        test("correction explicitly retained as new answer kind"){val a=FollowUpContract.parse(answer(kind="correction"),0,"2");check(a.kind=="correction")}
        test("hint can remain concise plain text"){val r=JsonParser.parseString(answer()).asJsonObject;r.add("mathematics",JsonNull.INSTANCE);r.addProperty("kind","hint");r.addProperty("answer_text","Which side lies opposite the right angle?");val a=FollowUpContract.parse(r.toString(),0,"2");check(a.kind=="hint"&&a.math==null)}
        test("diagram correction validates altitude and right angle"){val a=FollowUpContract.parse(answer(kind="diagram_update",diagram=true),0,"2");check(a.math!!.questions.single().scene!!.objects.any{it.id=="rightB"})}
        test("invalid revised diagram rejected not silently accepted"){val r=JsonParser.parseString(answer(kind="diagram_update",diagram=true)).asJsonObject;val s=r.getAsJsonObject("mathematics").getAsJsonArray("questions")[0].asJsonObject.getAsJsonObject("diagram");s.getAsJsonArray("objects")[0].asJsonObject.addProperty("x",-1);val a=FollowUpContract.parse(r.toString(),0,"2");check(a.kind=="explanation"&&a.math?.questions?.single()?.scene==null)}
        test("unannounced diagram replacement dropped, explanation kept"){val a=FollowUpContract.parse(answer(diagram=true),0,"2");check(a.kind!="diagram_update"&&a.math!!.questions.single().scene==null)}
        test("visual uncertainty requires reason"){val r=JsonParser.parseString(answer()).asJsonObject;r.addProperty("requires_visual_review",true);check(FollowUpContract.parse(r.toString(),0,"2").visualReason.isNotBlank());r.addProperty("visual_reason","Vertex label unreadable; attach original.");check(FollowUpContract.parse(r.toString(),0,"2").requiresVisualReview)}
        test("raw LaTeX in plain follow-up field made readable, never shown raw"){val r=JsonParser.parseString(answer()).asJsonObject;r.addProperty("answer_text","\\frac{1}{2}");check(!FollowUpContract.parse(r.toString(),0,"2").answerText.contains("\\frac"))}
        test("malformed output rejected; unknown fields ignored, never rendered"){rejects{FollowUpContract.parse("{bad}",0,"2")};rejects{FollowUpContract.parse("""{"kind":"hint","explanation":"","answer_text":""}""",0,"2")};val r=JsonParser.parseString(answer()).asJsonObject;r.addProperty("script","x");val base=FollowUpContract.parse(answer(),0,"2");val withExtra=FollowUpContract.parse(r.toString(),0,"2");check(withExtra.explanation==base.explanation&&withExtra.answerText==base.answerText&&!withExtra.answerText.contains("script"))}
        val t=turn();val withFirst=ConversationRules.append(c,t)
        test("adding follow-up preserves original solution/photos"){check(withFirst.original==c.original&&withFirst.photos==c.photos&&c.turns.isEmpty())}
        test("revised diagram becomes separate history version"){val revised=ConversationRules.append(withFirst,turn(parent=t.id,kind="diagram_update"));check(revised.turns.size==2&&revised.original==c.original&&revised.turns[0]==t);check(FollowUpContract.parse(revised.turns[1].response,0,"2").kind=="diagram_update")}
        test("history persists through process-restart codec"){val decoded=ConversationCodec.decode(ConversationCodec.encode(withFirst));check(decoded==withFirst);check(FollowUpProtocol.context(decoded,0,t.id).toString().contains("Explain the second step"))}
        test("different photo/session binding rejected"){check(ConversationRules.matches(c,c.photos,c.original));check(!ConversationRules.matches(c,c.photos,c.original+"changed"));check(!ConversationRules.matches(c,emptyList(),c.original))}
        test("history ancestry never crosses exercises"){rejects{ConversationRules.append(withFirst,turn(1,t.id))}}
        test("original branch excludes later unrelated follow-ups"){check(FollowUpProtocol.context(withFirst,0,null).getAsJsonArray("history").size()==0)}
        test("follow-up branch includes selected current answer"){val ctx=FollowUpProtocol.context(withFirst,0,t.id);check(ctx.getAsJsonArray("history").size()==1&&ctx.getAsJsonObject("currently_viewed_solution")["kind"].asString=="explanation")}
        test("expired remote response ID is not a dependency"){val changed=c.copy(responseId="resp_expired_fixture");val out=StringBuilder();FollowUpProtocol.write(changed,0,null,"Why?","gpt-6.2-sol"){out.append(it)};check(!out.contains("resp_expired_fixture")&&!out.contains("previous_response_id"))}
        test("history truncation keeps current diagram version explicitly"){var s=ConversationRules.append(c,turn(kind="diagram_update"));var last=s.turns.last().id;repeat(7){val t=turn(parent=last);s=ConversationRules.append(s,t);last=t.id};val context=FollowUpProtocol.context(s,0,last);check(context["omitted_older_turns"].asInt==2);check(context.getAsJsonObject("currently_viewed_diagram")["description"].asString.contains("Altitude"))}
        test("history turn limit prevents unlimited follow-ups"){var s=c;repeat(ConversationRules.MAX_TURNS){s=ConversationRules.append(s,turn())};rejects{ConversationRules.append(s,turn())}}
        test("unknown conversation schema rejected"){val r=JsonParser.parseString(ConversationCodec.encode(c)).asJsonObject;r.addProperty("version",2);rejects{ConversationCodec.decode(r.toString())}}
        test("conversation unknown fields and duplicate JSON rejected"){val json=ConversationCodec.encode(c);rejects{ConversationCodec.decode(json.dropLast(1)+",\"extra\":1}")};rejects{ConversationCodec.decode(json.replace("\"version\":1","\"version\":1,\"version\":1"))}}
        test("voice state machine blocks unconfirmed AI call"){val m=StateMachine(Screen.VOICE_READY);check(!m.move(Screen.VOICE_THINKING));check(m.move(Screen.VOICE_LISTENING)&&m.move(Screen.VOICE_PROCESSING)&&m.move(Screen.VOICE_CONFIRMATION)&&m.move(Screen.VOICE_THINKING))}
        test("follow-up timeout allows review retry without recapture"){val m=StateMachine(Screen.VOICE_THINKING);check(m.move(Screen.VOICE_ERROR)&&m.move(Screen.VOICE_CONFIRMATION)&&m.move(Screen.VOICE_THINKING))}
        test("voice screens can cancel back to original math result"){listOf(Screen.VOICE_READY,Screen.VOICE_LISTENING,Screen.VOICE_PROCESSING,Screen.VOICE_CONFIRMATION,Screen.VOICE_THINKING,Screen.VOICE_ERROR).forEach{check(StateMachine(it).move(Screen.MATH_RESULT))}}
        test("touchpad new actions advance one item through gate"){val n=MathNavigation();val g=com.visionnative.glasses.input.NavigationGate();if(g.accept(com.visionnative.glasses.input.InputAction.NEXT,1000))n.move(1);if(g.accept(com.visionnative.glasses.input.InputAction.NEXT,1010))n.move(1);check(n.selected==1);check(MathAction.values().any{it==MathAction.ASK_VOICE})}
        println("$count voice/context checks passed (local fixtures; no microphone, speech service, live AI or physical device)")
    }
}
