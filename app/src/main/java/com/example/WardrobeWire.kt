package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.camera.*
import java.io.*
import java.net.Socket
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

internal data class WardrobeTile(val title:String,val category:String,val wears:Int,val laundry:Boolean,val image:File)
internal data class DeviceCloset(val name:String,val tiles:List<WardrobeTile>)

/** Only display-size, re-encoded garment images and the listed fields cross the link. */
internal object WardrobeWire {
    private const val LIMIT=3000
    private const val IMAGE=1024*1024
    private val random=SecureRandom()
    fun randomBytes(n:Int)=ByteArray(n).also{random.nextBytes(it)}

    private class Frames(socket:Socket,val key:SecretKey,val receiving:Boolean){
        val input=DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output=DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
        val session:ByteArray
        var seq=0
        init {
            socket.soTimeout=20000
            val mine=randomBytes(32)
            output.write(mine)
            output.flush()
            val other=ByteArray(32).also{input.readFully(it)}
            session=if(receiving) mine+other else other+mine
        }
        private fun cipher(mode:Int,iv:ByteArray):Cipher {
            val direction=if((mode==Cipher.ENCRYPT_MODE)==receiving) "receiver" else "sender"
            val tag="Atelier/51/$direction/${seq++}".toByteArray()
            return Cipher.getInstance("AES/GCM/NoPadding").apply{
                init(mode,key,GCMParameterSpec(128,iv))
                updateAAD(session)
                updateAAD(tag)
            }
        }
        fun send(data:ByteArray){
            val iv=randomBytes(12)
            val bytes=cipher(Cipher.ENCRYPT_MODE,iv).doFinal(data)
            output.writeInt(bytes.size)
            output.write(iv)
            output.write(bytes)
            output.flush()
        }
        fun read(max:Int):ByteArray {
            val length=input.readInt()
            require(length in 16..max+16)
            val iv=ByteArray(12).also{input.readFully(it)}
            return cipher(Cipher.DECRYPT_MODE,iv).doFinal(ByteArray(length).also{input.readFully(it)})
        }
    }
    fun thumbnail(f:File):ByteArray{
        val source=checkNotNull(LocalCutout.decode(f))
        val factor=minOf(1f,800f/maxOf(source.width,source.height))
        val thumb=Bitmap.createScaledBitmap(source,maxOf(1,(source.width*factor).toInt()),maxOf(1,(source.height*factor).toInt()),true)
        if(source!==thumb)source.recycle()
        return try{
            ByteArrayOutputStream().also{check(thumb.compress(Bitmap.CompressFormat.JPEG,90,it))}.toByteArray().also{require(it.size<=IMAGE)}
        }finally{thumb.recycle()}
    }
    fun catalog(name:String,items:List<CapturedGarmentPhoto>):ByteArray {
        require(items.size<=LIMIT)
        val list=JSONArray()
        items.forEach {p->
            val f=File(p.filePath)
            check(f.isFile)
            val id=Adaptive.hash("${p.id}/${f.length()}/${f.lastModified()}".toByteArray())
            list.put(JSONObject().put("photo",id).put("name",p.displayTitle.take(100))
                .put("type",p.category.key).put("worn",p.wearCount).put("laundry",p.inLaundry))
        }
        return JSONObject().put("device",name.take(48)).put("items",list).toString().toByteArray()
    }
    fun parse(bytes:ByteArray,folder:File):DeviceCloset {
        val root=JSONObject(bytes.toString(Charsets.UTF_8))
        val items=root.getJSONArray("items")
        require(items.length()<=LIMIT)
        val hash=Regex("[a-f0-9]{64}")
        return DeviceCloset(root.getString("device").take(48),List(items.length()){i->
            val row=items.getJSONObject(i)
            val id=row.getString("photo")
            require(hash.matches(id))
            WardrobeTile(row.getString("name").take(100),row.getString("type").take(24),
                row.getInt("worn").coerceIn(0,1000000),row.getBoolean("laundry"),File(folder,"$id.jpg"))
        })
    }
    fun snapshot(folder:File):DeviceCloset?=runCatching{parse(File(folder,"index.json").readBytes(),folder)}.getOrNull()

    fun send(socket:Socket,key:SecretKey,device:String,items:List<CapturedGarmentPhoto>,active:()->Boolean={true}):String{
        val pipe=Frames(socket,key,false)
        val primary=pipe.read(256).toString(Charsets.UTF_8)
        check(primary.isNotBlank() && active())
        pipe.send(catalog(device,items))
        val requested=pipe.read(LIMIT)
        check(requested.size==items.size)
        items.forEachIndexed {i,item->
            check(active())
            if(requested[i].toInt()==1)pipe.send(thumbnail(File(item.filePath)))
        }
        pipe.send("end".toByteArray())
        check(pipe.read(16).contentEquals("saved".toByteArray()))
        return primary
    }
    fun receive(socket:Socket,key:SecretKey,device:String,folder:File,active:()->Boolean={true}):String {
        val pipe=Frames(socket,key,true)
        pipe.send(device.take(48).toByteArray())
        val data=pipe.read(3*1024*1024)
        val closet=parse(data,folder)
        require(closet.name.isNotBlank() && active())
        folder.mkdirs()
        val missing=ByteArray(closet.tiles.size){if(closet.tiles[it].image.isFile)0 else 1}
        pipe.send(missing)
        var remaining=512L*1024*1024
        val added=mutableListOf<File>()
        var committed=false
        try{
            closet.tiles.forEachIndexed {i,row->
                check(active())
                if(missing[i].toInt()==1) {
                    val img=pipe.read(IMAGE)
                    val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(img,0,img.size,opt)
                    require(opt.outMimeType=="image/jpeg" && opt.outWidth in 1..800 && opt.outHeight in 1..800)
                    row.image.replaceSafely{it.write(img)}
                    added.add(row.image)
                }
                remaining-=row.image.length()
                check(remaining>=0)
            }
            require(pipe.read(16).contentEquals("end".toByteArray()))
            synchronized(WardrobeWire) {
                check(active())
                val index=File(folder,"index.json")
                if(!index.isFile || !index.readBytes().contentEquals(data)) index.replaceSafely{it.write(data)}
                committed=true
                val keep=closet.tiles.map{it.image.name}.toSet()
                folder.listFiles()?.filter{it.extension=="jpg" && it.name !in keep}?.forEach{it.delete()}
            }
            pipe.send("saved".toByteArray())
            return closet.name
        }finally{if(!committed)added.forEach{it.delete()}}
    }
}
