package com.visionnative.glasses

import android.graphics.Bitmap
import android.test.AndroidTestCase
import com.visionnative.glasses.photos.PhotoStore
import java.io.ByteArrayOutputStream
import java.io.File

@Suppress("DEPRECATION")
class PhotoStoreTest : AndroidTestCase() {
    private lateinit var directory: File
    override fun setUp() { super.setUp(); directory = File(context.cacheDir, "test-${System.nanoTime()}").apply { mkdirs() } }
    override fun tearDown() { directory.deleteRecursively(); super.tearDown() }
    private fun jpeg(): ByteArray { val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888); return try { ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it); it.toByteArray() } } finally { bitmap.recycle() } }
    fun testThreeCapturesPersistInOrder() { val store = PhotoStore(directory); store.load(); repeat(3) { store.save(jpeg(), null) }; val photos = PhotoStore(directory).load().first; assertEquals(3, photos.size); assertEquals(3, photos.map { it.id }.distinct().size); photos.forEach { assertTrue(store.file(it).length() > 0); assertTrue(store.thumbnail(it).length() > 0) } }
    fun testFailedRetakePreservesOriginal() { val store = PhotoStore(directory); val first = store.save(jpeg(), null).first(); assertTrue(runCatching { store.save(byteArrayOf(1, 2), first.id) }.isFailure); assertEquals(first, PhotoStore(directory).load().first.first()); assertTrue(store.file(first).exists()) }
    fun testRetakeDeleteRestartAndAnswer() { val store = PhotoStore(directory); val first = store.save(jpeg(), null).first(); val replaced = store.save(jpeg(), first.id); assertEquals(1, replaced.size); assertFalse(store.file(first).exists()); store.saveAnswer("persisted response fixture"); assertEquals("persisted response fixture", PhotoStore(directory).load().second); store.delete(replaced.first().id); assertEquals(0, PhotoStore(directory).load().first.size); store.save(jpeg(), null); store.restart(); assertEquals(0, PhotoStore(directory).load().first.size) }
    fun testInvalidImagesAndMissingFilesAreNotCounted() { assertTrue(runCatching { PhotoStore.validate(byteArrayOf(-1, -40, -1, -39)) }.isFailure); val store = PhotoStore(directory); val photo = store.save(jpeg(), null).first(); store.file(photo).delete(); assertEquals(0, PhotoStore(directory).load().first.size) }
}
