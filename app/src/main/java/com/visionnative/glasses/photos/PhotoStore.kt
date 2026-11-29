package com.visionnative.glasses.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import com.visionnative.glasses.BuildConfig
import com.visionnative.glasses.model.Photo
import com.visionnative.glasses.model.SessionRules
import com.visionnative.glasses.util.Diagnostics
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Commit new files, then the atomic index, then remove superseded files. Never the reverse. */
class PhotoStore(private val root: File, private val limit: Int = BuildConfig.MAX_PHOTOS) {
    private val directory = File(root, "photos").apply { check(mkdirs() || isDirectory) }
    private val index = AtomicFile(File(root, "session.json"))
    private var photos = emptyList<Photo>()
    private var answer = ""

    @Synchronized fun load(): Pair<List<Photo>, String> {
        val stream = try { index.openRead() } catch (_: java.io.FileNotFoundException) { return emptyList<Photo>() to "" }
        val json = stream.use { JSONObject(it.readBytes().toString(Charsets.UTF_8)) }
        require(json.getInt("version") == 1) { "Unsupported session index" }
        val entries = json.getJSONArray("photos")
        val restored = (0 until entries.length()).map { i -> entries.getJSONObject(i).let {
            Photo(it.getString("id"), it.getString("file"), it.getString("thumbnail"), it.getInt("width"), it.getInt("height"), it.getLong("bytes"))
        } }
        require(restored.size <= limit)
        photos = restored.filter { p -> runCatching {
            val dimensions = validate(file(p).readBytes())
            check(dimensions.first == p.width && dimensions.second == p.height)
            val thumbnail = BitmapFactory.decodeFile(thumbnail(p).path) ?: error("Missing thumbnail")
            thumbnail.recycle()
        }.isSuccess }
        answer = if (photos.size == restored.size) json.optString("answer", "") else ""
        if (photos.size != restored.size) commit(photos, answer)
        return photos.toList() to answer
    }

    fun file(p: Photo): File = child(p.file)
    fun thumbnail(p: Photo): File = child(p.thumbnail)
    private fun child(name: String): File {
        require(name.matches(Regex("[a-f0-9-]+(?:\\.thumb)?\\.jpg"))) { "Invalid stored filename" }
        return File(directory, name)
    }

    @Synchronized fun save(jpeg: ByteArray, replacementId: String?): List<Photo> {
        val start = android.os.SystemClock.elapsedRealtime()
        val (width, height) = validate(jpeg)
        Diagnostics.event("VN_CAPTURE_VALIDATED", "width=$width height=$height bytes=${jpeg.size}")
        val id = UUID.randomUUID().toString()
        val photo = Photo(id, "$id.jpg", "$id.thumb.jpg", width, height, jpeg.size.toLong())
        val next = SessionRules.replaceOrAppend(photos, photo, replacementId, limit)
        val target = file(photo)
        val thumb = thumbnail(photo)
        val old = photos.find { it.id == replacementId }
        try {
            FileOutputStream(target).use { it.write(jpeg); it.fd.sync() }
            validate(target.readBytes())
            val bitmap = decodeSampled(target, 320)
            try { FileOutputStream(thumb).use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)); it.fd.sync() } }
            finally { bitmap.recycle() }
            (BitmapFactory.decodeFile(thumb.path) ?: error("Thumbnail validation failed")).recycle()
            commit(next, "")
            photos = next
            answer = ""
        } catch (e: Exception) { target.delete(); thumb.delete(); throw e }
        old?.let { file(it).delete(); thumbnail(it).delete() }
        Diagnostics.event("VN_CAPTURE_SAVED", "bytes=${target.length()} durationMs=${android.os.SystemClock.elapsedRealtime() - start}")
        Diagnostics.event("PHOTO_SAVED", "count=${photos.size}")
        Diagnostics.event("PHOTO_COUNT_CHANGED", "count=${photos.size}")
        return photos.toList()
    }

    @Synchronized fun delete(id: String): List<Photo> {
        val old = photos.first { it.id == id }
        val next = photos.filterNot { it.id == id }
        commit(next, ""); photos = next; answer = ""
        file(old).delete(); thumbnail(old).delete()
        Diagnostics.event("PHOTO_COUNT_CHANGED", "count=${photos.size}")
        return photos.toList()
    }

    @Synchronized fun restart(): List<Photo> {
        commit(emptyList(), ""); photos = emptyList(); answer = ""
        directory.listFiles()?.forEach { it.delete() }
        Diagnostics.event("PHOTO_COUNT_CHANGED", "count=0")
        return photos
    }

    @Synchronized fun saveAnswer(text: String) { commit(photos, text); answer = text }

    private fun commit(next: List<Photo>, result: String) {
        val array = JSONArray()
        next.forEach { p -> array.put(JSONObject().put("id", p.id).put("file", p.file).put("thumbnail", p.thumbnail).put("width", p.width).put("height", p.height).put("bytes", p.bytes)) }
        val bytes = JSONObject().put("version", 1).put("photos", array).put("answer", result).toString().toByteArray()
        val out = index.startWrite()
        try { out.write(bytes); index.finishWrite(out) } catch (e: Exception) { index.failWrite(out); throw e }
    }

    companion object {
        fun validate(bytes: ByteArray): Pair<Int, Int> {
            require(bytes.size in 4..8_388_608) { "JPEG is empty or exceeds 8 MiB" }
            require(bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[bytes.size - 2] == 0xff.toByte() && bytes.last() == 0xd9.toByte()) { "Invalid JPEG markers" }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outMimeType == "image/jpeg" && bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong() * bounds.outHeight <= 24_000_000) { "Invalid JPEG dimensions" }
            val options = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, bounds.outHeight, 1024) }
            (BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: error("JPEG decoding failed")).recycle()
            return bounds.outWidth to bounds.outHeight
        }
        fun sample(width: Int, height: Int, max: Int): Int { var sample = 1; while (maxOf(width, height) / sample > max) sample *= 2; return sample }
        fun decodeSampled(file: File, max: Int): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, bounds.outHeight, max) }) ?: error("Image decoding failed")
        }
    }
}
