package com.example.closet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.camera.GarmentTagPresets
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.WarmAlabaster

@Composable
fun GarmentTagPickerSection(
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onAddCustomTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCustomInput by remember { mutableStateOf(false) }
    var customTagDraft by remember { mutableStateOf("") }

    val availableTags = remember(selectedTags) {
        (selectedTags + GarmentTagPresets.allPresetTags).distinct()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.LocalOffer,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.closet_detail_tags_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = WarmAlabaster.copy(alpha = 0.82f),
                )
            }

            Surface(
                onClick = { showCustomInput = !showCustomInput },
                color = EspressoInk.copy(alpha = 0.8f),
                contentColor = ChampagneGold,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.75.dp, ChampagneGold.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("toggle_custom_tag_input"),
            ) {
                Text(
                    text = stringResource(R.string.closet_add_custom_tag_cta),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        AnimatedVisibility(visible = showCustomInput) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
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
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (customTagDraft.isNotBlank()) {
                                onAddCustomTag(customTagDraft)
                                customTagDraft = ""
                                showCustomInput = false
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = WarmAlabaster,
                        unfocusedTextColor = WarmAlabaster,
                        focusedBorderColor = ChampagneGold,
                        unfocusedBorderColor = WarmAlabaster.copy(alpha = 0.35f),
                        focusedPlaceholderColor = WarmAlabaster.copy(alpha = 0.5f),
                        unfocusedPlaceholderColor = WarmAlabaster.copy(alpha = 0.5f),
                        cursorColor = ChampagneGold,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_tag_text_field"),
                )

                Surface(
                    onClick = {
                        if (customTagDraft.isNotBlank()) {
                            onAddCustomTag(customTagDraft)
                            customTagDraft = ""
                            showCustomInput = false
                        }
                    },
                    color = ChampagneGold,
                    contentColor = EspressoInk,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("confirm_custom_tag_button"),
                ) {
                    IconButton(
                        onClick = {
                            if (customTagDraft.isNotBlank()) {
                                onAddCustomTag(customTagDraft)
                                customTagDraft = ""
                                showCustomInput = false
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.closet_custom_tag_add_cd),
                            tint = EspressoInk,
                        )
                    }
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(availableTags, key = { it }) { tag ->
                val isSelected = tag in selectedTags
                Surface(
                    onClick = { onToggleTag(tag) },
                    color = if (isSelected) ChampagneGold.copy(alpha = 0.24f) else EspressoInk.copy(alpha = 0.72f),
                    contentColor = if (isSelected) ChampagneGold else WarmAlabaster.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) ChampagneGold else WarmAlabaster.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier.testTag("garment_tag_chip_$tag"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = "#${GarmentTagPresets.formatForDisplay(tag)}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GarmentTagMiniRow(
    tags: List<String>,
    maxVisible: Int = 2,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    val visible = tags.take(maxVisible)
    val overflow = (tags.size - maxVisible).coerceAtLeast(0)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visible.forEach { tag ->
            Surface(
                color = EspressoInk.copy(alpha = 0.72f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.5.dp, WarmAlabaster.copy(alpha = 0.28f)),
            ) {
                Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmAlabaster.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        if (overflow > 0) {
            Surface(
                color = EspressoInk.copy(alpha = 0.72f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
fun ClosetTagFilterStrip(
    tags: List<String>,
    activeTag: String?,
    onSelectTag: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "tags_label") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(end = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.LocalOffer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.closet_filter_tags_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(tags, key = { it }) { tag ->
            val selected = tag == activeTag
            Surface(
                onClick = { onSelectTag(tag) },
                color = if (selected) EspressoInk else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                contentColor = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier.testTag("closet_tag_filter_$tag"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "#${GarmentTagPresets.formatForDisplay(tag)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}
