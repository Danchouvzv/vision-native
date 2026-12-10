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
    fun failure(name:String,phase:String,error:Throwable){
        val type=error.javaClass.simpleName.replace(Regex("[^A-Za-z0-9_$]"),"").take(80)
        val frame=error.stackTrace.firstOrNull{it.className.startsWith("com.visionnative.glasses.")}
        val location=frame?.let{"${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"}.orEmpty()
        event(name,"phase=$phase type=$type location=$location")
    }
    @Synchronized fun tail(): String = recent.takeLast(12).joinToString("\n")
}
