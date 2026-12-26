package com.example.closet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DryCleaning
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.camera.GarmentTagPresets
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.WarmAlabaster

@Composable
fun ClosetBatchActionBar(
    selectedCount: Int,
    statusMessage: String?,
    onSelectAll: () -> Unit,
    onApplyBatchTag: (String) -> Unit,
    onMarkBatchLaundry: () -> Unit,
    onMarkBatchClean: () -> Unit,
    onExitBatchMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onExitBatchMode)

    var showTagDrawer by remember { mutableStateOf(false) }
    var customTagDraft by remember { mutableStateOf("") }

    Surface(
        color = ObsidianSurface,
        contentColor = WarmAlabaster,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.35f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("closet_batch_action_bar"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.closet_batch_selected_count, selectedCount),
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextButton(
                        onClick = onSelectAll,
                        modifier = Modifier.testTag("batch_select_all_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.closet_batch_select_all),
                            color = WarmAlabaster,
                        )
                    }
                    TextButton(
                        onClick = onExitBatchMode,
                        modifier = Modifier.testTag("batch_done_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.closet_batch_done_cta),
                            color = ChampagneGold,
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold,
                )
            }

            AnimatedVisibility(visible = showTagDrawer && selectedCount > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.closet_batch_sheet_title, selectedCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = WarmAlabaster.copy(alpha = 0.78f),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(GarmentTagPresets.allPresetTags, key = { it }) { tag ->
                            Surface(
                                onClick = { onApplyBatchTag(tag) },
                                color = EspressoInk,
                                contentColor = WarmAlabaster,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("batch_apply_tag_$tag"),
                            ) {
                                Text(
                                    text = "#${GarmentTagPresets.formatForDisplay(tag)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customTagDraft,
                            onValueChange = { customTagDraft = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.closet_custom_tag_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WarmAlabaster.copy(alpha = 0.5f),
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = WarmAlabaster,
                                unfocusedTextColor = WarmAlabaster,
                                focusedBorderColor = ChampagneGold,
                                unfocusedBorderColor = WarmAlabaster.copy(alpha = 0.35f),
                                cursorColor = ChampagneGold,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (customTagDraft.isNotBlank()) {
                                        onApplyBatchTag(customTagDraft)
                                        customTagDraft = ""
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_custom_tag_input"),
                        )
                        IconButton(
                            onClick = {
                                if (customTagDraft.isNotBlank()) {
                                    onApplyBatchTag(customTagDraft)
                                    customTagDraft = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("batch_custom_tag_apply_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.closet_custom_tag_add_cd),
                                tint = ChampagneGold,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { showTagDrawer = !showTagDrawer },
                    enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = EspressoInk,
                    ),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("batch_open_tags_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tag,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.closet_batch_tag_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onMarkBatchLaundry,
                    enabled = selectedCount > 0,
                    border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmAlabaster),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("batch_mark_laundry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalLaundryService,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.closet_batch_laundry_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onMarkBatchClean,
                    enabled = selectedCount > 0,
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ChampagneGold),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("batch_mark_clean_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.closet_batch_clean_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
