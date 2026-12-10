package com.visionnative.glasses.ai

import com.google.gson.*
import com.visionnative.glasses.math.*

/** Actual already-redacted API response bound to the exact photo collection; never logged or backed up. */
data class MathReceipt(val photoIds:List<String>,val subject:LearningSubject,val model:String,val reply:AiReply){
    fun matches(ids:List<String>)=photoIds==ids
}
object MathReceiptCodec {
    fun encode(r:MathReceipt):String{
        require(r.subject.isMath&&r.photoIds.size in 1..6&&r.photoIds.distinct().size==r.photoIds.size&&r.photoIds.all{it.matches(Regex("[A-Za-z0-9_-]{1,80}"))})
        require(ResponsesProtocol.validModel(r.model)&&r.reply.answer.length in 1..120000&&r.reply.requestId.length in 1..128)
        return JsonObject().apply{
            addProperty("version",1);add("photoIds",JsonArray().apply{r.photoIds.forEach{add(it)}})
            addProperty("subject",r.subject.name);addProperty("model",r.model);addProperty("responseId",r.reply.requestId)
            addProperty("answer",r.reply.answer);addProperty("refused",r.reply.refused)
        }.toString().also{require(it.length<=750000)}
    }
    fun decode(text:String):MathReceipt{
        val o=MathContract.obj(MathContract.strictJsonBounded(text,750000),setOf("version","photoIds","subject","model","responseId","answer","refused"))
        require(MathContract.integer(o["version"])==1)
        val r=MathReceipt(MathContract.strings(o["photoIds"],6,80),LearningSubject.valueOf(MathContract.str(o["subject"],24)),MathContract.str(o["model"],40),
            AiReply(MathContract.str(o["responseId"],128),o["answer"].takeIf{it.isJsonPrimitive&&it.asJsonPrimitive.isString}?.asString ?: error("Receipt type"),MathContract.bool(o["refused"])))
        encode(r);return r
    }
}
