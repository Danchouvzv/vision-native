package com.visionnative.glasses.voice

import android.content.Context
import android.util.AtomicFile
import java.io.File

/** One active photo session, original answer plus bounded versioned history. No backup/export. */
class ConversationStore(context:Context) {
    private val file=AtomicFile(File(context.noBackupFilesDir,"conversation-v1.json"))
    @Synchronized fun load():ConversationSession? {
        if(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists())return null
        val text=file.openRead().use{input->
            val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=4_000_000);out.write(buffer,0,n)}
            out.toByteArray().toString(Charsets.UTF_8)
        }
        return ConversationCodec.decode(text)
    }
    @Synchronized fun save(session:ConversationSession){
        val bytes=ConversationCodec.encode(session).toByteArray();require(bytes.size<=4_000_000)
        val output=file.startWrite();try{output.write(bytes);file.finishWrite(output)}catch(e:Exception){file.failWrite(output);throw e}
    }
    @Synchronized fun delete(){file.delete();check(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists())}
}
