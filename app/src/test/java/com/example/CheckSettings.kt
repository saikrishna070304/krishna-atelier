package com.example

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CheckSettings {
    @org.junit.Before fun launchSetup() {
        compose.onNodeWithTag("portrait_pick").assertExists()
        compose.onNodeWithTag("dress_generate").assertIsNotEnabled()
        compose.onNodeWithTag("dress_close").performScrollTo().performClick()
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun settings() {
        compose.onNodeWithTag("nav_bar_closet").performClick()
        compose.onNodeWithTag("closet_settings_icon_button").performClick()
        compose.onNodeWithText("Gemini is off").assertExists()
        compose.onNodeWithTag("settings_save_key_button").assertIsNotEnabled()
        compose.onNodeWithTag("settings_cancel_button").performClick()
        compose.onNodeWithTag("closet_settings_icon_button").assertIsDisplayed()
    }
}
