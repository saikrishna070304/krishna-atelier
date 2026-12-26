package com.example

import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.*
import com.example.camera.*
import coil.compose.AsyncImage
import java.io.File

@Composable
internal fun DressMe(closet:ClothingCameraUiState, pieces:List<CapturedGarmentPhoto>, enabled:Boolean,
    ready:Boolean, local40:Boolean, setLocal:(Boolean)->Unit, save:(String)->Boolean, pick:(android.net.Uri)->Unit, enable:(Boolean)->Unit,close:()->Unit, fixture:Resources40?=null) {
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val photo=closet.userPortraitPath

    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(pick) }
    BackHandler { close() }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Label("Krishna Atelier   /   Portraits")
            Text("Your studio photo",style=MaterialTheme.typography.headlineLarge)
            Text("Use a well-lit, front-facing photo showing your whole body. Keep your arms slightly away from your sides.")
            if(closet.importingPortrait) LinearProgressIndicator()
            else if(photo!=null) AsyncImage(File(photo),"Your reference photo",Modifier.height(168.dp))
            OutlinedButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.fillMaxWidth().testTag("portrait_pick"),enabled=!closet.importingPortrait) {Text(if(photo==null) "Choose my photo" else "Update my photo")}
            closet.errorMessage?.let { Text(it,color=MaterialTheme.colorScheme.error) }
            if(!enabled) Button(close,Modifier.fillMaxWidth().testTag("dress_close"),enabled=!closet.importingPortrait) {
                Text(when {local40->"Back to local looks";pieces.isNotEmpty()->"Back to your look";else->"Continue without a key"})
            }
            if(enabled) TextButton({enable(false)}){ Text("Pause cloud generation for offline use") }
            if(fixture==null) FittingRoom(photo,pieces,ready,save,enabled,key,{key=it})
            AdaptivePanel(photo,local40,setLocal,fixture)
            if(!enabled) {

                Text("On Home, tap ChatGPT or outfit photo to share manually or import a photo offline.",style=MaterialTheme.typography.bodySmall)
            }
            if(!LOCAL_AI_ONLY){
            Text("Automatic portraits · Google Gemini",style=MaterialTheme.typography.titleMedium)
            if(!ready && pieces.isEmpty()) OutlinedTextField(key,{key=it},Modifier.fillMaxWidth(),singleLine=true,
                label={Text("Gemini API key")},visualTransformation=PasswordVisualTransformation())
            else if(ready) Text("Gemini key saved on this device")
            else Text("Enter your key in the fitting room above.")
            if(pieces.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    pieces.forEach {PieceImage(it,Modifier.size(82.dp))}
                }
                Text(pieces.joinToString(" · "){it.displayTitle})
            } else Text("Add pieces in Scan to start your first look.")
            Text("Enable once to send your reference photo and the selected clothes and their descriptions to Google Gemini automatically for each new look and swipe on Home or Studio. Each request may cost money. Pause anytime in Portraits.",style=MaterialTheme.typography.bodySmall)
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
            Button({
                if(ready || save(key.trim())) {
                    key=""
                    enable(true);close()
                } else error="Could not save this key. Check your device security settings."
            },Modifier.fillMaxWidth().testTag("dress_generate"),enabled=!closet.importingPortrait && photo!=null && (ready || key.isNotBlank())) {
                Text(if(enabled) "Resume daily portraits" else "Enable automatic portraits")
            }
            if(enabled) TextButton({enable(false);close()}) { Text("Pause automatic portraits") }
            if(enabled) TextButton(close,Modifier.testTag("dress_close")) { Text("Back") }
            }
        }
    }
}
