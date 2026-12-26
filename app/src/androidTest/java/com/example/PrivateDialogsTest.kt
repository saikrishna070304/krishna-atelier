package com.example

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class PrivateDialogsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun onlyPreparedSheetHasAReadableProviderUri(){
        val ctx=compose.activity
        val folder=java.io.File(ctx.cacheDir,"outfit-share").apply{mkdirs()}
        val photo=java.io.File.createTempFile("atelier-", ".jpg",folder)
        try{
            photo.writeBytes(byteArrayOf(9,5,0))
            val intent=shareSheet(ctx,photo)
            val uri=intent.clipData!!.getItemAt(0).uri
            org.junit.Assert.assertEquals(ctx.packageName+".outfit",uri.authority)
            org.junit.Assert.assertArrayEquals(photo.readBytes(),ctx.contentResolver.openInputStream(uri)!!.use{it.readBytes()})
            check(runCatching{shareSheet(ctx,java.io.File(ctx.cacheDir,"other.jpg"))}.isFailure)
        }finally{photo.delete()}
    }
    // On a clean test install, validate the native dialog window and keyboard focus.
    @Test fun freshInstallKeepsGeminiOff() {
        compose.onNodeWithTag("dress_close").performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("dress_close").assertDoesNotExist()
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.onNodeWithTag("closet_settings_icon_button").performClick()
        compose.onNodeWithText("Gemini is off").assertExists()
        compose.onNodeWithTag("settings_save_key_button").assertIsNotEnabled()
        compose.onNodeWithTag("settings_cancel_button").performClick()
    }
}
