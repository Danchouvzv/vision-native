package com.visionnative.glasses.listening

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import android.os.SystemClock
import com.visionnative.glasses.network.ServiceFailure
import com.visionnative.glasses.voice.WaveFormat
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/** One foreground AudioRecord for the entire session; file rollover never closes the microphone. */
class ContinuousRecorder(private val context:Context) {
    private val stopping=AtomicBoolean(false)
    fun stop(){stopping.set(true)}
    suspend fun record(directory:File,startIndex:Int,previousMs:Long,onChunk:suspend(AudioSegment)->Unit,onMeter:suspend(Long,Int)->Unit)=withContext(Dispatchers.IO){
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)throw ServiceFailure("MIC_PERMISSION","MICROPHONE PERMISSION REQUIRED")
        require(previousMs<ListeningRules.MAX_SECONDS*1000L&&startIndex<ListeningRules.MAX_SEGMENTS)
        var device:AudioRecord?=null;var rate=0;var backup:AudioBackup?=null
        try{
            rates@ for(candidateRate in WaveFormat.sampleRates){
                currentCoroutineContext().ensureActive();if(stopping.get())return@withContext
                val min=AudioRecord.getMinBufferSize(candidateRate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);if(min<=0)continue
                for(source in listOf(MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.VOICE_RECOGNITION)){
                    val candidate=runCatching{AudioRecord(source,candidateRate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(candidateRate*4,min*4))}.getOrNull() ?: continue
                    if(candidate.state==AudioRecord.STATE_INITIALIZED&&runCatching{candidate.startRecording();candidate.recordingState==AudioRecord.RECORDSTATE_RECORDING}.getOrDefault(false)){device=candidate;rate=candidateRate;Diagnostics.event("LISTENING_RECORD_START","sampleRate=$rate source=$source channels=1 encoding=PCM16");break@rates}
                    runCatching{candidate.stop()};candidate.release()
                }
            }
            val input=device ?: throw ServiceFailure("MIC_UNAVAILABLE","LISTENING MICROPHONE UNAVAILABLE")
            var index=startIndex;var total=0L;var lastMeter=0L;var lastSync=0L;var emptySince=SystemClock.elapsedRealtime()
            val samples=ShortArray(1024);val encoded=ByteArray(2048)
            while(!stopping.get()&&previousMs+total*1000/(rate*2)<ListeningRules.MAX_SECONDS*1000L&&index<ListeningRules.MAX_SEGMENTS){
                currentCoroutineContext().ensureActive()
                if(directory.usableSpace<25_000_000)throw ServiceFailure("STORAGE_FULL","LOW STORAGE — RECORDING SAVED AND STOPPED")
                if(backup==null)backup=AudioBackup(directory,index,rate)
                val remaining=rate*2*ListeningRules.CHUNK_SECONDS-backup.bytes
                val n=input.read(samples,0,minOf(samples.size,remaining/2),AudioRecord.READ_NON_BLOCKING)
                if(n<0)throw ServiceFailure("MIC_READ","MICROPHONE INTERRUPTED — SAVED AUDIO RETAINED")
                var peak=0
                for(i in 0 until n){val v=samples[i].toInt();encoded[2*i]=v.toByte();encoded[2*i+1]=(v shr 8).toByte();peak=maxOf(peak,abs(v))}
                val now=SystemClock.elapsedRealtime()
                if(n>0){backup.append(encoded,n*2);total+=n*2;emptySince=now}else{if(now-emptySince>5000)throw ServiceFailure("MIC_STALLED","MICROPHONE DELIVERED NO AUDIO — RECORDING STOPPED");delay(8)}
                if(now-lastSync>=1000){backup.checkpoint();lastSync=now}
                if(now-lastMeter>=1000){onMeter(previousMs+total*1000/(rate*2),peak);lastMeter=now}
                if(backup.bytes==rate*2*ListeningRules.CHUNK_SECONDS){val finished=backup.finish();backup=null;index++;if(finished!=null){onChunk(finished);Diagnostics.event("LISTENING_AUDIO_SAVED","index=${finished.index} bytes=${finished.pcmBytes}")}}
            }
        }finally{
            runCatching{device?.stop()};device?.release()
            // A cancellation/pause still seals the tail before returning; crash recovery also scans .part.
            withContext(NonCancellable){val tail=backup?.finish();if(tail!=null){onChunk(tail);Diagnostics.event("LISTENING_AUDIO_SAVED","index=${tail.index} bytes=${tail.pcmBytes}")};Diagnostics.event("LISTENING_RECORD_STOP")}
        }
    }
}
