package com.visionnative.glasses.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import android.os.SystemClock
import com.visionnative.glasses.network.ServiceFailure
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class RecordedClip(val file:File,val sampleRate:Int,val durationMs:Long,val peak:Int,val bytes:Int)
class WaveRecorder(private val context:Context) {
    private val stop=AtomicBoolean(false)
    fun stop(){stop.set(true)}
    suspend fun record(seconds:Int=WaveFormat.MAX_SECONDS):RecordedClip=withContext(Dispatchers.IO){
        require(seconds in 1..WaveFormat.MAX_SECONDS)
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)throw ServiceFailure("MIC_PERMISSION","MICROPHONE PERMISSION REQUIRED")
        val file=File(directory(context),UUID.randomUUID().toString()+".wav");var success=false
        currentCoroutineContext().job.invokeOnCompletion{cause->if(cause!=null)file.delete()}
        var recorder:AudioRecord?=null;var sampleRate=0
        rates@ for(rate in WaveFormat.sampleRates){
            currentCoroutineContext().ensureActive()
            if(stop.get())throw ServiceFailure("NO_AUDIO","RECORDING STOPPED BEFORE AUDIO WAS CAPTURED — RETRY")
            if(recorder!=null)break
            val min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
            if(min<=0)continue
            for(source in listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION,MediaRecorder.AudioSource.MIC)){
                val candidate=runCatching{AudioRecord(source,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(min*2,4096))}.getOrNull() ?: continue
                val started=candidate.state==AudioRecord.STATE_INITIALIZED&&runCatching{candidate.startRecording();candidate.recordingState==AudioRecord.RECORDSTATE_RECORDING}.getOrDefault(false)
                if(started){recorder=candidate;sampleRate=rate;Diagnostics.event("VOICE_RECORD_START","sampleRate=$rate format=PCM16 channels=1 source=$source");break@rates}else{runCatching{candidate.stop()};candidate.release()}
            }
        }
        val audio=recorder ?: throw ServiceFailure("MIC_UNAVAILABLE","MICROPHONE UNAVAILABLE — CHECK DEVICE PERMISSIONS / PRIVACY")
        try {
            if(audio.recordingState!=AudioRecord.RECORDSTATE_RECORDING)throw ServiceFailure("MIC_START","MICROPHONE DID NOT START")
            val buffer=ShortArray(1024);val pcm=ByteArrayOutputStream();var peak=0;val start=SystemClock.elapsedRealtime();val limit=sampleRate*2*seconds
            while(!stop.get()&&SystemClock.elapsedRealtime()-start<seconds*1000L&&pcm.size()<limit){
                currentCoroutineContext().ensureActive()
                val n=audio.read(buffer,0,minOf(buffer.size,(limit-pcm.size())/2),AudioRecord.READ_NON_BLOCKING)
                if(n<0)throw ServiceFailure("MIC_READ","MICROPHONE INTERRUPTED — RETRY VOICE")
                for(i in 0 until n){val value=buffer[i].toInt();peak=maxOf(peak,abs(value));pcm.write(value and 255);pcm.write(value shr 8 and 255)}
                if(n==0)delay(8)
            }
            currentCoroutineContext().ensureActive()
            if(pcm.size()<sampleRate/2||peak==0)throw ServiceFailure("NO_AUDIO","NO MICROPHONE SIGNAL — RETRY VOICE")
            val bytes=pcm.toByteArray()
            file.outputStream().use{it.write(WaveFormat.header(sampleRate,bytes.size));it.write(bytes)};bytes.fill(0)
            currentCoroutineContext().ensureActive();success=true
            Diagnostics.event("VOICE_RECORD_STOP","sampleRate=$sampleRate bytes=${pcm.size()} durationMs=${pcm.size()*1000L/(sampleRate*2)}")
            RecordedClip(file,sampleRate,pcm.size()*1000L/(sampleRate*2),peak,pcm.size())
        } catch(e:CancellationException){throw e}
        catch(e:ServiceFailure){throw e}
        catch(_:SecurityException){throw ServiceFailure("MIC_PERMISSION","MICROPHONE ACCESS DENIED")}
        catch(_:Exception){throw ServiceFailure("MIC_RECORDING","MICROPHONE RECORDING FAILED — RETRY")}
        finally{runCatching{audio.stop()};audio.release();if(!success)file.delete()}
    }
    companion object {
        fun directory(context:Context)=File(context.cacheDir,"voice-tmp").apply{check(isDirectory||mkdirs())}
        fun cleanup(context:Context){AudioFiles.cleanup(directory(context))}
    }
}
