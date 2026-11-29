package com.visionnative.glasses.util

import android.os.SystemClock
import android.util.Log

object Diagnostics {
    private val recent = ArrayDeque<String>()
    @Synchronized fun event(name: String, metadata: String = "") {
        val line = "t=${SystemClock.elapsedRealtime()} $name $metadata"
        Log.i("VisionNative", line)
        recent.addLast(line)
        while (recent.size > 30) recent.removeFirst()
    }
    @Synchronized fun tail(): String = recent.takeLast(12).joinToString("\n")
}
