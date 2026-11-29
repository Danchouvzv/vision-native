package com.visionnative.glasses.model

enum class ProbeOutcome { HTTP_RESPONSE, ACCESS_DENIED, RATE_LIMITED, REDIRECT, NO_NETWORK, DNS_FAILURE, TLS_FAILURE, TIMEOUT, CONNECT_FAILURE, OTHER_FAILURE }

data class OpenAiProbeReport(
    val outcome: ProbeOutcome,
    val transport: String,
    val internetCapability: Boolean,
    val validatedNetwork: Boolean,
    val dnsResolved: Boolean,
    val tlsEstablished: Boolean,
    val httpStatus: Int? = null,
    val durationMs: Long = 0
) {
    /** An unauthenticated 401 is transport evidence, never an AI/authentication success. */
    val connectivityProven: Boolean get() = dnsResolved && tlsEstablished && httpStatus in setOf(200, 401)
    fun display(): String = buildString {
        append(if (connectivityProven) "OPENAI HTTPS REACHED" else "OPENAI CHECK: ${outcome.name}")
        append("\nNETWORK: $transport")
        append("\nINTERNET: $internetCapability | VALIDATED: $validatedNetwork")
        append("\nDNS: ${if (dnsResolved) "OK" else "NOT CONFIRMED"}")
        append("\nTLS: ${if (tlsEstablished) "OK" else "NOT CONFIRMED"}")
        append("\nHTTP: ${httpStatus ?: "—"} | ${durationMs}ms")
        if (httpStatus == 401) append("\n401 EXPECTED: NO KEY SENT")
        append("\nNO PHOTOS OR CREDENTIALS SENT\nThis is a connection test, not AI analysis.")
    }
    companion object {
        fun httpOutcome(status: Int): ProbeOutcome = when (status) {
            403 -> ProbeOutcome.ACCESS_DENIED
            429 -> ProbeOutcome.RATE_LIMITED
            in 300..399 -> ProbeOutcome.REDIRECT
            else -> ProbeOutcome.HTTP_RESPONSE
        }
    }
}
