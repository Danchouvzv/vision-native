package com.visionnative.glasses.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Bitmap
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.LearningSubject
import com.visionnative.glasses.math.MathContract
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
        .writeTimeout(60, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    fun connected(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
    suspend fun analyze(photos: List<Photo>, store: PhotoStore, model: String, subject: LearningSubject = LearningSubject.GENERAL,phase:(AnalysisPhase)->Unit={}): AiReply = withContext(Dispatchers.IO) {
        require(photos.size in 1..6)
        phase(AnalysisPhase.VALIDATING_PHOTOS)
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
        phase(AnalysisPhase.PREPARING_REQUEST)
        // Validate schema/model before starting a request; JSON/image bytes are still streamed sequentially.
        require(ResponsesProtocol.validModel(model))
        if(subject.isMath)MathContract.schema() else if(subject==LearningSubject.COMPUTER_SCIENCE)CsContract.schema()
        phase(AnalysisPhase.SENDING_REQUEST)
        // Mathematics/geometry run high reasoning on a large structured schema; hard problems exceed 150 s.
        val reply = submit(body, photos.size, false, subject.structured,phase,if(subject.structured)MATH_WAIT_SECONDS else 150)
        if (subject == LearningSubject.ENGLISH_WRITING) reply.copy(answer = com.visionnative.glasses.ai.WritingKit.annotate(reply.answer)) else reply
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
        submit(body,if(attach)session.photos.size else 0,false,true,{},FOLLOW_UP_WAIT_SECONDS)
    }
    suspend fun transcribe(file:File,listening:Boolean=false):TranscriptionReply=withContext(Dispatchers.IO){
        if(!connected())throw ServiceFailure("NO_NETWORK","NO NETWORK — RETRY VOICE WHEN CONNECTED")
        require(file.isFile&&file.length() in 46..24_000_000)
        val secret=vault.read()
        val builder=MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("model",TranscriptionProtocol.MODEL)
            .addFormDataPart("file","question.wav",file.asRequestBody("audio/wav".toMediaType()))
        if(listening)builder.addFormDataPart("prompt","English listening practice. Transcribe only audible speech verbatim in its original language, without summaries or translation.")
        val body=builder.build()
        val request=Request.Builder().url(TranscriptionProtocol.ENDPOINT).header("Authorization","Bearer $secret").post(body).build()
        try{execute(request,140){r->TranscriptionProtocol.parse(readBounded(r,32768),r.code,listening).let{it.copy(text=it.text.replace(secret,"[credential redacted]"))}}}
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
    private suspend fun submit(body: RequestBody, count: Int, test: Boolean, structured: Boolean = false,phase:(AnalysisPhase)->Unit={},waitSeconds:Long=150): AiReply {
        if (!connected()) throw ServiceFailure("NO_NETWORK", "NO NETWORK — PHOTOS SAVED")
        val secret = vault.read()
        val request = Request.Builder().url(ENDPOINT).header("Authorization", "Bearer $secret").header("Accept", "application/json").post(body).build()
        Diagnostics.event("AI_REQUEST_STARTED", "imageCount=$count credentialTest=$test")
        // Measured on the user's school Wi-Fi: TCP/TLS to api.openai.com took 5-10 s or failed outright while other
        // hosts connected in 0.1 s. A failure before the request body is fully sent cannot have reached OpenAI
        // (no charge, no duplicate), so it is retried; once uploaded, never retried automatically.
        var attempt = 0
        while (true) {
            attempt++
            val uploaded = java.util.concurrent.atomic.AtomicBoolean(false)
            try {
                return execute(request, if (test) 35 else waitSeconds, uploaded = { uploaded.set(true); phase(AnalysisPhase.WAITING_FOR_AI); Diagnostics.event("AI_REQUEST_UPLOADED", "imageCount=$count attempt=$attempt") }) { response ->
                    phase(AnalysisPhase.READING_RESPONSE)
                    Diagnostics.event("AI_HTTP_RESULT","http=${response.code} imageCount=$count credentialTest=$test")
                    val text = readBounded(response, 524_288)
                    val reply = ResponsesProtocol.parse(text, response.code, if(structured)120000 else 60000)
                    Diagnostics.event("AI_RESPONSE_RECEIVED", "http=${response.code} imageCount=$count credentialTest=$test")
                    reply.copy(answer = reply.answer.replace(secret, "[credential redacted]"))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: ServiceFailure) { throw e }
            catch (e: IOException) {
                val retryable = !uploaded.get() && e !is UnknownHostException && ConnectRetry.retryable(e)
                Diagnostics.event("AI_CONNECT_FAILED", "attempt=$attempt uploaded=${uploaded.get()} type=${e.javaClass.simpleName} retry=${retryable && attempt < CONNECT_ATTEMPTS}")
                if (retryable && attempt < CONNECT_ATTEMPTS) { phase(AnalysisPhase.SENDING_REQUEST); kotlinx.coroutines.delay(1500L * attempt); continue }
                throw when {
                    e is UnknownHostException -> ServiceFailure("DNS", "DNS FAILURE — CHECK INTERNET CONNECTION")
                    !uploaded.get() -> ServiceFailure("OPENAI_UNREACHABLE", "CANNOT CONNECT TO OPENAI ($attempt TRIES)\nThis Wi-Fi is blocking or slowing OpenAI.\nUse iPhone hotspot — PHOTOS SAVED")
                    e is InterruptedIOException -> ServiceFailure("TIMEOUT", "AI DID NOT ANSWER IN TIME — RETRY / BACK\nPHOTOS SAVED")
                    e is SSLException -> ServiceFailure("TLS", "TLS FAILURE — CHECK NETWORK / DEVICE CLOCK")
                    else -> ServiceFailure("NETWORK_IO", "CONNECTION LOST WHILE AI WAS ANSWERING — PHOTOS SAVED")
                }
            }
        }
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
    private suspend fun <T> execute(request: Request, seconds: Long, uploaded: () -> Unit = {}, consume: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
        // With stream:false no byte arrives until the model finishes, so the read timeout must cover the whole wait.
        val client = http.newBuilder().connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS).readTimeout(maxOf(seconds, 150), TimeUnit.SECONDS).callTimeout(maxOf(seconds, 150), TimeUnit.SECONDS)
            .eventListener(object : EventListener() { override fun requestBodyEnd(call: Call, byteCount: Long) { uploaded() } }).build()
        val call = client.newCall(request)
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
        /** HTTP wait for a mathematics/geometry analysis; the ViewModel bound adds 30 s for upload and parsing. */
        const val MATH_WAIT_SECONDS = 420L
        const val FOLLOW_UP_WAIT_SECONDS = 300L
        const val CONNECT_SECONDS = 30L
        const val CONNECT_ATTEMPTS = 3
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
