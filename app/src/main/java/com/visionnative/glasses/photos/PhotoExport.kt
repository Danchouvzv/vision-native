package com.visionnative.glasses.photos

/** Shared-gallery publication is not proof of receipt in iPhone Photos. */
enum class PhotoExportState { READY_FOR_IMPORT, ALREADY_EXPORTED, FAILED, UNSUPPORTED }
data class PhotoExportResult(val state:PhotoExportState){
    fun display()=when(state){
        PhotoExportState.READY_FOR_IMPORT->"GALLERY COPY READY — IMPORT IN HI ROKID\nIPHONE SAVE NOT VERIFIED"
        PhotoExportState.ALREADY_EXPORTED->"EXPORTED PREVIOUSLY — IPHONE STATUS UNKNOWN"
        PhotoExportState.FAILED->"GALLERY COPY FAILED — PRIVATE PHOTO KEPT\nRETRY BEFORE RESTARTING SESSION"
        PhotoExportState.UNSUPPORTED->"GALLERY EXPORT REQUIRES ANDROID 10+\nPRIVATE PHOTO KEPT"
    }
}
interface PhotoExportDestination<T>{
    fun begin(id:String):T
    fun write(target:T,bytes:ByteArray)
    fun verify(target:T,bytes:ByteArray)
    fun publish(target:T)
    fun discard(target:T)
}
object PhotoExportFlow{
    fun <T> publish(id:String,jpeg:ByteArray,destination:PhotoExportDestination<T>):PhotoExportResult{
        require(id.matches(Regex("[a-f0-9-]{36}")))
        var target:T?=null
        return try{
            target=destination.begin(id);destination.write(target,jpeg);destination.verify(target,jpeg);destination.publish(target)
            PhotoExportResult(PhotoExportState.READY_FOR_IMPORT)
        }catch(_:Exception){target?.let{runCatching{destination.discard(it)}};PhotoExportResult(PhotoExportState.FAILED)}
    }
}
