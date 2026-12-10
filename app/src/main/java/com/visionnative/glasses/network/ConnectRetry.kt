package com.visionnative.glasses.network

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import javax.net.ssl.SSLException

/** Connection-phase failures worth another attempt; the caller also requires that no request body was completed. */
object ConnectRetry {
    fun retryable(e: IOException) = e is InterruptedIOException || e is ConnectException || e is NoRouteToHostException ||
        e is SSLException || e is SocketException || e.message?.contains("unexpected end of stream", true) == true
}
