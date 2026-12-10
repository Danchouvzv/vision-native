package com.visionnative.glasses.voice

import com.google.gson.*
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.model.Photo
import java.security.MessageDigest
import java.util.UUID

/** Immutable local history. Original photos/solution never mutate when adding a follow-up. */
data class ConversationSession(val version:Int,val id:String,val subject:String,val submode:String,val photos:List<Photo>,val original:String,val model:String,val responseId:String?,val turns:List<FollowUpTurn>)
data class FollowUpTurn(val id:String,val questionIndex:Int,val parentId:String?,val transcript:String,val response:String,val model:String,val responseId:String,val transcriptionUsage:String?,val responseUsage:ApiUsage?)
data class FollowUpAnswer(val questionIndex:Int,val kind:String,val explanation:String,val answerText:String,val math:MathDocument?,val requiresVisualReview:Boolean,val visualReason:String)

object ConversationRules {
    const val MAX_TURNS=12
    fun create(subject:LearningSubject,photos:List<Photo>,original:String,model:String,responseId:String?)=
        ConversationSession(1,UUID.randomUUID().toString(),subject.name,if(subject==LearningSubject.GEOMETRY)"GEOMETRY" else "DEFAULT",photos.toList(),original,model,responseId,emptyList()).also(::validate)
    private val originalCache=linkedMapOf<String,MathDocument>()
    @Synchronized private fun originalMath(c:ConversationSession):MathDocument? {
        if(!c.original.startsWith(MathSavedResult.PREFIX))return null
        return originalCache[c.original] ?: MathSavedResult.decode(c.original)!!.also{originalCache[c.original]=it;if(originalCache.size>3)originalCache.remove(originalCache.keys.first())}
    }
    fun questionCount(c:ConversationSession)=originalMath(c)?.questions?.size ?: 1
    fun questionNumber(c:ConversationSession,index:Int)=originalMath(c)?.questions?.getOrNull(index)?.number ?: "1"
    fun matches(c:ConversationSession,photos:List<Photo>,original:String)=c.photos==photos && c.original==original
    fun binding(c:ConversationSession)=MessageDigest.getInstance("SHA-256").digest((c.original+c.photos.joinToString{it.id}).toByteArray()).joinToString(""){"%02x".format(it)}
    fun validate(c:ConversationSession) {
        require(c.version==1&&UUID.fromString(c.id).toString()==c.id)
        require(c.subject in LearningSubject.values().map{it.name}&&c.submode in setOf("GEOMETRY","DEFAULT"))
        require(c.photos.size in 1..6&&c.photos.map{it.id}.distinct().size==c.photos.size)
        c.photos.forEach{require(it.id.length in 1..80&&it.file.matches(Regex("[A-Za-z0-9_-]+\\.jpg"))&&it.thumbnail.matches(Regex("[A-Za-z0-9_-]+(?:\\.thumb)?\\.jpg"))&&it.width>0&&it.height>0&&it.bytes>0)}
        require(c.original.isNotBlank()&&c.original.length<=120020&&ResponsesProtocol.validModel(c.model))
        val count=questionCount(c);require(c.turns.size<=MAX_TURNS&&c.turns.map{it.id}.distinct().size==c.turns.size)
        val seen=mutableMapOf<String,FollowUpTurn>()
        c.turns.forEach{t->
            require(UUID.fromString(t.id).toString()==t.id&&t.questionIndex in 0 until count&&TranscriptRules.valid(t.transcript)&&t.response.length<=60000&&ResponsesProtocol.validModel(t.model)&&t.responseId.length in 1..128)
            require(t.parentId==null||seen[t.parentId]?.questionIndex==t.questionIndex)
            FollowUpContract.parse(t.response,t.questionIndex,questionNumber(c,t.questionIndex))
            require(t.transcriptionUsage==null||t.transcriptionUsage.length<=256)
            t.responseUsage?.let{u->require(u.input>=0&&u.output>=0&&u.total.toLong()==u.input.toLong()+u.output&& (u.cachedInput==null||u.cachedInput in 0..u.input))}
            seen[t.id]=t
        }
    }
    fun append(c:ConversationSession,t:FollowUpTurn):ConversationSession=c.copy(turns=c.turns+t).also(::validate)
    fun ancestry(c:ConversationSession,question:Int,parent:String?):List<FollowUpTurn> {
        val result=mutableListOf<FollowUpTurn>();var id=parent
        while(id!=null){val turn=c.turns.firstOrNull{it.id==id} ?: throw IllegalArgumentException("Unknown context");require(turn.questionIndex==question&&result.size<MAX_TURNS);result.add(turn);id=turn.parentId}
        return result.reversed()
    }
}
object ConversationCodec {
    private val gson=Gson()
    fun encode(c:ConversationSession):String{ConversationRules.validate(c);return gson.toJson(c).also{require(it.length<=1_000_000){"Conversation storage limit"}}}
    fun decode(text:String):ConversationSession {
        require(text.length<=1_000_000)
        // Strict JSON duplicate/depth checks; schema is closed before typed deserialization.
        val parsed=MathContract.strictJsonBounded(text,1_000_000)
        require(parsed.isJsonObject)
        val root=MathContract.obj(parsed,setOf("version","id","subject","submode","photos","original","model","turns")+if(parsed.asJsonObject.has("responseId"))setOf("responseId")else emptySet())
        MathContract.array(root["photos"],6).forEach{MathContract.obj(it,setOf("id","file","thumbnail","width","height","bytes"))}
        MathContract.array(root["turns"],ConversationRules.MAX_TURNS).forEach{item->
            require(item.isJsonObject);val o=item.asJsonObject
            val required=setOf("id","questionIndex","transcript","response","model","responseId")
            require(o.keySet().containsAll(required)&&o.keySet().all{it in required+setOf("parentId","transcriptionUsage","responseUsage")})
            o.get("responseUsage")?.takeUnless{it.isJsonNull}?.let{u->require(u.isJsonObject&&u.asJsonObject.keySet().all{it in setOf("input","output","total","cachedInput","model")})}
        }
        return try{gson.fromJson(root,ConversationSession::class.java).also(ConversationRules::validate)}catch(_:Exception){throw IllegalArgumentException("Invalid conversation")}
    }
}

