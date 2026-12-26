package com.example.ai

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk

@Composable
fun GeminiSettingsDialog(
    hasSavedKey: Boolean,
    onSaveApiKey: (String) -> Boolean,
    onRemoveApiKey: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }

    androidx.compose.ui.window.Dialog(onDismissRequest=onDismiss,
        properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,
            securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=20.dp,vertical=14.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Settings",Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
                    TextButton(onClick=onDismiss,modifier=Modifier.testTag("settings_cancel_button")) {Text("Done")}
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                com.example.DeviceSettings()
                if(com.example.LOCAL_AI_ONLY){
                    Text("5.13 · Accelerated Studio",style=MaterialTheme.typography.titleLarge)
                    Text("Virtual try-on runs on this device. Live weather and paired wardrobe sync can use the network. Fitting photos and results stay out of wardrobe sync.")
                }else{
                Surface(
                    color = if (hasSavedKey) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (hasSavedKey) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (hasSavedKey) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    ),
                ) {
                    Text(
                        text = stringResource(
                            if (hasSavedKey) R.string.settings_gemini_status_saved else R.string.settings_gemini_status_default
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.settings_gemini_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it.trim().take(256); saveFailed = false },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = saveFailed,
                    label = { Text(stringResource(R.string.settings_gemini_key_label)) },
                    placeholder = { Text(stringResource(R.string.settings_gemini_key_placeholder)) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showKey = !showKey },
                            modifier = Modifier.testTag("settings_toggle_key_visibility"),
                        ) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.settings_toggle_key_cd),
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_gemini_key_input"),
                )

                if (saveFailed) {
                    Text("Could not save securely. Check your device lock and try again.", color = MaterialTheme.colorScheme.error)
                }
}
                if (hasSavedKey) {
                    OutlinedButton(
                        onClick = {
                            onRemoveApiKey()
                            keyInput = ""
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_remove_key_button"),
                    ) {
                        Text(stringResource(R.string.settings_gemini_remove_cta))
                    }
                }
                }
            if(!com.example.LOCAL_AI_ONLY) Button(
                onClick = {
                    saveFailed = !onSaveApiKey(keyInput.trim())
                    if (!saveFailed) onDismiss()
                },
                enabled = keyInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
                modifier = Modifier.testTag("settings_save_key_button"),
            ) {
                Text(stringResource(R.string.settings_gemini_save_cta))
            }
            }
        }
    }
}
