package com.example

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import javax.imageio.ImageIO

class StudioEngineTest {
 @Test fun recentFittingsRespectMemoryAndUsage(){
    val cache=StudioRepeat()
    assertEquals(4,StudioRepeat.slots(512,300,6500))
    assertEquals(2,StudioRepeat.slots(256,182,5000))
    assertEquals(1,StudioRepeat.slots(192,92,3600))
    assertEquals(0,StudioRepeat.slots(512,34,2000))
    val a=byteArrayOf(1);val b=byteArrayOf(2);val c=byteArrayOf(3)
    cache.remember(a,intArrayOf(1),2)
    cache.remember(b,intArrayOf(2),2)
    assertArrayEquals(intArrayOf(1),cache.find(a))
    cache.remember(c,intArrayOf(3),2)
    assertNull(cache.find(b))
    assertNotNull(cache.find(a))
    cache.trim(0)
    assertNull(cache.find(c))
    assertNull(cache.find(a))
 }
 @Test fun encodedPoseCache(){
    val memory=StudioEncodings()
    val plan=StudioPlan(4,true)
    val image=IntArray(768*1024){it}
    var runs=0
    fun compute()=java.nio.ByteBuffer.allocate(2).also{runs++}
    val result=memory.encode(1,plan,image,::compute)
    assertSame(result,memory.encode(1,plan,image.copyOf(),::compute))
    image[image.lastIndex]++
    assertNotSame(result,memory.encode(1,plan,image,::compute))
    memory.encode(2,plan,image,::compute)
    memory.encode(2,StudioPlan(6,false),image,::compute)
    memory.clear()
    memory.encode(1,plan,image,::compute)
    assertEquals(5,runs)
 }
 @Test fun repeatNeedsExactMatch(){
    val cache=StudioRepeat()
    val pose=File.createTempFile("pose","png")
    val cloth=File.createTempFile("cloth","png")
    try{
        pose.writeBytes(byteArrayOf(4,5,6))
        cloth.writeBytes(byteArrayOf(1,2,3))
        fun key(style:Int=1)=cache.key(pose,cloth,style,"top","tee")
        val first=key()
        val result=intArrayOf(101,202,303)
        cache.remember(first,result)
        assertSame(result,cache.find(key()))
        assertNull(cache.find(key(2)))
        cloth.writeBytes(byteArrayOf(1,2,4))
        assertNull(cache.find(key()))
        cloth.writeBytes(byteArrayOf(1,2,3))
        pose.writeBytes(byteArrayOf(4,5,7))
        assertNull(cache.find(key()))
        cache.clear()
        assertNull(cache.find(first))
    }finally{pose.delete();cloth.delete()}
 }
 @Test fun tuning(){
    assertTrue(StudioTuning.useful(1000,850,true))
    assertFalse(StudioTuning.useful(1000,850,false))
    assertFalse(StudioTuning.useful(1000,950,true))
    assertFalse(StudioTuning.useful(1000,1200,true))
 }
 @Test fun profiles(){
    assertEquals(StudioPlan(4,true),StudioPlan.choose(8,7200,4100))
    assertEquals(StudioPlan(6,false),StudioPlan.choose(12,15000,9500,8))
    assertEquals(2,StudioPlan.choose(2,7000,3700,2).threads)
 }
 @Test fun checkpoint(){
    val f=File.createTempFile("state",".bin")
    try{
        val state=StudioState(f,listOf(intArrayOf(123)),2,28)
        val z=listOf(floatArrayOf(-1.25f,1f,3f),floatArrayOf(.03f))
        state.store(7,z);state.store(8,z)
        val output=z.map{FloatArray(it.size)}
        assertEquals(0,StudioState(f,listOf(intArrayOf(124)),2,28).restore(output,28))
        assertEquals(8,state.restore(output,28))
        assertArrayEquals(z.first(),output.first(),0f)
        f.writeBytes(f.readBytes().dropLast(1).toByteArray())
        assertEquals(0,state.restore(output,28))
    }finally{f.delete()}
 }
 @Test fun localChain(){
    val dir=System.getenv("ATELIER_VTON")?.let(::File)?:return
    val a=File("src/main/assets/vton")
    fun image(name:String,w:Int,h:Int):IntArray {
        val im=ImageIO.read(File(dir,name))
        return im.getRGB(0,0,w,h,null,0,w)
    }
    val input=image("fitted4/test/image/person.png",768,1024)
    val product=image("data/test/cloth/brown.png",768,1024)
    val tiny=IntArray(224*224){product[(it/224+58)*3*768+(it%224+16)*3]}
    val models=File(dir,"shared29")
    require(File(models,"tryon16.onnx").isFile)
    val engine=StudioEngine(models,{File(a,it).readBytes()},StudioPlan(4,true)){msg,i->File(dir,"jvm28.log").appendText("${System.currentTimeMillis()} $msg $i\n")}
    val second=image("fitted6/test/image/person.png",768,1024)
    val candidates=engine.generate(listOf(input,second,second),product,tiny,2,1)
    assertEquals(3,candidates.size)
    assertFalse(candidates[0].contentEquals(candidates[1]))
    val sim=engine.similarity(tiny,listOf(tiny,IntArray(tiny.size)))
    assertTrue(sim[0]>sim[1])
    val output=candidates.first()
    assertEquals(input.size,output.size)
    assertTrue(output.take(2048).distinct().size>10)
 }
}

