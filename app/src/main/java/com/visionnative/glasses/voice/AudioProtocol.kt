package com.visionnative.glasses.voice

import com.google.gson.JsonObject
import com.visionnative.glasses.math.MathContract
import com.visionnative.glasses.ai.ResponsesProtocol
import com.visionnative.glasses.network.ServiceFailure
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WaveFormat {
    /** Voice questions up to 4 minutes; at 48 kHz PCM16 that is 23 MB, inside the 25 MB transcription upload limit. */
    const val MAX_SECONDS=240
    const val MAX_TRANSCRIPT=6000
    val sampleRates=listOf(16000,48000,44100)
    fun header(sampleRate:Int,pcmBytes:Int):ByteArray {
        require(sampleRate in sampleRates&&pcmBytes in 2..sampleRate*2*MAX_SECONDS&&pcmBytes%2==0)
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply{
            put("RIFF".toByteArray());putInt(36+pcmBytes);put("WAVEfmt ".toByteArray());putInt(16);putShort(1);putShort(1);putInt(sampleRate);putInt(sampleRate*2);putShort(2);putShort(16);put("data".toByteArray());putInt(pcmBytes)
        }.array()
    }
}
data class TranscriptionReply(val text:String,val usage:String?)
object TranscriptionProtocol {
    const val MODEL="gpt-transcribe"
    const val ENDPOINT="https://api.openai.com/v1/audio/transcriptions"
    fun parse(body:String,http:Int,allowEmpty:Boolean=false):TranscriptionReply {
        if(http==404)throw ServiceFailure("TRANSCRIBE_MODEL","TRANSCRIPTION MODEL UNAVAILABLE — USE SYSTEM RECOGNITION")
        if(http==413)throw ServiceFailure("AUDIO_TOO_LARGE","AUDIO TOO LARGE — RECORD A SHORTER QUESTION")
        if(http !in 200..299){val error=runCatching{MathContract.strictJson(body).asJsonObject.getAsJsonObject("error")}.getOrNull();throw ResponsesProtocol.httpFailure(http,error?.get("code")?.takeIf{it.isJsonPrimitive}?.asString,error?.get("type")?.takeIf{it.isJsonPrimitive}?.asString)}
        val root=try{MathContract.strictJson(body).asJsonObject}catch(_:Exception){throw ServiceFailure("TRANSCRIPTION_FORMAT","INVALID TRANSCRIPTION RESPONSE — RETRY VOICE")}
        val text=try{val value=MathContract.str(root["text"],if(allowEmpty)8000 else WaveFormat.MAX_TRANSCRIPT);if(allowEmpty)value else TranscriptRules.clean(value)}catch(_:Exception){throw ServiceFailure("EMPTY_TRANSCRIPT","NO CLEAR SPEECH RECOGNIZED — RETRY VOICE")}
        val usage=runCatching{
            val u=root.getAsJsonObject("usage") ?: return@runCatching null
            fun integer(name:String):Int?=u.get(name)?.takeIf{it.isJsonPrimitive&&it.asJsonPrimitive.isNumber}?.asDouble?.takeIf{it.isFinite()&&it in 0.0..1e8&&it==it.toInt().toDouble()}?.toInt()
            if(u.get("type")?.asString=="duration")integer("seconds")?.let{"Transcription API audio seconds: $it"}
            else {val input=integer("input_tokens");val output=integer("output_tokens");val total=integer("total_tokens");if(input!=null&&output!=null&&total==input+output)"Transcription API tokens: input $input, output $output, total $total" else null}
        }.getOrNull()
        return TranscriptionReply(text,usage)
    }
}
