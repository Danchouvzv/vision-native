package com.visionnative.glasses.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import android.os.Bundle
import android.speech.*
import kotlinx.coroutines.*
import com.visionnative.glasses.util.Diagnostics

/** Owned by foreground Activity, never a service. All recognizer calls run on Main. */
class VoiceCapture(private val context:Context,private val scope:CoroutineScope) {
    private var recognizer:SpeechRecognizer?=null
    private var recorder:WaveRecorder?=null
    private var job:Job?=null
    private var deadline:Job?=null
    private var epoch=0
    val active:Boolean get()=job?.isActive==true||recognizer!=null
    fun cancel(){epoch++;deadline?.cancel();deadline=null;job?.cancel();job=null;recorder?.stop();recorder=null;recognizer?.let{runCatching{it.cancel()};runCatching{it.destroy()}};recognizer=null}
    fun stop(){recorder?.stop();runCatching{recognizer?.stopListening()}}
    fun start(language:String,forceAudio:Boolean,processing:()->Unit,transcript:(TranscriptionReply)->Unit,clip:suspend(RecordedClip)->Unit,error:(String)->Unit){
        cancel();val token=epoch
        val route=VoicePolicy.route(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED,onDevice(context),SpeechRecognizer.isRecognitionAvailable(context),forceAudio)
        Diagnostics.event("VOICE_ROUTE_SELECTED","route=$route")
        if(route==VoiceRoute.PERMISSION_REQUIRED){error("MICROPHONE PERMISSION REQUIRED");return}
        if(route==VoiceRoute.OPENAI_WAV){
            val active=WaveRecorder(context);recorder=active
            job=scope.launch{
                var recorded:RecordedClip?=null
                try{recorded=active.record();ensureActive();if(epoch==token){recorder=null;processing();clip(recorded)}}
                catch(e:CancellationException){throw e}
                catch(e:com.visionnative.glasses.network.ServiceFailure){if(epoch==token)error(e.message ?: "VOICE RECORDING FAILED")}
                catch(_:Exception){if(epoch==token)error("VOICE RECORDING FAILED — RETRY")}
                finally{recorded?.file?.delete();if(recorder===active)recorder=null}
            };return
        }
        try {
            val service=if(route==VoiceRoute.ON_DEVICE&&Build.VERSION.SDK_INT>=31)SpeechRecognizer.createOnDeviceSpeechRecognizer(context)else SpeechRecognizer.createSpeechRecognizer(context)
            recognizer=service
            var finished=false
            fun finish(){finished=true;deadline?.cancel();deadline=null;recognizer=null;runCatching{service.destroy()}}
            service.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(params:Bundle?)=Unit
                override fun onBeginningOfSpeech()=Unit
                override fun onRmsChanged(rmsdB:Float)=Unit
                override fun onBufferReceived(buffer:ByteArray?)=Unit
                override fun onEndOfSpeech(){if(epoch==token&&!finished)processing()}
                override fun onError(code:Int){if(epoch!=token||finished)return;finish();error(when(code){SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS->"MICROPHONE PERMISSION DENIED";SpeechRecognizer.ERROR_NO_MATCH,SpeechRecognizer.ERROR_SPEECH_TIMEOUT->"NO CLEAR SPEECH — RETRY OR USE OPENAI AUDIO";SpeechRecognizer.ERROR_RECOGNIZER_BUSY->"RECOGNIZER BUSY — RETRY";SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE->"VOICE LANGUAGE UNAVAILABLE — CHANGE LANGUAGE OR USE OPENAI AUDIO";else->"SYSTEM RECOGNITION FAILED (CODE $code) — USE OPENAI AUDIO"})}
                override fun onResults(results:Bundle?){if(epoch!=token||finished)return;finish();val text=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull();if(text!=null&&TranscriptRules.valid(text))transcript(TranscriptionReply(text.trim(),null))else error("EMPTY TRANSCRIPT — RETRY VOICE")}
                override fun onPartialResults(partialResults:Bundle?)=Unit
                override fun onEvent(eventType:Int,params:Bundle?)=Unit
            })
            val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
            if(language!="auto")intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,language)
            if(route==VoiceRoute.ON_DEVICE)intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
            service.startListening(intent)
            deadline=scope.launch{delay(30_000);if(epoch==token&&!finished){cancel();error("SPEECH RECOGNITION TIMEOUT — RETRY OR USE OPENAI AUDIO")}}
        }catch(_:Exception){cancel();error("SYSTEM RECOGNITION UNAVAILABLE — USE OPENAI AUDIO")}
    }
    fun testMicrophone(result:(String)->Unit){
        cancel();val token=epoch;val active=WaveRecorder(context);recorder=active
        job=scope.launch{var clip:RecordedClip?=null;try{clip=active.record(2);val deleted=clip.file.delete();if(epoch==token)result("AUDIORECORD CAPTURED — MICROPHONE WORKS\nPCM16 MONO / ${clip.sampleRate} Hz / source ${clip.source}\nPeak level: ${clip.peak}\n${clip.durationMs} ms / ${clip.bytes} bytes\nNonzero signal: ${clip.peak>0}\nTemporary recording deleted: $deleted\nThis is capture only, not speech recognition.")}catch(e:CancellationException){throw e}catch(e:com.visionnative.glasses.network.ServiceFailure){if(epoch==token)result("AUDIORECORD TEST FAILED\nCODE: ${e.code}\n${e.message}")}catch(e:Exception){Diagnostics.failure("MIC_TEST_FAILED","record",e);if(epoch==token)result("AUDIORECORD TEST FAILED\nCODE: ${e.javaClass.simpleName}")}finally{clip?.file?.delete();if(recorder===active)recorder=null}}
    }
    companion object {
        fun onDevice(context:Context)=Build.VERSION.SDK_INT>=31&&runCatching{SpeechRecognizer.isOnDeviceRecognitionAvailable(context)}.getOrDefault(false)
        fun report(context:Context):String=buildString{
            append("MICROPHONE DIAGNOSTICS\n${Build.MODEL} / API ${Build.VERSION.SDK_INT}\nRECORD_AUDIO: ${context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED}\nRecognition service: ${SpeechRecognizer.isRecognitionAvailable(context)}\nOn-device service: ${onDevice(context)}\n")
            WaveFormat.sampleRates.forEach{rate->val bytes=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);append("$rate Hz PCM16 mono buffer: ${if(bytes>0)bytes else "unsupported ($bytes)"}\n")}
            append("Buffer support is not proof of capture. Run the explicit 2-second test. No audio is uploaded by that test.")
        }
    }
}
