package com.visionnative.glasses

import android.graphics.Bitmap
import android.test.AndroidTestCase
import com.visionnative.glasses.listening.*
import com.visionnative.glasses.photos.PhotoStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Android storage/JPEG fixtures. No physical microphone, speech or live API assertions. */
@Suppress("DEPRECATION")
class ListeningStoreTest:AndroidTestCase(){
    private lateinit var directory:File
    override fun setUp(){super.setUp();directory=File(context.cacheDir,"listening-test-${UUID.randomUUID()}").apply{mkdirs()}}
    override fun tearDown(){directory.deleteRecursively();super.tearDown()}
    private fun jpeg():ByteArray {val image=Bitmap.createBitmap(64,48,Bitmap.Config.ARGB_8888);return try{ByteArrayOutputStream().use{check(image.compress(Bitmap.CompressFormat.JPEG,90,it));it.toByteArray()}}finally{image.recycle()}}
    private fun chunk(store:ListeningStore,s:ListeningSession,index:Int=0):AudioSegment{val writer=AudioBackup(store.audio(s.id),index,16000);writer.append(ByteArray(3200),3200);return writer.finish()!!}
    fun testQuestionPhotosPreserveTranscriptAcrossNewStore(){val store=ListeningStore(directory);var s=store.create();s=ListeningRules.commitTranscript(ListeningRules.append(s,chunk(store,s)),0,"A real local fixture transcript.");val photos=store.photos(s.id);photos.load();photos.save(jpeg(),null);val saved=photos.save(jpeg(),null);store.save(s.copy(photos=saved));val restored=ListeningStore(directory).load(s.id);assertEquals(2,restored.photos.size);assertEquals("A real local fixture transcript.",ListeningRules.transcript(restored));assertTrue(File(store.audio(s.id),s.segments[0].file).exists())}
    fun testOrphanFinalizedChunkRecoveredAfterIndexInterruption(){val store=ListeningStore(directory);val s=store.create();chunk(store,s);val recovered=ListeningStore(directory).load(s.id);assertEquals(1,recovered.segments.size);assertEquals("PENDING",recovered.segments[0].status);assertTrue(recovered.interrupted)}
    fun testPartialAudioSealedAfterRestart(){val store=ListeningStore(directory);val s=store.create();val writer=AudioBackup(store.audio(s.id),0,16000);writer.append(ByteArray(3200),3200);writer.close();val recovered=ListeningStore(directory).load(s.id);assertEquals(1,recovered.segments.size);assertTrue(File(store.audio(s.id),"chunk-000000.wav").exists());assertFalse(File(store.audio(s.id),"chunk-000000.part").exists())}
    fun testCompletedTranscriptNotRequeuedOnLoad(){val store=ListeningStore(directory);var s=store.create();s=ListeningRules.commitTranscript(ListeningRules.append(s,chunk(store,s)),0,"The train leaves at six.");store.save(s);val restored=ListeningStore(directory).load(s.id);assertEquals("DONE",restored.segments.single().status);assertNull(ListeningRules.next(restored,Long.MAX_VALUE))}
    fun testDeleteListeningSessionKeepsOrdinaryPhotos(){val primary=PhotoStore(File(directory,"ordinary"));primary.load();val original=primary.save(jpeg(),null).single();val store=ListeningStore(directory);val s=store.create();store.delete(s.id);assertTrue(primary.file(original).exists());assertEquals(1,PhotoStore(File(directory,"ordinary")).load().first.size)}
    fun testInvalidSessionPathRejected(){val store=ListeningStore(directory);assertTrue(runCatching{store.folder("../ordinary")}.isFailure)}
}
