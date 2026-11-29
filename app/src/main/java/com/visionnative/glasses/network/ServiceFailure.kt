package com.visionnative.glasses.network

import java.io.IOException

/** Only app-owned, non-sensitive messages may be supplied here. Never pass an upstream body. */
class ServiceFailure(val code: String, message: String) : IOException(message)
