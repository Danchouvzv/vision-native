package com.visionnative.glasses.voice

import java.io.File
/** Deletes only app-owned short recording files, never photographs or other cache content. */
object AudioFiles {
    fun cleanup(directory:File):Int {
        var count=0
        directory.listFiles()?.filter{it.isFile&&it.name.endsWith(".wav")}?.forEach{check(it.delete()||!it.exists()){ "Temporary audio cleanup failed" };count++}
        return count
    }
}
