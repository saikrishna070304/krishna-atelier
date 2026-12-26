package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.verticalScroll
import android.graphics.Bitmap
import androidx.lifecycle.ViewModelProvider
import com.example.camera.ClothingCameraViewModel
import androidx.compose.ui.test.*
import android.graphics.Canvas
import java.io.File
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h850dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AtelierNavigationTest {
    @org.junit.Before fun launchSetup() {
        captureIfRequested("setup31")
        compose.onNodeWithTag("portrait_pick").assertExists()
        if(LOCAL_AI_ONLY) {
            compose.onNodeWithTag("dress_generate").assertDoesNotExist()
            compose.onNodeWithText("Automatic portraits · Google Gemini").assertDoesNotExist()
        }else compose.onNodeWithTag("dress_generate").assertIsNotEnabled()
        compose.onNodeWithTag("dress_close").performScrollTo().performClick()
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun portraitSetupStaysDismissedAndCanBeReopened() {
        check(compose.activity.privatePrefs.getBoolean("introSeen5",false))
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("home_import").assertExists()
        compose.onNodeWithTag("tools_Portraits").performScrollTo().performClick()
        compose.onNodeWithTag("portrait_pick").assertExists()
        compose.onNodeWithTag("dress_close").performClick()
        compose.onNodeWithTag("home_import").assertExists()
    }

    @Test fun primaryOnlyShowsEntryBeforeScreenLock() {
        compose.runOnIdle {
            DeviceLink.prefs(compose.activity).edit().putBoolean("owner",true).apply()
            DeviceLink.restart()
        }
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.onNodeWithTag("closet_settings_icon_button").performClick()
        compose.onNodeWithText("Dev Mode").assertExists()
        compose.onNodeWithText("Second phone").assertDoesNotExist()
        compose.onNodeWithText("Import private owner file").assertDoesNotExist()
    }

    @Test fun ordinaryInstallHasSyncWithoutDevMode() {
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.onNodeWithTag("closet_settings_icon_button").performClick()
        compose.onNodeWithText("Dev Mode").assertDoesNotExist()
        compose.onNodeWithTag("device_settings").assertDoesNotExist()
        compose.onNodeWithTag("settings_cancel_button").performClick()
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.onNodeWithTag("privacy").performClick()
        compose.onNodeWithTag("device_settings").performScrollTo().performClick()
        compose.onNodeWithText("Scan pairing QR").performScrollTo().assertExists()
        compose.onNodeWithText("Pair & sync wardrobe").assertIsNotEnabled()
        compose.onNodeWithText("Dev Mode").assertDoesNotExist()
        compose.onNodeWithTag("done_devices").performClick()
    }

    @Test fun offlineEditorCanChangeTools(){
        val b=Bitmap.createBitmap(320,500,Bitmap.Config.ARGB_8888).apply{eraseColor(android.graphics.Color.BLUE)}
        val pose=savePrint(compose.activity,b,true)
        val item=com.example.camera.CapturedGarmentPhoto("garment",pose.path,com.example.camera.ClothingCategory.TOP,1)
        compose.runOnIdle{compose.activity.setContent{
            com.example.ui.theme.AtelierTheme(darkTheme=true){
                androidx.compose.material3.Surface{FitEditor(b,pose,listOf(item),Cut51(),{},{})}
            }
        }}
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onNodeWithText("Shoulders").performScrollTo().performClick()
        compose.onNodeWithText("Shoulders   ·   100%").assertExists()
        compose.onNodeWithText("Save look").assertIsEnabled()
    }
    @Test fun oneTimeFittingRequiresReviewAndGalleryOpens() {
        val c=compose.activity
        val photo=Bitmap.createBitmap(320,440,Bitmap.Config.ARGB_8888)
        photo.eraseColor(android.graphics.Color.rgb(126,144,122))
        val pose=savePrint(c,photo,true)
        savePrint(c,photo)
        val item=com.example.camera.CapturedGarmentPhoto("sample",pose.path,com.example.camera.ClothingCategory.TOP,1)
        compose.runOnIdle {
            c.setContent {
                com.example.ui.theme.AtelierTheme(darkTheme=true) {
                    androidx.compose.material3.Surface {
                        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())){
                            FittingRoom(null,listOf(item),true,{error("No key should be saved")},false,"",{})
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Tailored").performScrollTo().performClick()
        compose.onNodeWithTag("offline51").assertIsEnabled()
        captureIfRequested("fitting5")
        if(LOCAL_AI_ONLY){
            compose.onNodeWithText("Accelerated Studio").assertExists()
            compose.onNodeWithTag("fit_once").assertDoesNotExist()
            compose.onNodeWithText("Personal Gemini API key").assertDoesNotExist()
        }else{
            compose.onNodeWithTag("fit_once").performScrollTo().performClick()
            compose.onNodeWithText("Send this look to Google?").assertExists()
            compose.onNodeWithText("Cancel").performClick()
        }
        compose.waitForIdle()
        compose.onNodeWithText("Back up studio").performScrollTo()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("View portrait").assertIsDisplayed().performClick()
        compose.waitUntil(5000){idleAndroid();compose.onAllNodesWithText("Saved portrait").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Saved portrait").assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Back up studio").performScrollTo().assertIsDisplayed()
    }

    @Test fun freshInstallHasLocalClosetAndNavigableTabs() {
        compose.onNodeWithTag("home_import").assertIsDisplayed()
        captureIfRequested("welcome")
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.onNodeWithTag("empty_closet_import_button").assertIsDisplayed()
        captureIfRequested("empty")
        for (tab in listOf("stylist", "planner", "scan", "home", "closet")) {
            compose.onNodeWithTag("nav_bar_$tab").performClick().assertIsSelected()
            if (tab=="planner") captureIfRequested("plans")
            if (tab=="planner") compose.onNodeWithTag("plan_calendar").performClick().assertIsSelected()
            if (tab=="scan") captureIfRequested("batch")
        }
    }

    @Test fun profileChangesPersistAndToolsCanClose() {
        compose.onNodeWithTag("tools_Profile").performClick()
        compose.onNodeWithTag("measure_0").performTextReplacement("179")
        compose.onNodeWithText("Relaxed").performClick()
        captureIfRequested("profile")
        compose.onNodeWithTag("save_profile").performScrollTo().performClick()
        compose.waitForIdle()
        check(Fit.read(compose.activity).height==179 && Fit.read(compose.activity).fit=="Relaxed")
        compose.onNodeWithTag("nav_bar_scan").performClick()
        compose.onNodeWithTag("tools_Care label").performClick()
        compose.onNodeWithText("Crossed tub").performScrollTo().performClick().assertIsSelected()
        captureIfRequested("care")
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.onNodeWithTag("tools_Appearance").performScrollTo().performClick()
        compose.onNodeWithTag("theme_Ivory").performClick()
        compose.waitForIdle()
        check(compose.activity.privatePrefs.getString("paletteMode","")=="Ivory")
        captureIfRequested("appearance")
    }

    private fun idleAndroid() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }

    private fun captureIfRequested(name: String) {
        val path = System.getProperty("atelier.captureDir") ?: return
        compose.runOnIdle {
            val root = compose.activity.window.decorView
            val image = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(image))
            File(path, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun scanningRequiresReviewAndSavesCorrections() {
        val model = ViewModelProvider(compose.activity, ClothingCameraViewModel.Factory)[ClothingCameraViewModel::class.java]
        val file = model.createPendingCaptureFile()
        PrivateClosetTest().sample(file)
        compose.runOnIdle { model.onPhotoCaptured(file) }
        compose.waitUntil(30000) { idleAndroid(); !model.uiState.value.isLocalScan }
        compose.waitForIdle()
        check(model.uiState.value.savedPhotos.isEmpty())
        compose.onNodeWithTag("review_view_1").performClick()
        check(model.uiState.value.pendingReviewPhoto?.filePath == file.path)
        compose.onNodeWithTag("review_view_0").performClick()
        compose.onNodeWithTag("shade_Navy").performClick()
        compose.onNodeWithTag("category_chip_outerwear").performClick()
        compose.waitForIdle()
        captureIfRequested("review")
        compose.onNodeWithTag("review_save_button").performClick()
        compose.waitUntil(10000) { idleAndroid(); model.uiState.value.savedPhotos.size == 1 }
        val saved = model.uiState.value.savedPhotos.single()
        check(saved.color == "Navy" && saved.category.key == "outerwear")
        compose.onNodeWithTag("closet_grid_card_${saved.id}").assertIsDisplayed()
        captureIfRequested("closet")
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.onNodeWithTag("open_studio").performScrollTo().performClick()
        compose.onNodeWithTag("pin").performScrollTo().performClick()
        compose.onNodeWithText("A  /  PINNED").assertExists()
        captureIfRequested("compare")
        compose.onNodeWithTag("favorite").performClick()
        compose.onNodeWithText("Saved").assertExists()
        compose.onNodeWithTag("vote_1").performScrollTo().performClick().assertIsSelected()
    }

    @Test fun batchReviewMovesForwardOnlyOnDecision() {
        val model = ViewModelProvider(compose.activity,ClothingCameraViewModel.Factory)[ClothingCameraViewModel::class.java]
        val sample = File(compose.activity.cacheDir,"sample.jpg")
        PrivateClosetTest().sample(sample)
        val uri = android.net.Uri.fromFile(sample)
        compose.runOnIdle { model.importBatch(listOf(uri,uri),"Could not open") }
        compose.waitUntil(30000) {
            idleAndroid()
            val s = model.uiState.value
            s.pendingReviewPhoto != null && !s.isLocalScan
        }
        check(model.uiState.value.remainingImports == 1 && model.uiState.value.savedPhotos.isEmpty())
        compose.onNodeWithTag("review_save_button").performClick()
        compose.waitUntil(30000) {
            idleAndroid()
            val s = model.uiState.value
            s.pendingReviewPhoto != null && !s.isLocalScan && s.savedPhotos.size == 1
        }
        check(model.uiState.value.duplicateOf != null)
        compose.onNodeWithTag("review_retake_button").performClick()
        compose.waitForIdle()
        check(model.uiState.value.pendingReviewPhoto==null && model.uiState.value.savedPhotos.size==1)
    }

    @Test fun pinSurvivesChangingTheOutfit() {
        val model = ViewModelProvider(compose.activity,ClothingCameraViewModel.Factory)[ClothingCameraViewModel::class.java]
        val style = ViewModelProvider(compose.activity,com.example.ai.OutfitStylistViewModel.Factory)[com.example.ai.OutfitStylistViewModel::class.java]
        val fixtures = listOf(android.graphics.Color.rgb(28,78,194),android.graphics.Color.rgb(175,76,42))
        for ((index,color) in fixtures.withIndex()) {
            val source = model.createPendingCaptureFile()
            PrivateClosetTest().sample(source,color)
            compose.runOnIdle { model.onPhotoCaptured(source) }
            compose.waitUntil(30000) { idleAndroid(); !model.uiState.value.isLocalScan }
            compose.waitForIdle()
            if (index==0) captureIfRequested("review-local")
            compose.onNodeWithTag("review_save_button").performClick()
            compose.waitUntil(10000) { idleAndroid(); model.uiState.value.savedPhotos.size==index+1 }
            compose.waitForIdle()
        }
        compose.onNodeWithTag("nav_bar_stylist").performClick()
        compose.onNodeWithTag("pin").performScrollTo().performClick()
        val pinned = requireNotNull(style.uiState.value.pinned)
        compose.runOnIdle { style.nextLook() }
        compose.waitForIdle()
        check(style.uiState.value.pinned==pinned)
        val current = style.uiState.value.resolveSelectedGarments(model.uiState.value.savedPhotos)
        check(current.single().id !in pinned.ids)
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        captureIfRequested("two-looks")
        compose.onNodeWithTag("canvas_open").performScrollTo().performClick()
        compose.waitUntil(30000) {
            idleAndroid()
            compose.onAllNodesWithTag("canvas_art").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("canvas_art").assertIsDisplayed()
        captureIfRequested("canvas")
        compose.waitForIdle()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.onNodeWithTag("like_save").performScrollTo().performClick()
        compose.onNodeWithTag("undo_look").performScrollTo().performClick()
        compose.waitForIdle()
        check(style.undoStack.isEmpty() && style.uiState.value.votes.isEmpty())
        compose.onNodeWithTag("pass").performScrollTo().performClick()
        compose.waitForIdle()
        check(style.uiState.value.votes.values.contains(-1))
        compose.onNodeWithTag("undo_look").performScrollTo().performClick()
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(800)
        captureIfRequested("wardrobe")
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.mainClock.advanceTimeBy(800)
        captureIfRequested("today")
        compose.onNodeWithTag("tools_Colors").performClick()
        captureIfRequested("palette")
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithTag("tools_Insights").performClick()
        captureIfRequested("insights")
    }
    @Test fun wholeLookFromClosetToCanvas() {
        val model=ViewModelProvider(compose.activity,ClothingCameraViewModel.Factory)[ClothingCameraViewModel::class.java]
        val store=com.example.camera.ClothingPhotoStorage(compose.activity)
        val pieces=listOf(
            Triple("Ink trousers",com.example.camera.ClothingCategory.BOTTOM,"#354253"),
            Triple("Terracotta tee",com.example.camera.ClothingCategory.TOP,"#B55638"),
            Triple("Sage pocket tee",com.example.camera.ClothingCategory.TOP,"#6F8878"))
        for((i,triple) in pieces.withIndex()) {
            val (title,category,hex)=triple
            val src=store.createPendingCaptureFile()
            val image=Bitmap.createBitmap(720,720,Bitmap.Config.ARGB_8888)
            val c=Canvas(image)
            c.drawColor(0xfff6f4ef.toInt())
            val p=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val rgb=android.graphics.Color.parseColor(hex)
            fun shape(d:String)=androidx.core.graphics.PathParser.createPathFromPathData(d)
            val outline=if(i==0) "M208 55 Q360 68 512 55 L528 195 L501 650 L375 650 L360 236 L345 650 L219 650 L192 195 Z"
                else "M274 73 Q360 173 446 73 L546 107 L659 259 L553 338 L515 287 L525 617 Q360 639 195 617 L205 287 L167 338 L61 259 L174 107 Z"
            p.color=rgb
            c.drawPath(shape(outline),p)
            c.save()
            c.clipPath(shape(outline))
            p.shader=android.graphics.LinearGradient(120f,140f,534f,174f,intArrayOf(0x27000000,0x16ffffff,0x17000000,0x18ffffff,0x0affffff,0x19000000,0x0affffff,0x21000000),null,android.graphics.Shader.TileMode.MIRROR)
            c.drawPaint(p)
            p.shader=null
            p.strokeWidth=1.4f
            p.color=0x15ffffff
            for(y in 0..720 step 5) c.drawLine(0f,y.toFloat(),720f,y+3f,p)
            p.color=0x4d000000
            p.style=android.graphics.Paint.Style.STROKE
            p.strokeWidth=3.5f
            if(i==0) {
                c.drawPath(shape("M196 88 Q360 104 526 88 M269 98 Q266 170 195 185 M451 98 Q454 170 525 185 M358 96 L358 228 M379 95 L379 183 Q379 207 360 207 M188 628 L526 628"),p)
                p.color=0xffc09861.toInt()
                p.style=android.graphics.Paint.Style.FILL
                c.drawCircle(359f,78f,7f,p)
            } else {
                c.drawPath(shape("M73 243 L182 322 M647 243 L538 322 M180 596 Q360 617 540 596 M246 60 Q360 213 474 60"),p)
                p.strokeWidth=10f
                p.color=0x35000000
                c.drawPath(shape("M255 65 Q360 187 465 65"),p)
                p.strokeWidth=2.5f
                c.drawPath(shape("M174 105 Q235 192 205 290 M546 105 Q485 192 515 290 M389 232 L481 232 L478 329 L436 343 L390 328 Z M389 244 L481 244"),p)
                p.style=android.graphics.Paint.Style.FILL
                p.color=0xffdfc392.toInt()
                c.drawRect(449f,239f,470f,250f,p)
            }
            c.restore()
            src.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG,96,it) }
            image.recycle()
            kotlinx.coroutines.runBlocking {
                store.commitPendingPhoto(com.example.camera.CapturedGarmentPhoto("demo$i",src.path,category,1,
                    title=title,colorHex=hex,color=title.substringBefore(" "),wearCount=i))
            }
        }
        compose.runOnIdle { model.refreshSavedPhotos() }
        compose.waitUntil(15000) { idleAndroid();model.uiState.value.savedPhotos.size==3 }
        compose.waitForIdle()
        fun settle(label:String) {
            if(System.getProperty("atelier.captureDir")==null) return
            repeat(3) {
                Thread.sleep(160)
                idleAndroid()
                compose.mainClock.advanceTimeBy(400)
                compose.waitForIdle()
            }
            captureIfRequested(label)
        }
        compose.onNodeWithTag("swipe_board").assertExists()
        settle("outfit")
        compose.onNodeWithText("Before you buy").performScrollTo().performClick()
        compose.onNodeWithText("Choose product photo").assertExists()
        settle("shopping511")
        compose.onNodeWithText("Wishlist",substring=true,ignoreCase=false).performScrollTo().performClick()
        compose.onNodeWithText("Shopping budget").assertExists()
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithText("My daily edit").performScrollTo().performClick()
        compose.onNodeWithText("Wedding").performClick()
        compose.onNodeWithText("Style my wardrobe").performScrollTo().performClick()
        settle("edition55")
        compose.onNodeWithText("Full screen").performScrollTo().performClick()
        compose.onNodeWithText("Back to edit").performClick()
        compose.onNodeWithText("Open full-screen gallery").performScrollTo().performClick()
        compose.onNodeWithText("Close gallery").performClick()
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithTag("phone_look").performScrollTo().performClick()
        compose.onNodeWithTag("phone_pick").assertExists()

        compose.onNodeWithTag("phone_close").performClick()
        compose.onNodeWithTag("lift").performScrollTo().performClick()
        compose.onNodeWithTag("dress_generate").assertIsNotEnabled()
        settle("tryon31")
        compose.onNodeWithTag("dress_close").performScrollTo().performClick()
        compose.onNodeWithTag("nav_bar_closet").performClick()
        settle("collection")
        compose.onNodeWithTag("nav_bar_home").performClick()
        compose.onNodeWithTag("tools_Colors").performClick()
        settle("harmonies")
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithTag("tools_Insights").performClick()
        settle("stats")
        compose.onNodeWithTag("tool_done").performClick()
        compose.onNodeWithTag("nav_bar_stylist").performClick()
        settle("detail")
        compose.onNodeWithTag("canvas_open").performScrollTo().performClick()
        compose.waitUntil(30000) {idleAndroid(); compose.onAllNodesWithTag("canvas_art").fetchSemanticsNodes().isNotEmpty()}
        settle("arrange")
        compose.onNodeWithTag("canvas_art").performTouchInput { swipeRight() }
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("nav_bar_planner").performClick()
        compose.onNodeWithTag("planner_weekly_refresh_button").performClick()
        settle("agenda")
        compose.onNodeWithTag("planner_tab_travel_pack").performClick()
        settle("travel")
        compose.onNodeWithTag("plan_calendar").performClick()
        settle("calendar")
        // Local display fixture only. No API credentials, network or personal photo in the project.
        val source=System.getProperty("atelier.captureDir")?.let { File(it,"reference-example.png") }
        val bitmap=source?.takeIf {it.isFile}?.let {android.graphics.BitmapFactory.decodeFile(it.path)}
            ?: Bitmap.createBitmap(60,80,Bitmap.Config.ARGB_8888)
        val style=ViewModelProvider(compose.activity,com.example.ai.OutfitStylistViewModel.Factory)[com.example.ai.OutfitStylistViewModel::class.java]
        val book=ViewModelProvider(compose.activity,com.example.lookbook.LookbookViewModel.Factory)[com.example.lookbook.LookbookViewModel::class.java]
        val selected=style.uiState.value.resolveSelectedGarments(model.uiState.value.cleanPhotos)
        val shot=checkNotNull(com.example.ai.shotFor("demo","fixture",selected,0))
        val sample=androidx.compose.runtime.mutableStateOf(com.example.ai.DailyFrame(shot,photo=bitmap))
        compose.runOnIdle {
            compose.activity.setContent {
                com.example.ui.theme.AtelierTheme(darkTheme=true) {
                    Today(false,model.uiState.value,style.uiState.value,book.uiState.value,model,style,book,{},sample.value,{}, {},{})
                }
            }
        }
        compose.onNodeWithTag("daily_photo").assertIsDisplayed()
        settle("privatePortrait")
        compose.onNodeWithTag("daily_photo").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        check(style.portraits.revision==1)
        compose.runOnIdle { sample.value=com.example.ai.DailyFrame(shot,problem="Gemini quota reached. Automatic portraits paused. Check your quota before retrying.") }
        compose.onNodeWithTag("daily_retry").performScrollTo().performClick()
        check(style.portraits.revision==2)
        settle("quota32")
        compose.runOnIdle {
            compose.activity.setContent {
                com.example.ui.theme.AtelierTheme(darkTheme=true) {
                    DressMe(model.uiState.value.copy(userPortraitPath=null),emptyList(),false,false,false,{},{false},{},{},{},
                        Resources40(11776,6012,67000,8,512,"Vulkan",false,false,true,true))
                }
            }
        }
        compose.onNodeWithTag("enable40").assertIsNotEnabled()
        settle("adaptive40")
        compose.onNodeWithText("Switch to Compact").performClick()
        compose.onNodeWithText("Compact · 29 MB").assertExists()
        settle("compact40")
        compose.runOnIdle {
            compose.activity.setContent {
                com.example.ui.theme.AtelierTheme(darkTheme=true) {
                    PhoneLook(selected,"fixture",{}) { }
                }
            }
        }
        compose.onNodeWithTag("phone_look").performClick()
        compose.onNodeWithText("1. Copy prompt").performScrollTo().performClick()
        compose.onNodeWithText("2. Share to ChatGPT").assertExists()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        val dialogNode=compose.onNode(isDialog()).fetchSemanticsNode()
        compose.runOnIdle {
            val path = System.getProperty("atelier.captureDir") ?: return@runOnIdle
            val root=(dialogNode.root as android.view.View).rootView
            if(root.width>0 && root.height>0) {
                val image=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
                root.draw(Canvas(image))
                File(path,"phone34.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
            }
        }
    }
}
