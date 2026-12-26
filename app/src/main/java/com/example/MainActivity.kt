package com.example

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricPrompt
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.notifications.AtelierNotificationHelper
import com.example.ui.theme.AtelierTheme

class MainActivity : ComponentActivity() {

    private var deepLinkDestination by mutableStateOf<String?>(null)
    private var deepLinkApplyTransition by mutableStateOf(false)
    private var deepLinkNonce by mutableIntStateOf(0)

    private var palette by mutableStateOf("Gold")
    fun chooseTheme(value:String) {
        privatePrefs.edit().putString("paletteMode",value).apply()
        palette=value
    }
    private var locked by mutableStateOf(true)
    private var message by mutableStateOf("Unlock to open your wardrobe.")
    private var authenticating by mutableStateOf(false)
    private val credential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finishPrompt(it.resultCode == RESULT_OK)
    }

    private fun finishPrompt(ok: Boolean) {
        authenticating = false
        locked = !ok
        if (!ok) message = "Unlock canceled. Try again."
    }

    @Suppress("DEPRECATION")
    private fun unlock() {
        if (authenticating) return
        val manager = getSystemService(KeyguardManager::class.java)
        if (!manager.isDeviceSecure) {
            message = "Set up a device screen lock in Android settings first."
            return
        }
        authenticating = true
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                val auth = android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                BiometricPrompt.Builder(this).setTitle("Unlock Atelier").setAllowedAuthenticators(auth).build()
                    .authenticate(android.os.CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = finishPrompt(true)
                        override fun onAuthenticationError(code: Int, reason: CharSequence) = finishPrompt(false)
                    })
            } else credential.launch(requireNotNull(manager.createConfirmDeviceCredentialIntent("Unlock Atelier", null)))
        }.onFailure { finishPrompt(false) }
    }

    fun enableLock(enabled: Boolean) {
        privatePrefs.edit().putBoolean("lock", enabled).apply()
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        DailyWidget.update(this)
    }

    override fun onStop() {
        if (privatePrefs.getBoolean("lock", false) && !isChangingConfigurations) locked = true
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        AtelierNotificationHelper.ensureChannels(this)
        handleNotificationIntent(intent)

        locked = privatePrefs.getBoolean("lock", false)
        if (locked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        palette=privatePrefs.getString("paletteMode","Gold")!!
        enableEdgeToEdge()
        setContent {
            if(!locked) SyncWhileOpen()
            val dark=when(palette) {
                "System" -> androidx.compose.foundation.isSystemInDarkTheme()
                "Ivory" -> false
                else -> true
            }
            androidx.compose.runtime.SideEffect {
                val bars=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars=!dark
                bars.isAppearanceLightNavigationBars=!dark
            }
            AtelierTheme(darkTheme=dark, variant=palette) {
                val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                if (locked) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("Atelier", style = MaterialTheme.typography.displayMedium)
                            Text(message)
                            Button(onClick = ::unlock, enabled = !authenticating) { Text("Unlock") }
                        }
                    }
                } else holder.SaveableStateProvider("app") { AtelierApp(
                    notificationTargetDestination = deepLinkDestination,
                    notificationApplyTransition = deepLinkApplyTransition,
                    notificationNonce = deepLinkNonce,
                ) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val target = if (intent?.getBooleanExtra("widget",false)==true) "HOME" else intent?.getStringExtra(AtelierNotificationHelper.EXTRA_TARGET_DESTINATION)
        val applyTransition = intent?.getBooleanExtra(
            AtelierNotificationHelper.EXTRA_APPLY_TRANSITION,
            false,
        ) ?: false
        if (!target.isNullOrBlank()) {
            deepLinkDestination = target
            deepLinkApplyTransition = applyTransition
            deepLinkNonce += 1
        }
    }
}
