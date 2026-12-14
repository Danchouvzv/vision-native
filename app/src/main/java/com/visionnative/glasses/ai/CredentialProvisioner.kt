package com.visionnative.glasses.ai

import android.net.LocalServerSocket
import android.net.LocalSocket
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.DataInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import com.visionnative.glasses.network.ServiceFailure
import com.visionnative.glasses.util.Diagnostics

/** One explicit USB window; adbd peers only, on-screen PIN, bounded framing, no key in argv/files. */
class CredentialProvisioner(private val vault: CredentialVault) {
    @Volatile private var server: LocalServerSocket? = null
    @Volatile private var accepted: LocalSocket? = null
    private var worker: Job? = null
    private var expiry: Job? = null
    private var generation = 0
    fun start(scope: CoroutineScope, completed: (String) -> Unit): String {
        close()
        val pin = SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        val opened = LocalServerSocket(SOCKET_NAME)
        server = opened
        Diagnostics.event("KEY_PROVISION_STARTED", "windowSeconds=120")
        val current = generation
        worker = scope.launch(Dispatchers.IO) {
            try {
                repeat(3) {
                    val socket = opened.accept()
                    accepted = socket
                    var saved = false
                    socket.use {
                        socket.soTimeout = 5000
                        val uid = socket.peerCredentials.uid
                        Diagnostics.event("KEY_PROVISION_PEER", "uid=$uid allowed=${CredentialRules.permittedPeer(uid)}")
                        if (!CredentialRules.permittedPeer(uid)) return@use
                        val input = DataInputStream(socket.inputStream)
                        val helloSize = input.readInt()
                        if (helloSize !in 1..256) return@use
                        val helloBytes = ByteArray(helloSize)
                        val nonce = try { input.readFully(helloBytes); JSONObject(helloBytes.toString(Charsets.UTF_8)).getString("nonce") } finally { helloBytes.fill(0) }
                        if (!nonce.matches(Regex("[a-f0-9]{64}"))) return@use
                        // Prove the app knows the displayed PIN before the Mac sends any API key.
                        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(pin.toByteArray(), "HmacSHA256")) }
                        val proof = mac.doFinal(nonce.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
                        socket.outputStream.write(JSONObject().put("proof", proof).toString().plus("\n").toByteArray())
                        socket.outputStream.flush()
                        val length = input.readInt()
                        if (!CredentialRules.validFrameSize(length)) return@use
                        val bytes = ByteArray(length)
                        try {
                            input.readFully(bytes)
                            val json = JSONObject(bytes.toString(Charsets.UTF_8))
                            val suppliedPin = json.optString("pin", "")
                            if (!CredentialRules.validPin(suppliedPin) || !MessageDigest.isEqual(suppliedPin.toByteArray(), pin.toByteArray())) {
                                socket.outputStream.write("{\"saved\":false,\"code\":\"INVALID_PIN\"}\n".toByteArray())
                            } else {
                                try { vault.store(json.getString("apiKey")) }
                                catch (e: ServiceFailure) {
                                    socket.outputStream.write(JSONObject().put("saved", false).put("code", e.code).toString().plus("\n").toByteArray())
                                    socket.outputStream.flush()
                                    throw e
                                }
                                socket.outputStream.write("{\"saved\":true}\n".toByteArray())
                                socket.outputStream.flush()
                                saved = true
                            }
                        } finally { bytes.fill(0) }
                    }
                    accepted = null
                    if (saved) {
                        Diagnostics.event("KEY_PROVISION_RESULT", "saved=true")
                        withContext(Dispatchers.Main) { if (current == generation) { close(); completed("KEY SAVED — ENCRYPTED ON THIS DEVICE") } }
                        return@launch
                    }
                }
                withContext(Dispatchers.Main) { if (current == generation) { close(); completed("USB SETUP STOPPED — RETRY") } }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                Diagnostics.event("KEY_PROVISION_RESULT", "saved=false errorClass=${e.javaClass.simpleName}")
                val message = if (e is ServiceFailure) e.message ?: "KEY STORAGE FAILED — RETRY" else "USB SETUP FAILED — RETRY WITH A NEW KEY"
                withContext(Dispatchers.Main) { if (current == generation) { close(); completed(message) } }
            }
        }
        expiry = scope.launch { delay(120_000); if (current == generation) { close(); completed("USB SETUP EXPIRED — OPEN A NEW WINDOW") } }
        return pin
    }
    fun close() {
        generation++
        expiry?.cancel(); expiry = null
        runCatching { accepted?.close() }; accepted = null
        // Android does not wake a thread blocked in accept() on close(), which kept the
        // abstract name bound after an expired window and made every retry fail.
        server?.let { s -> runCatching { android.system.Os.shutdown(s.fileDescriptor, android.system.OsConstants.SHUT_RDWR) }; runCatching { s.close() } }
        server = null
        worker?.cancel(); worker = null
    }
    companion object { const val SOCKET_NAME = "com.visionnative.glasses.keyimport" }
}
