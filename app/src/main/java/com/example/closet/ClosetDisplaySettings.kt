package com.example.closet

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClosetCardAspect(val key: String, val label: String, val ratio: Float) {
    PORTRAIT_3_4("portrait", "Portrait 3:4", 0.78f),
    SQUARE_1_1("square", "Square 1:1", 1.0f),
    EDITORIAL_4_5("editorial", "Editorial 4:5", 0.85f);

    companion object {
        fun fromKey(raw: String): ClosetCardAspect =
            entries.firstOrNull { it.key == raw } ?: PORTRAIT_3_4
    }
}

enum class ClosetGroupBy(val key: String, val label: String) {
    NONE("none", "No Grouping"),
    CATEGORY("category", "By Category"),
    AVAILABILITY("availability", "Clean vs Laundry"),
    WEAR_TIER("wear_tier", "Most / Least Worn");

    companion object {
        fun fromKey(raw: String): ClosetGroupBy =
            entries.firstOrNull { it.key == raw } ?: NONE
    }
}

data class ClosetDisplaySettings(
    val gridColumns: Int = 2,
    val cardAspect: ClosetCardAspect = ClosetCardAspect.PORTRAIT_3_4,
    val highResolutionMode: Boolean = true,
    val groupBy: ClosetGroupBy = ClosetGroupBy.NONE,
    val showLabelsAndPrice: Boolean = true,
    val showTagsOverlay: Boolean = true,
)

class ClosetDisplaySettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<ClosetDisplaySettings> = _settings.asStateFlow()

    fun update(transform: (ClosetDisplaySettings) -> ClosetDisplaySettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putInt(KEY_COLUMNS, next.gridColumns.coerceIn(2, 4))
            .putString(KEY_ASPECT, next.cardAspect.key)
            .putBoolean(KEY_HIGH_RES, next.highResolutionMode)
            .putString(KEY_GROUP_BY, next.groupBy.key)
            .putBoolean(KEY_SHOW_PRICE, next.showLabelsAndPrice)
            .putBoolean(KEY_SHOW_TAGS, next.showTagsOverlay)
            .apply()
        _settings.value = next
    }

    private fun read(): ClosetDisplaySettings = ClosetDisplaySettings(
        gridColumns = prefs.getInt(KEY_COLUMNS, 2).coerceIn(2, 4),
        cardAspect = ClosetCardAspect.fromKey(prefs.getString(KEY_ASPECT, "portrait").orEmpty()),
        highResolutionMode = prefs.getBoolean(KEY_HIGH_RES, true),
        groupBy = ClosetGroupBy.fromKey(prefs.getString(KEY_GROUP_BY, "none").orEmpty()),
        showLabelsAndPrice = prefs.getBoolean(KEY_SHOW_PRICE, true),
        showTagsOverlay = prefs.getBoolean(KEY_SHOW_TAGS, true),
    )

    companion object {
        private const val PREFS_NAME = "atelier_closet_display_prefs"
        private const val KEY_COLUMNS = "grid_columns"
        private const val KEY_ASPECT = "card_aspect"
        private const val KEY_HIGH_RES = "high_res_mode"
        private const val KEY_GROUP_BY = "group_by"
        private const val KEY_SHOW_PRICE = "show_price"
        private const val KEY_SHOW_TAGS = "show_tags"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClosetDisplaySettingsDialog(
    settings: ClosetDisplaySettings,
    onUpdateSettings: ((ClosetDisplaySettings) -> ClosetDisplaySettings) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.display_settings_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.display_settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Grid Density (2 / 3 / 4 columns)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.display_columns_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(2, 3, 4).forEach { cols ->
                            val active = settings.gridColumns == cols
                            Surface(
                                onClick = { onUpdateSettings { it.copy(gridColumns = cols) } },
                                color = if (active) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("display_cols_$cols"),
                            ) {
                                Text(
                                    text = "$cols Cols",
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                // Card Frame Ratio
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.display_aspect_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ClosetCardAspect.entries.forEach { aspect ->
                            val active = settings.cardAspect == aspect
                            Surface(
                                onClick = { onUpdateSettings { it.copy(cardAspect = aspect) } },
                                color = if (active) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                ),
                            ) {
                                Text(
                                    text = aspect.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Organize / Group By
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.display_group_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ClosetGroupBy.entries.forEach { mode ->
                            val active = settings.groupBy == mode
                            Surface(
                                onClick = { onUpdateSettings { it.copy(groupBy = mode) } },
                                color = if (active) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                ),
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                // High-Resolution Mode
                DisplayToggleRow(
                    title = stringResource(R.string.display_highres_title),
                    subtitle = stringResource(R.string.display_highres_subtitle),
                    checked = settings.highResolutionMode,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(highResolutionMode = enabled) }
                    },
                    testTag = "display_highres_toggle",
                )

                // Show Price & Cost-Per-Wear Badges
                DisplayToggleRow(
                    title = stringResource(R.string.display_labels_title),
                    subtitle = stringResource(R.string.display_labels_subtitle),
                    checked = settings.showLabelsAndPrice,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showLabelsAndPrice = enabled) }
                    },
                    testTag = "display_labels_toggle",
                )

                // Show Tag Pills on Grid Cards
                DisplayToggleRow(
                    title = stringResource(R.string.display_tags_title),
                    subtitle = stringResource(R.string.display_tags_subtitle),
                    checked = settings.showTagsOverlay,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showTagsOverlay = enabled) }
                    },
                    testTag = "display_tags_toggle",
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("display_settings_done"),
            ) {
                Text(stringResource(R.string.closet_batch_done_cta))
            }
        },
    )
}

@Composable
private fun DisplayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
