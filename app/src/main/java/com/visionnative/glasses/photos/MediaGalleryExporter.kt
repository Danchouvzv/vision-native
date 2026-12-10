package com.visionnative.glasses.photos

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.visionnative.glasses.util.Diagnostics
import java.security.MessageDigest

/** Writes only our JPEG copies. Session restart/retake/delete never delete these MediaStore items. */
class MediaGalleryExporter(context:Context){
    private val app=context.applicationContext
    private val resolver=app.contentResolver
    private val prefs=app.getSharedPreferences("gallery-published",0)
    fun publish(id:String,jpeg:ByteArray):PhotoExportResult=synchronized(lock){
        if(Build.VERSION.SDK_INT<29)return@synchronized PhotoExportResult(PhotoExportState.UNSUPPORTED)
        require(id.matches(Regex("[a-f0-9-]{36}")))
        if(prefs.getBoolean(id,false))return@synchronized PhotoExportResult(PhotoExportState.ALREADY_EXPORTED)
        try{
            PhotoStore.validate(jpeg)
            val collection=MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val name="VN_$id.jpg"
            // Recover a completed publication after interruption before its local marker was written.
            val existing=resolver.query(collection,arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DISPLAY_NAME}=? AND ${MediaStore.Images.Media.RELATIVE_PATH}=? AND ${MediaStore.Images.Media.IS_PENDING}=0",
                arrayOf(name,FOLDER),null)?.use{cursor->if(cursor.moveToFirst())ContentUris.withAppendedId(collection,cursor.getLong(0))else null}
            if(existing!=null){verify(existing,jpeg);prefs.edit().putBoolean(id,true).commit();return@synchronized PhotoExportResult(PhotoExportState.READY_FOR_IMPORT)}
            val result=PhotoExportFlow.publish(id,jpeg,object:PhotoExportDestination<Uri>{
                override fun begin(id:String):Uri=resolver.insert(collection,ContentValues().apply{
                    put(MediaStore.Images.Media.DISPLAY_NAME,name);put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH,FOLDER);put(MediaStore.Images.Media.DATE_TAKEN,System.currentTimeMillis());put(MediaStore.Images.Media.IS_PENDING,1)
                }) ?: error("Gallery insert failed")
                override fun write(target:Uri,bytes:ByteArray){resolver.openOutputStream(target,"w")?.use{it.write(bytes)} ?: error("Gallery stream unavailable")}
                override fun verify(target:Uri,bytes:ByteArray){this@MediaGalleryExporter.verify(target,bytes)}
                override fun publish(target:Uri){check(resolver.update(target,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)==1)}
                override fun discard(target:Uri){resolver.delete(target,null,null)}
            })
            if(result.state==PhotoExportState.READY_FOR_IMPORT)prefs.edit().putBoolean(id,true).commit()
            Diagnostics.event("PHOTO_GALLERY_EXPORT","state=${result.state.name} phoneConfirmed=false")
            result
        }catch(e:Exception){Diagnostics.failure("PHOTO_GALLERY_EXPORT_FAILED","MEDIASTORE",e);PhotoExportResult(PhotoExportState.FAILED)}
    }
    private fun verify(uri:Uri,expected:ByteArray){
        val digest=MessageDigest.getInstance("SHA-256");var count=0
        resolver.openInputStream(uri)?.use{input->val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;count+=n;check(count<=expected.size);digest.update(buffer,0,n)}} ?: error("Cannot reopen gallery copy")
        check(count==expected.size&&MessageDigest.isEqual(digest.digest(),MessageDigest.getInstance("SHA-256").digest(expected)))
    }
    companion object{const val FOLDER="DCIM/VisionNative/";private val lock=Any()}
}
