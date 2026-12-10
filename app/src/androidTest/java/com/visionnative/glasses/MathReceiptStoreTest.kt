package com.visionnative.glasses

import android.test.AndroidTestCase
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.LearningSubject
import com.visionnative.glasses.session.MathReceiptStore
import java.io.File

/** Compile here; requires connected instrumentation to claim real app-private file validation. */
@Suppress("DEPRECATION")
class MathReceiptStoreTest:AndroidTestCase(){
    private fun sample()=MathReceipt(listOf("photo_test"),LearningSubject.GEOMETRY,"gpt-6.2-sol",AiReply("resp_test","{broken real-format fixture"))
    private fun withStore(body:(MathReceiptStore)->Unit){
        val dir=File(context.noBackupFilesDir,"receipt-instrumentation-${java.util.UUID.randomUUID()}")
        dir.mkdirs();try{body(MathReceiptStore(dir))}finally{dir.deleteRecursively()}
    }
    fun testFileRetainsOriginalResponse(){withStore{store->store.save(sample());assertEquals(sample(),store.load(listOf("photo_test")))}}
    fun testAnotherPhotoSessionCannotReplayResponse(){withStore{store->store.save(sample());assertNull(store.load(listOf("different_photo")))}}
    fun testDeleteRemovesResponse(){withStore{store->store.save(sample());store.clear();assertNull(store.load(listOf("photo_test")))}}
}
