package com.visionnative.glasses.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Bitmap
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.LearningSubject
import com.visionnative.glasses.voice.*
import com.visionnative.glasses.listening.*
import java.io.File
import okhttp3.RequestBody.Companion.asRequestBody
import com.visionnative.glasses.model.Photo
import com.visionnative.glasses.photos.PhotoStore
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalCoroutinesApi::class)
class OpenAiClient(private val context: Context, private val vault: CredentialVault) {
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(150, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    fun connected(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
    suspend fun analyze(photos: List<Photo>, store: PhotoStore, model: String, subject: LearningSubject = LearningSubject.GENERAL): AiReply = withContext(Dispatchers.IO) {
        require(photos.size in 1..6)
        // A disk validation failure occurs before a paid request is opened.
        photos.forEach { PhotoStore.validate(store.file(it).readBytes()) }
        val body = object : RequestBody() {
            override fun contentType() = JSON
            override fun writeTo(sink: BufferedSink) {
                ResponsesProtocol.writeImages(model, photos.size, { index ->
                    val bitmap = PhotoStore.decodeSampled(store.file(photos[index]), 2048)
                    try { ByteArrayOutputStream().use { output -> check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)); output.toByteArray() } }
                    finally { bitmap.recycle() }
                }, subject, { sink.writeUtf8(it) })
            }
        }
        submit(body, photos.size, false, subject.isMath)
    }
    suspend fun followUp(session:ConversationSession,index:Int,parent:String?,text:String,model:String,store:PhotoStore,attach:Boolean):AiReply=withContext(Dispatchers.IO){
        if(attach)session.photos.forEach{PhotoStore.validate(store.file(it).readBytes())}
        val body=object:RequestBody(){
            override fun contentType()=JSON
            override fun writeTo(sink:BufferedSink){FollowUpProtocol.write(session,index,parent,text,model,if(attach)session.photos.size else 0,{i->
                val bitmap=PhotoStore.decodeSampled(store.file(session.photos[i]),2048)
                try{ByteArrayOutputStream().use{out->check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}}finally{bitmap.recycle()}
            }){sink.writeUtf8(it)}}
        }
        submit(body,if(attach)session.photos.size else 0,false,true)
    }
    suspend fun transcribe(file:File,listening:Boolean=false):TranscriptionReply=withContext(Dispatchers.IO){
        if(!connected())throw ServiceFailure("NO_NETWORK","NO NETWORK — RETRY VOICE WHEN CONNECTED")
        require(file.isFile&&file.length() in 46..2_500_000)
        val secret=vault.read()
        val builder=MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("model",TranscriptionProtocol.MODEL)
            .addFormDataPart("file","question.wav",file.asRequestBody("audio/wav".toMediaType()))
        if(listening)builder.addFormDataPart("prompt","English listening practice. Transcribe only audible speech verbatim in its original language, without summaries or translation.")
        val body=builder.build()
        val request=Request.Builder().url(TranscriptionProtocol.ENDPOINT).header("Authorization","Bearer $secret").post(body).build()
        try{execute(request,45){r->TranscriptionProtocol.parse(readBounded(r,32768),r.code,listening).let{it.copy(text=it.text.replace(secret,"[credential redacted]"))}}}
        catch(e:CancellationException){throw e}
        catch(e:ServiceFailure){throw e}
        catch(_:UnknownHostException){throw ServiceFailure("DNS","TRANSCRIPTION DNS FAILURE — RETRY")}
        catch(_:SSLException){throw ServiceFailure("TLS","TRANSCRIPTION TLS FAILURE — CHECK CLOCK / NETWORK")}
        catch(_:InterruptedIOException){throw ServiceFailure("TIMEOUT","TRANSCRIPTION TIMEOUT — RETRY VOICE")}
        catch(_:IOException){throw ServiceFailure("NETWORK_IO","TRANSCRIPTION NETWORK ERROR — RETRY VOICE")}
    }
    suspend fun listeningFeedback(session:ListeningSession,prompt:String,model:String,photos:PhotoStore,viewedFeedback:Int=session.history.lastIndex):AiReply=withContext(Dispatchers.IO){
        ListeningFeedback.validateRequest(session,prompt,model,viewedFeedback)
        session.photos.forEach{PhotoStore.validate(photos.file(it).readBytes())}
        val body=object:RequestBody(){
            override fun contentType()=JSON
            override fun writeTo(sink:BufferedSink){ListeningFeedback.request(session,prompt,model,{i->
                val image=PhotoStore.decodeSampled(photos.file(session.photos[i]),2048)
                try{ByteArrayOutputStream().use{out->check(image.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}}finally{image.recycle()}
            },viewedFeedback){sink.writeUtf8(it)}}
        }
        submit(body,session.photos.size,false,true).also{reply->
            if(reply.refused)throw ServiceFailure("LISTENING_DECLINED","OPENAI DID NOT RETURN PRACTICE FEEDBACK — SESSION KEPT")
            try{ListeningFeedback.parse(reply.answer,session.id,session.segments)}catch(_:Exception){throw ServiceFailure("LISTENING_FORMAT","LISTENING FEEDBACK INVALID — SESSION KEPT")}
        }
    }
    suspend fun test(model: String): AiReply = withContext(Dispatchers.IO) {
        submit(ResponsesProtocol.testRequest(model).toRequestBody(JSON), 0, true)
    }
    private suspend fun submit(body: RequestBody, count: Int, test: Boolean, structured: Boolean = false): AiReply {
        if (!connected()) throw ServiceFailure("NO_NETWORK", "NO NETWORK — PHOTOS SAVED")
        val secret = vault.read()
        val request = Request.Builder().url(ENDPOINT).header("Authorization", "Bearer $secret").header("Accept", "application/json").post(body).build()
        Diagnostics.event("AI_REQUEST_STARTED", "imageCount=$count credentialTest=$test")
        try {
            return execute(request, if (test) 35 else 150) { response ->
                val text = readBounded(response, 524_288)
                val reply = ResponsesProtocol.parse(text, response.code, if(structured)120000 else 60000)
                Diagnostics.event("AI_RESPONSE_RECEIVED", "http=${response.code} imageCount=$count credentialTest=$test")
                reply.copy(answer = reply.answer.replace(secret, "[credential redacted]"))
            }
        } catch (e: CancellationException) { throw e }
        catch (e: ServiceFailure) { throw e }
        catch (_: UnknownHostException) { throw ServiceFailure("DNS", "DNS FAILURE — CHECK INTERNET CONNECTION") }
        catch (_: SSLException) { throw ServiceFailure("TLS", "TLS FAILURE — CHECK NETWORK / DEVICE CLOCK") }
        catch (_: InterruptedIOException) { throw ServiceFailure("TIMEOUT", "ANALYSIS TIMEOUT — RETRY / BACK") }
        catch (_: ConnectException) { throw ServiceFailure("CONNECT", "OPENAI CONNECTION FAILED — PHOTOS SAVED") }
        catch (_: IOException) { throw ServiceFailure("NETWORK_IO", "NETWORK ERROR — PHOTOS SAVED") }
    }
    private fun readBounded(response: Response, limit: Int): String {
        val body = response.body ?: throw ServiceFailure("EMPTY_RESPONSE", "OPENAI RETURNED NO RESPONSE — RETRY")
        return body.byteStream().use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer); if (n < 0) break
                if (output.size() + n > limit) throw ServiceFailure("RESPONSE_TOO_LARGE", "OPENAI RESPONSE TOO LARGE — RETRY")
                output.write(buffer, 0, n)
            }
            output.toByteArray().toString(Charsets.UTF_8)
        }
    }
    private suspend fun <T> execute(request: Request, seconds: Long, consume: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
        val call = http.newCall(request)
        call.timeout().timeout(seconds, TimeUnit.SECONDS)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (continuation.isActive) continuation.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try { if (continuation.isActive) { val reply = consume(it); if (continuation.isActive) continuation.resume(reply) } }
                    catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
                }
            }
        })
    }
    companion object {
        const val ENDPOINT = "https://api.openai.com/v1/responses"
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
