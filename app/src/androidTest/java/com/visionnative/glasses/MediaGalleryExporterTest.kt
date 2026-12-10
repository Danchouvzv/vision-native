package com.visionnative.glasses

import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.net.Uri
import android.content.ContentUris
import android.test.AndroidTestCase
import com.visionnative.glasses.photos.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Real Android MediaStore tests: source compiled here; requires connected execution. Not iPhone import tests. */
@Suppress("DEPRECATION")
class MediaGalleryExporterTest:AndroidTestCase(){
    private fun jpeg():ByteArray{
        val bitmap=Bitmap.createBitmap(64,48,Bitmap.Config.ARGB_8888)
        return try{ByteArrayOutputStream().use{check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it));it.toByteArray()}}finally{bitmap.recycle()}
    }
    private fun published(id:String):List<Uri>{
        val collection=MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return context.contentResolver.query(collection,arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.DISPLAY_NAME}=? AND ${MediaStore.Images.Media.RELATIVE_PATH}=?",
            arrayOf("VN_$id.jpg",MediaGalleryExporter.FOLDER),null)?.use{c->buildList{while(c.moveToNext())add(ContentUris.withAppendedId(collection,c.getLong(0)))}}.orEmpty()
    }
    private fun clean(id:String){published(id).forEach{context.contentResolver.delete(it,null,null)};context.getSharedPreferences("gallery-published",0).edit().remove(id).commit()}
    fun testRestartDeletesPrivateSessionOnly(){
        if(Build.VERSION.SDK_INT<29)return
        val dir=File(context.cacheDir,"export-test-${UUID.randomUUID()}");dir.mkdirs();var id:String?=null
        try{
            val store=PhotoStore(dir);val bytes=jpeg();val photo=store.save(bytes,null).single();id=photo.id
            assertEquals(PhotoExportState.READY_FOR_IMPORT,MediaGalleryExporter(context).publish(photo.id,bytes).state)
            val uri=published(photo.id).single();store.restart()
            assertFalse(store.file(photo).exists());assertEquals(0,PhotoStore(dir).load().first.size)
            val copy=context.contentResolver.openInputStream(uri)!!.use{it.readBytes()};assertTrue(copy.contentEquals(bytes));PhotoStore.validate(copy)
        }finally{id?.let(::clean);dir.deleteRecursively()}
    }
    fun testRepeatedExportDoesNotDuplicateTheImage(){
        if(Build.VERSION.SDK_INT<29)return
        val id=UUID.randomUUID().toString();val bytes=jpeg()
        try{
            val exporter=MediaGalleryExporter(context)
            assertEquals(PhotoExportState.READY_FOR_IMPORT,exporter.publish(id,bytes).state)
            assertEquals(PhotoExportState.ALREADY_EXPORTED,MediaGalleryExporter(context).publish(id,bytes).state)
            assertEquals(1,published(id).size)
        }finally{clean(id)}
    }
    fun testPrivateRetakeAndDeleteDoNotRemoveGalleryCopy(){
        if(Build.VERSION.SDK_INT<29)return
        val dir=File(context.cacheDir,"export-test-${UUID.randomUUID()}");dir.mkdirs();val ids=mutableListOf<String>()
        try{
            val store=PhotoStore(dir);val bytes=jpeg();val first=store.save(bytes,null).single();ids.add(first.id)
            assertEquals(PhotoExportState.READY_FOR_IMPORT,MediaGalleryExporter(context).publish(first.id,bytes).state)
            val next=store.save(bytes,first.id).single();store.delete(next.id)
            assertEquals(1,published(first.id).size);assertFalse(store.file(first).exists())
        }finally{ids.forEach(::clean);dir.deleteRecursively()}
    }
}
