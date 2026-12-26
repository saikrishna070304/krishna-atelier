package com.example

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.*

internal object Pair55{
    fun qr(host:String,code:String):Bitmap{
        val matrix=QRCodeWriter().encode("AT55|$host|$code",BarcodeFormat.QR_CODE,512,512)
        return Bitmap.createBitmap(IntArray(512*512){if(matrix[it%512,it/512])-16777216 else -1},512,512,Bitmap.Config.ARGB_8888)
    }
    fun decode(b:Bitmap):Pair<String,String>{
        val p=IntArray(b.width*b.height)
        b.getPixels(p,0,b.width,0,0,b.width,b.height)
        val binary=BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width,b.height,p)))
        val parts=QRCodeReader().decode(binary,mapOf(DecodeHintType.TRY_HARDER to true)).text.split('|')
        require(parts.size==3 && parts[0]=="AT55")
        require(RelaySync.valid(parts[1]) || DeviceLink.validAddress(parts[1]))
        DeviceLink.secret(parts[2])
        return parts[1] to parts[2]
    }
}

@Composable internal fun ReadPair55(accept:(String,String)->Unit){
    val c=LocalContext.current
    var error by remember{mutableStateOf("")}
    val capture=rememberLauncherForActivityResult(TakePicturePreview()){b->
        if(b!=null)runCatching{Pair55.decode(b)}.onSuccess{accept(it.first,it.second);error="Code read. Review the connection and confirm pairing."}
            .onFailure{error="Fill the camera frame with the QR square or enter the details manually."}
    }
    fun open(){runCatching{capture.launch(null)}.onFailure{error="Camera unavailable. Enter details manually."}}
    val permission=rememberLauncherForActivityResult(RequestPermission()){if(it)open() else error="Camera permission declined. Enter details manually."}
    OutlinedButton({if(c.checkSelfPermission(android.Manifest.permission.CAMERA)==0)open() else permission.launch(android.Manifest.permission.CAMERA)}){Text("Scan pairing QR")}
    if(error.isNotEmpty())Text(error)
}
@Composable internal fun ShowPair55(host:String,code:String){
    val image=remember(host,code){Pair55.qr(host,code).asImageBitmap()}
    Image(image,"Private pairing QR",Modifier.fillMaxWidth().aspectRatio(1f))
    Text("Scan only with your own second phone. This code contains both credentials.")
}
