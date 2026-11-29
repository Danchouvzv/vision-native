package com.visionnative.glasses.listening

import android.util.AtomicFile
import com.visionnative.glasses.photos.PhotoStore
import java.io.File
import java.util.UUID

class ListeningStore(root:File) {
    private val directory=File(root,"listening").apply{check(isDirectory||mkdirs())}
    fun folder(id:String):File{require(UUID.fromString(id).toString()==id);return File(directory,id).apply{check(isDirectory||mkdirs())}}
    fun audio(id:String)=File(folder(id),"audio").apply{check(isDirectory||mkdirs())}
    fun photos(id:String)=PhotoStore(File(folder(id),"questions"))
    @Synchronized fun save(s:ListeningSession){val bytes=ListeningCodec.encode(s).toByteArray();require(bytes.size<=5_000_000);val f=AtomicFile(File(folder(s.id),"index.json"));val out=f.startWrite();try{out.write(bytes);f.finishWrite(out)}catch(e:Exception){f.failWrite(out);throw e}}
    @Synchronized fun load(id:String):ListeningSession {
        val file=AtomicFile(File(folder(id),"index.json"));val text=file.openRead().use{input->val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=5_000_000);output.write(buffer,0,n)};output.toString("UTF-8")}
        val original=ListeningCodec.decode(text);val recovered=AudioBackup.recover(audio(id));val known=original.segments.associateBy{it.index}
        val merged=(original.segments+recovered.filter{it.index !in known}).sortedBy{it.index}
        val problem=audio(id).listFiles()?.any{f->f.isFile&&f.name.matches(Regex("chunk-[0-9]{6}\\.(wav|part)"))&&runCatching{AudioBackup.inspect(f)}.isFailure}==true || merged.any{a->!File(audio(id),a.file).isFile}
        val questions=photos(id).load().first
        return ListeningRules.validate(original.copy(segments=merged,photos=questions,interrupted=original.interrupted||merged!=original.segments,audioProblem=problem)).also{if(it!=original)save(it)}
    }
    fun sessions():List<ListeningSession> = directory.listFiles()?.filter{it.isDirectory&&runCatching{UUID.fromString(it.name)}.isSuccess}?.mapNotNull{runCatching{load(it.name)}.getOrNull()}?.sortedByDescending{it.createdAt}.orEmpty()
    fun create():ListeningSession {require(sessions().size<20){"Delete an old listening session first"};return ListeningSession().also(::save)}
    fun delete(id:String){val dir=folder(id);check(dir.deleteRecursively()&&!dir.exists())}
}
