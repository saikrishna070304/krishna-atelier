package com.example

import android.content.Context
import java.io.*
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Install only the six exact, build-pinned ONNX files. Do not unpack arbitrary ZIP paths. */
internal class StudioPack(private val root:File, manifest:String){
    constructor(c:Context):this(c.noBackupFilesDir,c.assets.open("vton/models.txt").bufferedReader().use{it.readText()})
    private val files=manifest.lineSequence().filter{it.isNotBlank()}.associate{
        val (name,len,sha)=it.split(" ")
        require(name.matches(Regex("[a-z0-9]+[.]onnx")))
        name to (len.toLong() to sha)
    }
    val directory=File(root,"studio-models-29")
    private val staging=File(root,"studio-models-29.incoming")
    fun ready()=files.all{(name,info)->File(directory,name).length()==info.first}
    fun install(source:InputStream?,embedded:(String)->InputStream,update:(Int)->Unit){
        if(ready())return
        val expected=files.values.sumOf{it.first}
        check(root.usableSpace>expected+200_000_000){"Free at least 2 GB for offline models."}
        staging.mkdirs()
        val pending=files.keys.toMutableSet()
        val buf=ByteArray(262144)
        var total=0L
        var last=-1
        fun copy(name:String,input:InputStream){
            val (size,sha)=files.getValue(name)
            val digest=MessageDigest.getInstance("SHA-256")
            var bytes=0L
            File(staging,name).outputStream().use{out->
                while(true){
                    val n=input.read(buf)
                    if(n<0)break
                    bytes+=n
                    check(bytes<=size){"Unexpected model size."}
                    digest.update(buf,0,n)
                    out.write(buf,0,n)
                    total+=n
                    val percent=(100*total/expected).toInt()
                    if(percent!=last){last=percent;update(percent)}
                }
                out.fd.sync()
            }
            check(bytes==size && digest.digest().joinToString(""){"%02x".format(it)}==sha){"Model verification failed. Check the original file."}
            pending.remove(name)
        }
        try{
            if(source==null)for(name in files.keys)embedded(name).use{copy(name,it)}
            else ZipInputStream(source.buffered()).use{zip->
                while(pending.isNotEmpty()){
                    val entry=zip.nextEntry?:break
                    check(entry.name in pending){"Choose the original Mobile-VTON-Accelerated29.zip."}
                    copy(entry.name,zip)
                }
            }
            check(pending.isEmpty()){"Missing models. Choose the complete Accelerated ZIP."}
            if(directory.exists())directory.deleteRecursively()
            check(staging.renameTo(directory)){"Could not install the verified models."}
            // Only retire old, app-managed weights after committing all verified replacements.
            for(version in 27..28){
                val obsolete=File(root,"studio-models-$version")
                for(name in files.keys)File(obsolete,name).delete()
                obsolete.delete()
            }
        }finally{staging.deleteRecursively()}
    }
}
