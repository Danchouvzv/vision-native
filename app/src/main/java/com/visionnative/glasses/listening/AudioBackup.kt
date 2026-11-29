package com.visionnative.glasses.listening

import com.visionnative.glasses.voice.WaveFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Bounded rolling files; header repair uses recorded PCM bytes, never guessed speech. */
class AudioBackup(private val directory:File,val index:Int,private val rate:Int):AutoCloseable {
    private val part=File(directory,ListeningRules.fileName(index).removeSuffix(".wav")+".part")
    private val target=File(directory,ListeningRules.fileName(index))
    private val output:RandomAccessFile
    var bytes=0;private set
    private var closed=false
    init{require(rate in WaveFormat.sampleRates&&index in 0 until ListeningRules.MAX_SEGMENTS);check(!part.exists()&&!target.exists());output=RandomAccessFile(part,"rw");output.write(WaveFormat.header(rate,2));output.setLength(44);output.seek(44)}
    fun append(buffer:ByteArray,count:Int){check(!closed);require(count>0&&count%2==0&&count<=buffer.size&&bytes+count<=rate*2*ListeningRules.CHUNK_SECONDS);output.write(buffer,0,count);bytes+=count}
    fun checkpoint(){check(!closed);if(bytes>0){val position=output.filePointer;output.seek(0);output.write(WaveFormat.header(rate,bytes));output.seek(position);output.fd.sync()}}
    fun finish():AudioSegment? {
        if(closed)return null
        try{checkpoint()}finally{output.close();closed=true}
        if(bytes==0){check(part.delete());return null}
        check(part.renameTo(target));return AudioSegment(index,target.name,rate,bytes)
    }
    override fun close(){if(!closed){try{checkpoint()}finally{output.close();closed=true}}}
    companion object {
        fun inspect(file:File):AudioSegment {
            val match=Regex("chunk-([0-9]{6})\\.(wav|part)").matchEntire(file.name) ?: error("Invalid audio name")
            val index=match.groupValues[1].toInt();require(file.length() in 46..2_500_000)
            val header=ByteArray(44);RandomAccessFile(file,"r").use{it.readFully(header)}
            val b=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            require(String(header,0,4)=="RIFF"&&String(header,8,8)=="WAVEfmt "&&b.getInt(16)==16&&b.getShort(20).toInt()==1&&b.getShort(22).toInt()==1&&b.getShort(34).toInt()==16&&String(header,36,4)=="data")
            val rate=b.getInt(24);val bytes=((file.length()-44)/2*2).toInt()
            require(rate in WaveFormat.sampleRates&&bytes in 2..rate*2*ListeningRules.CHUNK_SECONDS)
            require(b.getInt(28)==rate*2&&b.getShort(32).toInt()==2)
            if(file.name.endsWith(".wav"))require(b.getInt(4).toLong()==file.length()-8L&&b.getInt(40)==bytes&&file.length()%2==0L)
            return AudioSegment(index,ListeningRules.fileName(index),rate,bytes)
        }
        /** Only repairs owned files. Invalid files are retained for explicit user recovery/deletion. */
        fun recover(directory:File):List<AudioSegment> {
            val found=mutableListOf<AudioSegment>()
            directory.listFiles()?.filter{it.isFile&&it.name.matches(Regex("chunk-[0-9]{6}\\.(wav|part)"))}?.sortedBy{it.name}?.forEach{file->
                if(file.name.endsWith(".part")&&file.length()<=44){file.delete();return@forEach}
                runCatching{val segment=inspect(file);if(file.name.endsWith(".part"))RandomAccessFile(file,"rw").use{it.setLength(segment.pcmBytes+44L);it.seek(0);it.write(WaveFormat.header(segment.sampleRate,segment.pcmBytes));it.fd.sync()}
                    val target=File(directory,segment.file);if(file!=target){check(!target.exists());check(file.renameTo(target))};found.add(segment)}
            }
            return found.distinctBy{it.index}.sortedBy{it.index}
        }
    }
}
