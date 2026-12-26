package com.example.packing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.camera.CapturedGarmentPhoto
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.WarmAlabaster
import java.io.File

@Composable
fun PackingPlannerScreen(
    uiState: PackingPlannerUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    onTripMode: (String,Int) -> Unit = { _, _ -> },
    onUpdateDestination: (String) -> Unit,
    onUpdateTripDays: (Int) -> Unit,
    onSelectClimate: (String) -> Unit,
    onToggleActivity: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onGeneratePlan: () -> Unit,
    onToggleShowBuilder: (Boolean) -> Unit,
    onSelectSavedPlan: (String) -> Unit,
    onToggleItemPacked: (planId: String, garmentId: String) -> Unit,
    onDeletePlan: (String) -> Unit,
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val wardrobeById = remember(wardrobe) { wardrobe.associateBy { it.id } }
    val cleanCount = remember(wardrobe) { wardrobe.count { !it.inLaundry } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
        modifier = modifier,
    ) { innerPadding ->
        PackingPlannerContent(
            uiState = uiState,
            wardrobe = wardrobe,
            onTripMode = onTripMode, onUpdateDestination = onUpdateDestination,
            onUpdateTripDays = onUpdateTripDays,
            onSelectClimate = onSelectClimate,
            onToggleActivity = onToggleActivity,
            onUpdateNotes = onUpdateNotes,
            onGeneratePlan = onGeneratePlan,
            onToggleShowBuilder = onToggleShowBuilder,
            onSelectSavedPlan = onSelectSavedPlan,
            onToggleItemPacked = onToggleItemPacked,
            onDeletePlan = onDeletePlan,
            showTitleHeader = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
fun PackingPlannerContent(
    uiState: PackingPlannerUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    onTripMode: (String,Int) -> Unit = { _, _ -> },
    onUpdateDestination: (String) -> Unit,
    onUpdateTripDays: (Int) -> Unit,
    onSelectClimate: (String) -> Unit,
    onToggleActivity: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onGeneratePlan: () -> Unit,
    onToggleShowBuilder: (Boolean) -> Unit,
    onSelectSavedPlan: (String) -> Unit,
    onToggleItemPacked: (planId: String, garmentId: String) -> Unit,
    onDeletePlan: (String) -> Unit,
    showTitleHeader: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val wardrobeById = remember(wardrobe) { wardrobe.associateBy { it.id } }
    val cleanCount = remember(wardrobe) { wardrobe.count { !it.inLaundry } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("packing_scroll_container"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header or Compact New Trip Row
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (showTitleHeader) {
                        Text(
                            text = stringResource(R.string.packing_screen_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.packing_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = stringResource(R.string.packing_screen_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                    if (uiState.savedPlans.isNotEmpty() && !uiState.showBuilderForm) {
                        Surface(
                            onClick = { onToggleShowBuilder(true) },
                            color = EspressoInk,
                            contentColor = ChampagneGold,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("packing_new_trip_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.packing_new_trip_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

            // Saved Trips Switcher
            if (uiState.savedPlans.isNotEmpty()) {
                item(key = "saved_trips") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.packing_saved_trips_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.savedPlans, key = { it.id }) { plan ->
                                val active = !uiState.showBuilderForm && uiState.activePlan?.id == plan.id
                                Surface(
                                    onClick = { onSelectSavedPlan(plan.id) },
                                    color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                                    contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    ),
                                ) {
                                    Text(
                                        text = "${plan.destination} (${plan.days}d)",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Trip Builder Form
            if (uiState.showBuilderForm) {
                item(key = "builder_form") {
                    TripBuilderCard(
                        uiState = uiState,
                        cleanWardrobeCount = cleanCount,
                        onTripMode = onTripMode, onUpdateDestination = onUpdateDestination,
                        onUpdateTripDays = onUpdateTripDays,
                        onSelectClimate = onSelectClimate,
                        onToggleActivity = onToggleActivity,
                        onUpdateNotes = onUpdateNotes,
                        onGeneratePlan = onGeneratePlan,
                    )
                }
            }

            // Loading / Error States
            when (val genState = uiState.generationState) {
                PackingGenerationState.Idle -> Unit

                PackingGenerationState.Loading -> {
                    item(key = "packing_loading") {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = stringResource(R.string.packing_loading_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                is PackingGenerationState.Error -> {
                    item(key = "packing_error") {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = genState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // Active Packing Plan Detail & Interactive Checklist
            val activePlan = uiState.activePlan
            if (activePlan != null && !uiState.showBuilderForm) {
                item(key = "plan_header_${activePlan.id}") {
                    ActivePlanOverviewCard(
                        plan = activePlan,
                        onDelete = { onDeletePlan(activePlan.id) },
                    )
                }

                item(key = "checklist_title") {
                    Text(
                        text = stringResource(R.string.packing_checklist_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                items(activePlan.items, key = { "${activePlan.id}_${it.garmentId}" }) { entry ->
                    PackedGarmentChecklistRow(
                        entry = entry,
                        garment = wardrobeById[entry.garmentId],
                        onTogglePacked = { onToggleItemPacked(activePlan.id, entry.garmentId) },
                    )
                }

                if (activePlan.dayPlans.isNotEmpty()) {
                    item(key = "day_plans_title") {
                        Text(
                            text = stringResource(R.string.packing_day_plans_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    items(activePlan.dayPlans, key = { "${activePlan.id}_${it.dayLabel}_${it.outfitTitle}" }) { day ->
                        DayPlanCard(
                            dayPlan = day,
                            wardrobeById = wardrobeById,
                        )
                    }
                }

                if (activePlan.missingEssentials.isNotEmpty()) {
                    item(key = "missing_essentials") {
                        PackingNotesCard(
                            title = stringResource(R.string.packing_missing_title),
                            bullets = activePlan.missingEssentials,
                        )
                    }
                }

                if (activePlan.packingTips.isNotEmpty()) {
                    item(key = "packing_tips") {
                        PackingNotesCard(
                            title = stringResource(R.string.packing_tips_title),
                            bullets = activePlan.packingTips,
                        )
                    }
                }
            }
        }
    }

@Composable
private fun TripBuilderCard(
    uiState: PackingPlannerUiState,
    cleanWardrobeCount: Int,
    onTripMode: (String,Int) -> Unit = { _, _ -> },
    onUpdateDestination: (String) -> Unit,
    onUpdateTripDays: (Int) -> Unit,
    onSelectClimate: (String) -> Unit,
    onToggleActivity: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onGeneratePlan: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("packing_builder_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (cleanWardrobeCount == 0) {
                Text(
                    text = stringResource(R.string.packing_empty_wardrobe_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            OutlinedTextField(
                value = uiState.destination,
                onValueChange = onUpdateDestination,
                label = { Text(stringResource(R.string.packing_destination_label)) },
                placeholder = { Text(stringResource(R.string.packing_destination_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("packing_destination_input"),
            )

            // Trip Length Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.packing_days_label),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = { onUpdateTripDays(uiState.tripDays - 1) },
                        enabled = uiState.tripDays > 1,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("packing_days_decrease"),
                    ) {
                        Icon(imageVector = Icons.Default.Remove, contentDescription = "Decrease days")
                    }
                    Surface(
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.packing_days_value, uiState.tripDays),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = { onUpdateTripDays(uiState.tripDays + 1) },
                        enabled = uiState.tripDays < 14,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("packing_days_increase"),
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Increase days")
                    }
                }
            }

            // Climate Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.packing_climate_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PackingOptions.climates) { climate ->
                        val active = climate == uiState.selectedClimate
                        Surface(
                            onClick = { onSelectClimate(climate) },
                            color = if (active) EspressoInk else MaterialTheme.colorScheme.background,
                            contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            ),
                        ) {
                            Text(
                                text = climate,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            // Activities Multi-select
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.packing_activities_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PackingOptions.activities) { activity ->
                        val active = activity in uiState.selectedActivities
                        Surface(
                            onClick = { onToggleActivity(activity) },
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            ),
                        ) {
                            Text(
                                text = activity,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = uiState.notes,
                onValueChange = onUpdateNotes,
                label = { Text(stringResource(R.string.packing_notes_label)) },
                placeholder = { Text(stringResource(R.string.packing_notes_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Plan with",style=MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                items(listOf("Offline","Forecast","Gemini")) { mode ->
                    androidx.compose.material3.FilterChip(uiState.route==mode,{ onTripMode(mode,uiState.startOffset) },{Text(mode)})
                }
            }
            if(uiState.route=="Forecast") {
                Text("Send the city to Open-Meteo. The 16-day forecast starts today. Later dates use your chosen climate.")
                Text("Departure · in ${uiState.startOffset} days")
                androidx.compose.material3.Slider(uiState.startOffset.toFloat(),{onTripMode("Forecast",it.toInt())},valueRange=0f..15f,steps=14)
            } else Text(if(uiState.route=="Offline") "Matches clean clothes to each day using your chosen climate and activities." else "Shares trip details and clean clothing metadata with Gemini. Requires your key.")
            Button(
                onClick = onGeneratePlan,
                enabled = cleanWardrobeCount > 0 &&
                    uiState.destination.isNotBlank() &&
                    uiState.generationState !is PackingGenerationState.Loading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("packing_generate_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.packing_generate_cta),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ActivePlanOverviewCard(
    plan: PackingPlan,
    onDelete: () -> Unit,
) {
    val total = plan.items.size
    val packed = plan.packedCount
    val progress = if (total == 0) 0f else packed.toFloat() / total.toFloat()

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = EspressoInk),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Luggage,
                        contentDescription = null,
                        tint = ChampagneGold,
                    )
                    Column {
                        Text(
                            text = "${plan.destination} · ${plan.days}d",
                            style = MaterialTheme.typography.headlineMedium,
                            color = WarmAlabaster,
                        )
                        Text(
                            text = "${plan.climate} • ${plan.activities.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.packing_delete_trip_cd),
                        tint = WarmAlabaster.copy(alpha = 0.75f),
                    )
                }
            }

            if (plan.capsuleSummary.isNotBlank()) {
                Text(
                    text = plan.capsuleSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmAlabaster.copy(alpha = 0.9f),
                )
            }

            Text(
                text = stringResource(R.string.packing_progress_label, packed, total),
                style = MaterialTheme.typography.labelMedium,
                color = ChampagneGold,
            )
            LinearProgressIndicator(
                progress = { progress },
                color = ChampagneGold,
                trackColor = WarmAlabaster.copy(alpha = 0.2f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
        }
    }
}

@Composable
private fun PackedGarmentChecklistRow(
    entry: PackedGarmentEntry,
    garment: CapturedGarmentPhoto?,
    onTogglePacked: () -> Unit,
) {
    val context = LocalContext.current
    Surface(
        onClick = onTogglePacked,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            0.75.dp,
            if (entry.isPacked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("packing_item_${entry.garmentId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(
                checked = entry.isPacked,
                onCheckedChange = { onTogglePacked() },
            )
            if (garment != null) {
                val req = remember(garment.filePath) {
                    ImageRequest.Builder(context)
                        .data(File(garment.filePath))
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = garment.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = garment?.displayTitle ?: entry.garmentId,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (entry.isPacked) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (entry.isPacked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.packingReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DayPlanCard(
    dayPlan: TripOutfitDayPlan,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
) {
    val context = LocalContext.current
    val garments = remember(dayPlan.garmentIds, wardrobeById) {
        dayPlan.garmentIds.mapNotNull { wardrobeById[it] }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = dayPlan.dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = dayPlan.outfitTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (dayPlan.activity.isNotBlank()) {
                Text(
                    text = dayPlan.activity,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (garments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(garments, key = { it.id }) { item ->
                        val req = remember(item.filePath) {
                            ImageRequest.Builder(context)
                                .data(File(item.filePath))
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackingNotesCard(
    title: String,
    bullets: List<String>,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            bullets.forEach { bullet ->
                Text(
                    text = "• $bullet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
