package com.visionnative.glasses

import com.visionnative.glasses.photos.*

/** Fault-injected shared-media transaction. Not an Android MediaStore or iPhone sync test. */
object PhotoExportChecks{
    private var count=0
    private fun test(name:String,body:()->Unit){body();count++;println("PASS photo export: $name")}
    private const val ID="12345678-1234-1234-1234-123456789abc"
    private val jpeg=byteArrayOf(-1,-40,1,2,-1,-39)
    private class Destination(private val fail:String?=null):PhotoExportDestination<String>{
        val events=mutableListOf<String>();var bytes=byteArrayOf();var visible=false
        private fun stage(s:String){events.add(s);if(fail==s)throw java.io.IOException("Fixture failure")}
        override fun begin(id:String):String{check(id==ID);stage("begin");return "new_pending_image"}
        override fun write(target:String,bytes:ByteArray){stage("write");this.bytes=bytes.copyOf()}
        override fun verify(target:String,bytes:ByteArray){stage("verify");check(this.bytes.contentEquals(bytes))}
        override fun publish(target:String){stage("publish");visible=true}
        override fun discard(target:String){stage("discard");bytes=byteArrayOf();visible=false}
    }
    @JvmStatic fun main(args:Array<String>){
        test("only verified bytes become visible"){
            val d=Destination();val r=PhotoExportFlow.publish(ID,jpeg,d)
            check(r.state==PhotoExportState.READY_FOR_IMPORT&&d.visible&&d.bytes.contentEquals(jpeg))
            check(d.events==listOf("begin","write","verify","publish"))
        }
        for(stage in listOf("begin","write","verify","publish"))test("failure at $stage retains original private JPEG and removes only pending copy"){
            val original=jpeg.copyOf();val d=Destination(stage);val r=PhotoExportFlow.publish(ID,jpeg,d)
            check(r.state==PhotoExportState.FAILED&&!d.visible&&jpeg.contentEquals(original))
            check(d.events.contains("discard")== (stage!="begin"))
        }
        test("cleanup failure does not become false success"){
            val d=object:PhotoExportDestination<String>{override fun begin(id:String)="pending";override fun write(target:String,bytes:ByteArray){throw java.io.IOException()};override fun verify(target:String,bytes:ByteArray){};override fun publish(target:String){};override fun discard(target:String){throw java.io.IOException()}}
            check(PhotoExportFlow.publish(ID,jpeg,d).state==PhotoExportState.FAILED)
        }
        test("invalid filename identifier is never used"){
            val d=Destination();try{PhotoExportFlow.publish("../../outside",jpeg,d);error("accepted path")}catch(_:IllegalArgumentException){};check(d.events.isEmpty())
        }
        test("ready status explicitly does not claim iPhone receipt"){
            val s=PhotoExportResult(PhotoExportState.READY_FOR_IMPORT).display();check(s.contains("IMPORT IN HI ROKID")&&s.contains("IPHONE SAVE NOT VERIFIED"))
        }
        test("previous publication does not claim phone receipt or present existence"){
            val s=PhotoExportResult(PhotoExportState.ALREADY_EXPORTED).display();check(s.contains("PREVIOUSLY")&&s.contains("STATUS UNKNOWN"))
        }
        test("failure status retains private source"){
            check(PhotoExportResult(PhotoExportState.FAILED).display().contains("PRIVATE PHOTO KEPT"))
        }
        test("unsupported Android status is honest"){
            check(PhotoExportResult(PhotoExportState.UNSUPPORTED).display().contains("ANDROID 10+"))
        }
        println("$count photo export checks passed (mocked media destination, not phone synchronization)")
    }
}
