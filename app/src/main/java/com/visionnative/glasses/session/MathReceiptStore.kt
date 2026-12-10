package com.visionnative.glasses.session

import android.util.AtomicFile
import com.visionnative.glasses.ai.*
import java.io.File

/** Parent is Context.noBackupFilesDir. No export/backup/logging of photographed problem contents. */
class MathReceiptStore(directory:File){
    private val file=AtomicFile(File(directory,"received-math.json"))
    @Synchronized fun save(receipt:MathReceipt){
        val bytes=MathReceiptCodec.encode(receipt).toByteArray(Charsets.UTF_8)
        val stream=file.startWrite()
        try{stream.write(bytes);file.finishWrite(stream)}catch(e:Exception){file.failWrite(stream);throw e}
    }
    @Synchronized fun load(ids:List<String>):MathReceipt?=runCatching{
        val raw=file.openRead().use{input->val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=3000000);out.write(buffer,0,n)}
            String(out.toByteArray(),Charsets.UTF_8)}
        MathReceiptCodec.decode(raw).takeIf{it.matches(ids)}
    }.getOrNull()
    @Synchronized fun clear(){file.delete()}
}
