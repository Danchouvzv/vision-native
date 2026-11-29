package com.visionnative.glasses.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.AtomicFile
import com.visionnative.glasses.model.OpenAiProbeReport
import com.visionnative.glasses.model.ProbeOutcome
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Isolated prerequisite test. No API key, image, response body or backend is used. */
class OpenAiConnectivityProbe(private val context: Context) {
    private class Trace { @Volatile var dns = false; @Volatile var tls = false }
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .build()

    suspend fun run(): OpenAiProbeReport = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        val transport = capabilities?.let { caps -> listOf(
            NetworkCapabilities.TRANSPORT_WIFI to "WIFI", NetworkCapabilities.TRANSPORT_BLUETOOTH to "BLUETOOTH",
            NetworkCapabilities.TRANSPORT_CELLULAR to "CELLULAR", NetworkCapabilities.TRANSPORT_ETHERNET to "ETHERNET",
            NetworkCapabilities.TRANSPORT_VPN to "VPN"
        ).filter { caps.hasTransport(it.first) }.joinToString("+") { it.second }.ifBlank { "OTHER" } } ?: "NONE"
        val internet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val trace = Trace()
        fun report(outcome: ProbeOutcome, status: Int? = null) = OpenAiProbeReport(outcome, transport, internet, validated,
            trace.dns, trace.tls, status, SystemClock.elapsedRealtime() - start)
        Diagnostics.event("OPENAI_PROBE_STARTED", "transport=$transport credentialsSent=false imageCount=0")
        val result = if (capabilities == null) report(ProbeOutcome.NO_NETWORK) else try {
            withTimeout(15_000) {
                val client = http.newBuilder().eventListener(object : EventListener() {
                    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) { if (domainName == "api.openai.com") trace.dns = inetAddressList.isNotEmpty() }
                    override fun secureConnectEnd(call: Call, handshake: Handshake?) { trace.tls = handshake != null }
                }).build()
                // Run a fresh connection so each report contains its own DNS/TLS evidence.
                client.connectionPool.evictAll()
                val request = Request.Builder().url(ENDPOINT).header("Accept", "application/json").get().build()
                val status = status(client.newCall(request))
                report(OpenAiProbeReport.httpOutcome(status), status)
            }
        } catch (_: TimeoutCancellationException) { report(ProbeOutcome.TIMEOUT) }
        catch (e: CancellationException) { throw e }
        catch (_: UnknownHostException) { report(ProbeOutcome.DNS_FAILURE) }
        catch (_: SSLException) { report(ProbeOutcome.TLS_FAILURE) }
        catch (_: SocketTimeoutException) { report(ProbeOutcome.TIMEOUT) }
        catch (_: InterruptedIOException) { report(ProbeOutcome.TIMEOUT) }
        catch (_: ConnectException) { report(ProbeOutcome.CONNECT_FAILURE) }
        catch (_: IOException) { report(ProbeOutcome.CONNECT_FAILURE) }
        catch (_: Exception) { report(ProbeOutcome.OTHER_FAILURE) }
        Diagnostics.event("OPENAI_PROBE_RESULT", "outcome=${result.outcome} dns=${result.dnsResolved} tls=${result.tlsEstablished} http=${result.httpStatus} durationMs=${result.durationMs} connectivityProven=${result.connectivityProven}")
        save(result)
        result
    }
    private suspend fun status(call: Call): Int = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (continuation.isActive) continuation.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                response.use { if (continuation.isActive) continuation.resume(it.code) }
            }
        })
    }
    private fun save(report: OpenAiProbeReport) {
        val json = JSONObject().put("endpoint", ENDPOINT).put("testedAtEpochMs", System.currentTimeMillis())
            .put("deviceModel", android.os.Build.MODEL).put("androidApi", android.os.Build.VERSION.SDK_INT)
            .put("transport", report.transport).put("internetCapability", report.internetCapability).put("validatedNetwork", report.validatedNetwork)
            .put("dnsResolved", report.dnsResolved).put("tlsEstablished", report.tlsEstablished)
            .put("httpStatus", report.httpStatus ?: JSONObject.NULL).put("outcome", report.outcome.name)
            .put("durationMs", report.durationMs).put("connectivityProven", report.connectivityProven)
            .put("credentialsSent", false).put("imageCount", 0)
        val atomic = AtomicFile(File(context.filesDir, "openai-connectivity-latest.json"))
        runCatching {
            val stream = atomic.startWrite()
            try { stream.write(json.toString(2).toByteArray()); atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
        }.onFailure { Diagnostics.event("OPENAI_PROBE_REPORT_SAVE_FAILED", it.javaClass.simpleName) }
    }
    companion object { const val ENDPOINT = "https://api.openai.com/v1/models" }
}
