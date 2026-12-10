package com.visionnative.glasses.listening

import com.google.gson.Gson
import com.visionnative.glasses.math.MathContract
import com.visionnative.glasses.model.Photo
import java.util.UUID

data class AudioSegment(val index:Int,val file:String,val sampleRate:Int,val pcmBytes:Int,val status:String="PENDING",val text:String="",val attempts:Int=0,val retryAt:Long=0,val error:String="",val uncertain:Boolean=false){val durationMs get()=pcmBytes*1000L/(sampleRate*2)}
data class PracticeTurn(val id:String,val prompt:String,val attempts:String,val response:String,val transcriptHash:String,val photoIds:List<String>,val model:String)
data class ListeningSession(val version:Int=1,val id:String=UUID.randomUUID().toString(),val createdAt:Long=System.currentTimeMillis(),val segments:List<AudioSegment> = emptyList(),val photos:List<Photo> = emptyList(),val attemptedAnswers:String="",val history:List<PracticeTurn> = emptyList(),val interrupted:Boolean=false,val audioProblem:Boolean=false)
object ListeningRules {
    const val CHUNK_SECONDS=20
    const val MAX_SECONDS=3600
    const val MAX_SEGMENTS=400
    const val MAX_TRANSCRIPT=250000
    const val MAX_TURNS=20
    fun validate(s:ListeningSession):ListeningSession {
        require(s.version==1&&UUID.fromString(s.id).toString()==s.id&&s.createdAt>0)
        require(s.segments.size<=MAX_SEGMENTS&&s.segments.map{it.index}.distinct().size==s.segments.size)
        require(s.segments.map{it.index}==s.segments.map{it.index}.sorted())
        s.segments.forEach{a->require(a.index in 0 until MAX_SEGMENTS&&a.file==fileName(a.index)&&a.sampleRate in listOf(16000,44100,48000)&&a.pcmBytes in 2..a.sampleRate*2*CHUNK_SECONDS&&a.pcmBytes%2==0)
            require(a.status in setOf("PENDING","DONE","FAILED")&&a.text.length<=8000&&a.attempts in 0..1000&&a.retryAt>=0&&a.error.length<=64);if(a.status!="DONE")require(a.text.isEmpty())}
        require(s.segments.sumOf{it.durationMs}<=MAX_SECONDS*1000L+1000)
        require(s.photos.size<=6&&s.photos.map{it.id}.distinct().size==s.photos.size)
        s.photos.forEach{p->require(p.file.matches(Regex("[a-f0-9-]+\\.jpg"))&&p.thumbnail.matches(Regex("[a-f0-9-]+\\.thumb\\.jpg"))&&p.width>0&&p.height>0&&p.bytes>0)}
        require(s.attemptedAnswers.length<=6000&&s.history.size<=MAX_TURNS&&s.history.map{it.id}.distinct().size==s.history.size)
        s.history.forEach{t->require(UUID.fromString(t.id).toString()==t.id&&t.prompt.length<=com.visionnative.glasses.voice.WaveFormat.MAX_TRANSCRIPT&&t.attempts.length<=6000&&t.response.length<=60000&&t.photoIds.size<=6&&t.model.length in 1..128);ListeningFeedback.parse(t.response,s.id,s.segments)}
        return s
    }
    fun chooseActive(sessions:List<ListeningSession>,savedId:String?)=sessions.firstOrNull{it.id==savedId} ?: sessions.maxByOrNull{it.createdAt}
    fun fileName(index:Int)="chunk-%06d.wav".format(java.util.Locale.US,index)
    fun append(s:ListeningSession,a:AudioSegment):ListeningSession {require(a.index==(s.segments.lastOrNull()?.index?.plus(1) ?: 0));return validate(s.copy(segments=s.segments+a))}
    /** Newest recognized words for the live HUD: completed parts only, joined as running text, cut at a word boundary. */
    fun liveTail(s:ListeningSession,maxChars:Int=480):String {
        val all=s.segments.filter{it.status=="DONE"&&it.text.isNotBlank()}.joinToString(" "){it.text.trim()}
        if(all.length<=maxChars)return all
        val cut=all.substring(all.length-maxChars);val space=cut.indexOf(' ')
        return "…"+(if(space in 0..40)cut.substring(space+1) else cut)
    }
    fun transcript(s:ListeningSession):String=s.segments.filter{it.status=="DONE"}.joinToString("\n"){it.text}
    fun complete(s:ListeningSession)=!s.audioProblem&&s.segments.isNotEmpty()&&s.segments.map{it.index}==s.segments.indices.toList()&&s.segments.all{it.status=="DONE"}
    fun transcriptHash(s:ListeningSession)=java.security.MessageDigest.getInstance("SHA-256").digest(transcript(s).toByteArray()).joinToString(""){"%02x".format(it)}
    fun next(s:ListeningSession,now:Long)=s.segments.firstOrNull{it.status!="DONE"&&it.attempts<5&&it.retryAt<=now}
    fun failed(a:AudioSegment,now:Long,code:String):AudioSegment=a.copy(status="FAILED",attempts=a.attempts+1,retryAt=now+minOf(120000L,5000L*(1L shl a.attempts.coerceAtMost(5))),error=code.take(64))
    fun retry(s:ListeningSession)=s.copy(segments=s.segments.map{if(it.status=="DONE")it else it.copy(attempts=0,retryAt=0)})
    fun commitTranscript(s:ListeningSession,index:Int,text:String,uncertain:Boolean=false):ListeningSession {
        require(text.length<=8000);val existing=s.segments.first{it.index==index}
        if(existing.status=="DONE"){require(existing.text==text);return s}
        return validate(s.copy(segments=s.segments.map{if(it.index==index)it.copy(status="DONE",text=text,retryAt=0,error="",uncertain=it.uncertain||uncertain||text.isBlank())else it}))
    }
}
object ListeningCodec {
    fun encode(s:ListeningSession)=Gson().toJson(ListeningRules.validate(s)).also{require(it.length<=3000000)}
    fun decode(text:String):ListeningSession {
        val r=MathContract.strictJsonBounded(text,3000000)
        MathContract.obj(r,setOf("version","id","createdAt","segments","photos","attemptedAnswers","history","interrupted","audioProblem"))
        r.asJsonObject.getAsJsonArray("segments").forEach{MathContract.obj(it,setOf("index","file","sampleRate","pcmBytes","status","text","attempts","retryAt","error","uncertain"))}
        r.asJsonObject.getAsJsonArray("photos").forEach{MathContract.obj(it,setOf("id","file","thumbnail","width","height","bytes"))}
        r.asJsonObject.getAsJsonArray("history").forEach{MathContract.obj(it,setOf("id","prompt","attempts","response","transcriptHash","photoIds","model"))}
        return Gson().fromJson(r,ListeningSession::class.java).let(ListeningRules::validate)
    }
}