object TranscriptRules {
    fun valid(text:String)=text.isNotBlank()&&text.length<=WaveFormat.MAX_TRANSCRIPT&&text.none{it.code<32&&it !in "\n\t"}
    fun clean(text:String):String=text.trim().also{require(valid(it)){"Empty or excessive transcript"}}
}
enum class VoiceStage { ANSWER_READY,TAP_TO_SPEAK,LISTENING,PROCESSING_AUDIO,TRANSCRIPT_READY,WAITING_FOR_CONFIRMATION,AI_THINKING,FOLLOW_UP_ANSWER,ERROR }
enum class VoiceRoute { PERMISSION_REQUIRED,ON_DEVICE,SYSTEM,OPENAI_WAV }
object VoicePolicy {
    fun route(permission:Boolean,onDevice:Boolean,system:Boolean,forceAudio:Boolean)=when{!permission->VoiceRoute.PERMISSION_REQUIRED;forceAudio->VoiceRoute.OPENAI_WAV;onDevice->VoiceRoute.ON_DEVICE;system->VoiceRoute.SYSTEM;else->VoiceRoute.OPENAI_WAV}
}
/** A recognized transcript is never permission to call the tutor. */
class TranscriptGate {
    var stage=VoiceStage.TAP_TO_SPEAK;private set
    var text="";private set
    fun listen(){require(stage in setOf(VoiceStage.TAP_TO_SPEAK,VoiceStage.ERROR,VoiceStage.WAITING_FOR_CONFIRMATION));text="";stage=VoiceStage.LISTENING}
    fun processing(){require(stage==VoiceStage.LISTENING);stage=VoiceStage.PROCESSING_AUDIO}
    fun transcript(value:String){require(stage in setOf(VoiceStage.LISTENING,VoiceStage.PROCESSING_AUDIO));text=TranscriptRules.clean(value);stage=VoiceStage.WAITING_FOR_CONFIRMATION}
    fun send():String{require(stage==VoiceStage.WAITING_FOR_CONFIRMATION);stage=VoiceStage.AI_THINKING;return text}
    fun error(){stage=VoiceStage.ERROR}
    fun cancel(){text="";stage=VoiceStage.TAP_TO_SPEAK}
}
