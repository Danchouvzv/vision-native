package com.visionnative.glasses.util

import android.content.Context
import java.io.File

/**
 * Last uncaught crash, kept so it can be read on the glasses without adb (Settings shows it).
 * Only the exception class names and app stack frames are written: never messages, answers, photos or keys.
 */
object CrashRecord {
    private const val NAME = "last-crash.txt"
    private fun file(context: Context) = File(context.noBackupFilesDir, NAME)

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    fun summary(error: Throwable): String = buildString {
        var e: Throwable? = error; var depth = 0
        while (e != null && depth < 4) {
            append(if (depth == 0) "CRASH: " else "CAUSE: ").append(e.javaClass.name.substringAfterLast('.').take(80)).append('\n')
            val trace = e.stackTrace
            val frames = trace.filter { it.className.startsWith("com.visionnative.glasses.") }.take(6)
            (frames.ifEmpty { trace.take(3) }).forEach {
                append("  at ").append(it.className.substringAfterLast('.')).append('.').append(it.methodName).append(':').append(it.lineNumber).append('\n')
            }
            e = e.cause?.takeIf { it !== e }; depth++
        }
    }.take(1500)

    fun read(context: Context): String? = runCatching { file(context).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()
    fun clear(context: Context) { runCatching { file(context).delete() } }

    private class Handler(private val context: Context, private val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            runCatching { file(context).writeText("thread=${thread.name.take(40)}\n" + summary(error)) }
            previous?.uncaughtException(thread, error)
        }
    }
}
