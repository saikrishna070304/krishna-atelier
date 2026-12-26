package com.example

import java.io.*
import java.nio.*
import java.security.MessageDigest
import java.util.zip.CRC32

/** A single interrupted fitting, kept in app-private cache and keyed by the actual input arrays. */
internal class StudioState(private val file:File,inputs:List<IntArray>,prompt:Int,steps:Int){
    private val key:ByteArray
    init{
        val hash=MessageDigest.getInstance("SHA-256")
        hash.update("Studio27.1/$prompt/$steps".toByteArray())
        val scratch=ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        for(a in inputs){
            var pos=0
            while(pos<a.size){
                val n=minOf(a.size-pos,16384)
                scratch.asIntBuffer().put(a,pos,n)
                hash.update(scratch.array(),0,n*4)
                pos+=n
            }
        }
        key=hash.digest()
    }
    fun restore(z:List<FloatArray>,steps:Int):Int{
        if(!file.isFile)return 0
        return try{
            DataInputStream(file.inputStream().buffered()).use{input->
                val saved=ByteArray(key.size)
                input.readFully(saved)
                if(!saved.contentEquals(key))return 0
                val step=input.readInt()
                if(step !in 1..steps)return 0
                val crc=CRC32()
                crc.update(step)
                val all=z.map{a->
                    val bytes=ByteArray(a.size*4)
                    input.readFully(bytes)
                    crc.update(bytes)
                    bytes
                }
                if(input.readLong()!=crc.value || input.read()!=-1)return 0
                for((i,a) in z.withIndex())ByteBuffer.wrap(all[i]).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(a)
                step
            }
        }catch(_:IOException){0}
    }
    fun store(step:Int,z:List<FloatArray>){
        val tmp=File(file.path+".tmp")
        try{
            DataOutputStream(tmp.outputStream().buffered()).use{out->
                out.write(key)
                out.writeInt(step)
                val crc=CRC32()
                crc.update(step)
                for(a in z){
                    val b=ByteBuffer.allocate(4*a.size).order(ByteOrder.LITTLE_ENDIAN)
                    b.asFloatBuffer().put(a)
                    out.write(b.array())
                    crc.update(b.array())
                }
                out.writeLong(crc.value)
            }
            if(!tmp.renameTo(file)){
                // Some file systems cannot rename over an existing destination.
                val old=File(file.path+".previous")
                old.delete()
                if(file.renameTo(old)){
                    if(tmp.renameTo(file))old.delete() else old.renameTo(file)
                }
            }
        }catch(_:IOException){
            // Cache writes are optional. Retain the preceding complete checkpoint.
        }finally{tmp.delete()}
    }
}

