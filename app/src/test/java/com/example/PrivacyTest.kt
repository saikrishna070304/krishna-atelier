package com.example

import android.app.job.JobScheduler
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivacyTest {
    @org.junit.Before fun launchSetup() {
        compose.onNodeWithTag("portrait_pick").assertExists()
        compose.onNodeWithTag("dress_generate").assertIsNotEnabled()
        compose.onNodeWithTag("dress_close").performScrollTo().performClick()
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun privacyAndSchedulingAreOptIn() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(app.privatePrefs.getBoolean("lock",false))
        assertFalse(app.privatePrefs.getBoolean("remind",false))
        compose.onNodeWithTag("privacy").performClick()
        compose.onNodeWithText("Create encrypted backup").assertExists()
        compose.onNodeWithText("Recently deleted").assertExists()
        compose.onNodeWithText("Done").performClick()
        val jobs = app.getSystemService(JobScheduler::class.java)
        assertTrue(BackupReminder.schedule(app,true))
        assertTrue(requireNotNull(jobs.getPendingJob(703)).isPersisted)
        assertTrue(BackupReminder.schedule(app,false))
        assertNull(jobs.getPendingJob(703))
    }

    @Test fun lockBlocksWardrobeOnRelaunch() {
        compose.runOnIdle { compose.activity.enableLock(true) }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Unlock").assertIsDisplayed()
        compose.onNodeWithTag("home_import").assertDoesNotExist()
    }
}
