package com.example.stylist

import androidx.compose.material3.TextButton
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ai.OutfitRecommendation
import com.example.ai.OutfitStylistUiState
import com.example.ai.SimulatedCalendarEvent
import com.example.ai.SimulatedWeather
import com.example.ai.StylistRecommendationState
import com.example.ai.VirtualTryOnState
import com.example.camera.CapturedGarmentPhoto
import com.example.closet.GarmentTagMiniRow
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.WarmAlabaster
import java.io.File

import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.IconButton
import com.example.ai.DailyLookOption
import com.example.ai.DayToNightAlert
import com.example.ai.StyleMood
import com.example.ai.TryOnMode
import com.example.lookbook.LookbookCollection
import com.example.studio.VirtualSelfieAllowance

@Composable
fun StylistScreen(
    editor: @Composable () -> Unit,
    online: Boolean,
    stylistState: OutfitStylistUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    userPortraitPath: String?,
    onSelectWeather: (SimulatedWeather) -> Unit,
    onSyncLiveWeather: () -> Unit,
    onSyncWeatherByCity: (String) -> Unit = {},
    onLocationDenied: (String) -> Unit,
    onSelectCalendarEvent: (SimulatedCalendarEvent) -> Unit,
    onSyncDeviceCalendar: () -> Unit,
    onCalendarDenied: (String) -> Unit,
    onAddCustomEvent: (title: String, time: String, occasion: String, dressCode: String, venue: String) -> Unit,
    onSelectMood: (StyleMood) -> Unit = {},
    onApplyDayToNightTransition: () -> Unit = {},
    onSelectDailyLook: (DailyLookOption) -> Unit = {},
    onSelectTryOnMode: (TryOnMode) -> Unit = {},
    onUpdateCustomNote: (String) -> Unit,
    onToggleAvoidRepeats: (Boolean) -> Unit,
    onCurateOutfit: (requestFreshAlternative: Boolean) -> Unit,
    onPickPortraitUri: (Uri) -> Unit,
    onGenerateTryOn: (selectedGarments: List<CapturedGarmentPhoto>, outfitTitle: String) -> Unit,
    onSaveLookToLookbook: (OutfitRecommendation, String?, LookbookCollection) -> Unit,
    onMarkOutfitWorn: (OutfitRecommendation, String) -> Unit,
    onOpenCamera: () -> Unit,
    virtualSelfieAllowance: VirtualSelfieAllowance = VirtualSelfieAllowance(),
    notificationsActive: Boolean = false,
    onOpenNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val wornConfirmationText = stringResource(R.string.stylist_worn_logged)
    val locationDeniedMsg = stringResource(R.string.stylist_location_denied)
    val calendarDeniedMsg = stringResource(R.string.stylist_calendar_denied)
    var showAddEventDialog by remember { mutableStateOf(false) }
    var showCitySyncDialog by remember { mutableStateOf(false) }
    var pendingSaveLook by remember { mutableStateOf<Pair<OutfitRecommendation, String?>?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onSyncLiveWeather() else onLocationDenied(locationDeniedMsg)
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onSyncDeviceCalendar() else onCalendarDenied(calendarDeniedMsg)
    }

    val cleanWardrobeCount = remember(wardrobe) { wardrobe.count { !it.inLaundry } }
    val laundryCount = remember(wardrobe) { wardrobe.count { it.inLaundry } }
    val taggedCount = remember(wardrobe) { wardrobe.count { it.tags.isNotEmpty() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
        modifier = modifier,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("stylist_scroll_container"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 16.dp,
                bottom = 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Editorial Header + Settings Gear Icon
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stylist_screen_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (stylistState.isUsingLiveContext) "Using your context" else "Weather and occasion presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stylist_notifications_button"),
                        ) {
                            Icon(
                                imageVector = if (notificationsActive) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Outlined.Notifications
                                },
                                contentDescription = stringResource(R.string.notif_open_cd),
                                tint = if (notificationsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stylist_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = stringResource(R.string.settings_open_cd),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            // Day-to-Night Layering Alert Banner
            if (wardrobe.any { !it.inLaundry }) item(key = "editor") { editor() }

            val active = (stylistState.recommendationState as? StylistRecommendationState.Success)?.recommendation
            val garments = stylistState.resolveSelectedGarments(wardrobe.filterNot { it.inLaundry })
            if (active != null && garments.isNotEmpty()) item(key="try_on") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!online) TextButton(onOpenSettings) { Text("Set up Gemini for portrait try-on") }
                    VirtualTryOnStudioCard(userPortraitPath,stylistState.tryOnMode,stylistState.tryOnState,
                        hasRecommendedGarments=online, onSelectTryOnMode=onSelectTryOnMode,
                        onPickPortraitUri=onPickPortraitUri,onGenerateTryOn={onGenerateTryOn(garments,active.outfitTitle)})
                }
            }
            val dayToNightAlert = stylistState.dayToNightAlert.takeIf { stylistState.isUsingLiveContext }
            if (dayToNightAlert != null) {
                item(key = "day_to_night_banner") {
                    DayToNightAlertBanner(
                        alert = dayToNightAlert,
                        isApplied = stylistState.isTransitionApplied,
                        onApply = onApplyDayToNightTransition,
                    )
                }
            }

            // Wardrobe Readiness Pill
            item(key = "wardrobe_readiness") {
                WardrobeSummaryCard(
                    wardrobeCount = wardrobe.size,
                    cleanCount = cleanWardrobeCount,
                    laundryCount = laundryCount,
                    taggedCount = taggedCount,
                    onOpenCamera = onOpenCamera,
                )
            }

            // Today's Mood Selector Bar
            item(key = "mood_selector") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(
                        icon = Icons.Default.Style,
                        title = stringResource(R.string.stylist_mood_section),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StyleMood.entries, key = { it.name }) { mood ->
                            val active = mood == stylistState.selectedMood
                            Surface(
                                onClick = { onSelectMood(mood) },
                                color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                                contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                ),
                                modifier = Modifier.testTag("stylist_mood_${mood.name.lowercase()}"),
                            ) {
                                Text(
                                    text = mood.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Weather & Climate Section (My Location + City Sync + Presets)
            item(key = "weather_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SectionLabel(
                            icon = Icons.Default.Thermostat,
                            title = stringResource(R.string.stylist_weather_section),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        onSyncLiveWeather()
                                    } else {
                                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                },
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("stylist_sync_live_weather_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (stylistState.isSyncingWeather) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.MyLocation,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            if (stylistState.isSyncingWeather) {
                                                R.string.stylist_live_weather_loading
                                            } else {
                                                R.string.stylist_my_location_cta
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            Surface(
                                onClick = { showCitySyncDialog = true },
                                color = EspressoInk,
                                contentColor = ChampagneGold,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("stylist_city_weather_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationCity,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.stylist_live_weather_cta),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (!stylistState.weatherSyncNote.isNullOrBlank()) {
                        Text(
                            text = stylistState.weatherSyncNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(stylistState.weatherPresets, key = { it.id }) { weather ->
                            WeatherPresetCard(
                                weather = weather,
                                selected = weather.id == stylistState.selectedWeather.id,
                                onClick = { onSelectWeather(weather) },
                            )
                        }
                    }
                }
            }

            // Calendar Section (Real Calendar Sync + Custom Event + Presets)
            item(key = "calendar_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SectionLabel(
                            icon = Icons.Default.CalendarMonth,
                            title = stringResource(R.string.stylist_calendar_section),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.READ_CALENDAR,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        onSyncDeviceCalendar()
                                    } else {
                                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                    }
                                },
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("stylist_sync_calendar_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (stylistState.isSyncingCalendar) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            if (stylistState.isSyncingCalendar) {
                                                R.string.stylist_sync_calendar_loading
                                            } else {
                                                R.string.stylist_sync_calendar_cta
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            Surface(
                                onClick = { showAddEventDialog = true },
                                color = EspressoInk,
                                contentColor = ChampagneGold,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("stylist_add_event_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.stylist_add_event_cta),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (!stylistState.calendarSyncNote.isNullOrBlank()) {
                        Text(
                            text = stylistState.calendarSyncNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(stylistState.calendarPresets, key = { it.id }) { event ->
                            CalendarEventCard(
                                event = event,
                                selected = event.id == stylistState.selectedEvent.id,
                                onClick = { onSelectCalendarEvent(event) },
                            )
                        }
                    }
                }
            }

            // Styling Controls (Avoid Repeats + Custom Note + Curate CTA)
            item(key = "controls") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.stylist_avoid_repeats_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = stylistState.avoidRecentlyWorn,
                                onCheckedChange = onToggleAvoidRepeats,
                                modifier = Modifier.testTag("stylist_avoid_repeats_switch"),
                            )
                        }

                        OutlinedTextField(
                            value = stylistState.customStylingNote,
                            onValueChange = onUpdateCustomNote,
                            label = { Text(stringResource(R.string.stylist_custom_note_label)) },
                            placeholder = { Text(stringResource(R.string.stylist_custom_note_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stylist_custom_note_input"),
                        )

                        Button(
                            onClick = { onCurateOutfit(false) },
                            enabled = cleanWardrobeCount > 0 &&
                                stylistState.recommendationState !is StylistRecommendationState.Loading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("stylist_curate_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (online) stringResource(R.string.stylist_generate_cta) else "Next local outfit",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Recommendation Result / Loading / Error Area
            item(key = "recommendation_result") {
                when (val state = stylistState.recommendationState) {
                    StylistRecommendationState.Idle -> Unit

                    StylistRecommendationState.Loading -> {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stylist_loading_card"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                )
                                Text(
                                    text = stringResource(R.string.stylist_loading_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is StylistRecommendationState.Error -> {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stylist_error_card"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onCurateOutfit(false) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("stylist_retry_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.stylist_retry_cta))
                                }
                            }
                        }
                    }

                    is StylistRecommendationState.Success -> {
                        val matchedGarments = remember(state.recommendation, wardrobe) {
                            stylistState.resolveSelectedGarments(wardrobe)
                        }
                        val savedTryOnPath = (stylistState.tryOnState as? VirtualTryOnState.Success)?.savedImagePath
                        RecommendationResultCard(
                            recommendation = state.recommendation,
                            matchedGarments = matchedGarments,
                            dailyLooks = stylistState.dailyLooks,
                            selectedDailyLookId = stylistState.selectedDailyLookId,
                            wardrobe = wardrobe,
                            userPortraitPath = userPortraitPath,
                            tryOnMode = stylistState.tryOnMode,
                            tryOnState = stylistState.tryOnState,
                            virtualSelfieAllowance = virtualSelfieAllowance,
                            wornConfirmation = stylistState.lastWornConfirmation,
                            lookSavedConfirmation = stylistState.lookSavedConfirmation,
                            onSelectDailyLook = onSelectDailyLook,
                            onSelectTryOnMode = onSelectTryOnMode,
                            onPickPortraitUri = onPickPortraitUri,
                            onGenerateTryOn = {
                                onGenerateTryOn(matchedGarments, state.recommendation.outfitTitle)
                            },
                            onSaveLook = {
                                pendingSaveLook = state.recommendation to savedTryOnPath
                            },
                            onMarkWorn = {
                                onMarkOutfitWorn(state.recommendation, wornConfirmationText)
                            },
                            onSuggestNewPair = { onCurateOutfit(true) },
                        )
                    }
                }
            }

            // If idle yet daily looks exist, still show the 4+ Curated Daily Looks browser
            if (stylistState.recommendationState is StylistRecommendationState.Idle && stylistState.dailyLooks.isNotEmpty()) {
                item(key = "daily_looks_idle_browser") {
                    DailyLooksBrowserSection(
                        dailyLooks = stylistState.dailyLooks,
                        selectedLookId = stylistState.selectedDailyLookId,
                        wardrobe = wardrobe,
                        onSelectLook = onSelectDailyLook,
                    )
                }
            }
        }
    }

    if (showAddEventDialog) {
        AddCustomEventDialog(
            onDismiss = { showAddEventDialog = false },
            onSave = { title, time, occasion, dressCode, venue ->
                showAddEventDialog = false
                onAddCustomEvent(title, time, occasion, dressCode, venue)
            },
        )
    }

    if (showCitySyncDialog) {
        CityWeatherSyncDialog(
            onDismiss = { showCitySyncDialog = false },
            onSyncCity = { city ->
                showCitySyncDialog = false
                onSyncWeatherByCity(city)
            },
        )
    }

    val saveCandidate = pendingSaveLook
    if (saveCandidate != null) {
        SaveLookCollectionDialog(
            outfitTitle = saveCandidate.first.outfitTitle,
            onDismiss = { pendingSaveLook = null },
            onSaveToCollection = { collection ->
                pendingSaveLook = null
                onSaveLookToLookbook(saveCandidate.first, saveCandidate.second, collection)
            },
        )
    }
}

@Composable
private fun DayToNightAlertBanner(
    alert: DayToNightAlert,
    isApplied: Boolean,
    onApply: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = EspressoInk),
        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("day_to_night_alert_banner"),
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
                Icon(
                    imageVector = Icons.Default.NightsStay,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = alert.headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
            }
            Text(
                text = alert.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = WarmAlabaster.copy(alpha = 0.9f),
            )
            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChampagneGold,
                    contentColor = EspressoInk,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("apply_transition_look_button"),
            ) {
                Text(
                    text = stringResource(
                        if (isApplied) R.string.stylist_transition_applied_cta else R.string.stylist_apply_transition_cta
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(
    icon: ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun WardrobeSummaryCard(
    wardrobeCount: Int,
    cleanCount: Int,
    laundryCount: Int,
    taggedCount: Int,
    onOpenCamera: () -> Unit,
) {
    Surface(
        color = if (wardrobeCount == 0) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Checkroom,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when (cleanCount) {
                            0 -> stringResource(R.string.stylist_wardrobe_empty_warning)
                            1 -> stringResource(R.string.stylist_wardrobe_summary_one)
                            else -> stringResource(R.string.stylist_wardrobe_summary_many, cleanCount)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (wardrobeCount > 0) {
                        val sub = buildString {
                            append(stringResource(R.string.stylist_tagged_summary, taggedCount, wardrobeCount))
                            if (laundryCount > 0) {
                                append(" · ")
                                append(stringResource(R.string.stylist_laundry_skipped_note, laundryCount))
                            }
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (wardrobeCount == 0) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onOpenCamera,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("stylist_empty_open_camera_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.nav_camera))
                }
            }
        }
    }
}

@Composable
private fun WeatherPresetCard(
    weather: SimulatedWeather,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) EspressoInk else MaterialTheme.colorScheme.surface
    val titleColor = if (selected) WarmAlabaster else MaterialTheme.colorScheme.onSurface
    val accentColor = if (selected) ChampagneGold else MaterialTheme.colorScheme.primary
    val subColor = if (selected) WarmAlabaster.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.75.dp,
            color = if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .width(182.dp)
            .testTag("weather_preset_${weather.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${weather.temperatureCelsius}°C",
                    style = MaterialTheme.typography.headlineMedium,
                    color = accentColor,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (weather.isLive) {
                        Surface(
                            color = ChampagneGold,
                            contentColor = EspressoInk,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.stylist_live_pill),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = if (weather.precipitationChance >= 40) Icons.Default.Cloud else Icons.Default.WbSunny,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = weather.label,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${weather.locationName} • ${weather.condition}",
                style = MaterialTheme.typography.bodyMedium,
                color = subColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Rain ${weather.precipitationChance}% · ${weather.climateZone}",
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CalendarEventCard(
    event: SimulatedCalendarEvent,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) EspressoInk else MaterialTheme.colorScheme.surface
    val titleColor = if (selected) WarmAlabaster else MaterialTheme.colorScheme.onSurface
    val accentColor = if (selected) ChampagneGold else MaterialTheme.colorScheme.primary
    val subColor = if (selected) WarmAlabaster.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.75.dp,
            color = if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .width(216.dp)
            .testTag("calendar_preset_${event.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Event,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = event.occasionType,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                    )
                }
                if (event.isLive) {
                    Surface(
                        color = ChampagneGold,
                        contentColor = EspressoInk,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.stylist_live_pill),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${event.timeWindow} • ${event.dressCode}",
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = event.venueNotes,
                style = MaterialTheme.typography.bodyMedium,
                color = subColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecommendationResultCard(
    recommendation: OutfitRecommendation,
    matchedGarments: List<CapturedGarmentPhoto>,
    dailyLooks: List<DailyLookOption>,
    selectedDailyLookId: String?,
    wardrobe: List<CapturedGarmentPhoto>,
    userPortraitPath: String?,
    tryOnMode: TryOnMode,
    tryOnState: VirtualTryOnState,
    virtualSelfieAllowance: VirtualSelfieAllowance,
    wornConfirmation: String?,
    lookSavedConfirmation: String?,
    onSelectDailyLook: (DailyLookOption) -> Unit,
    onSelectTryOnMode: (TryOnMode) -> Unit,
    onPickPortraitUri: (Uri) -> Unit,
    onGenerateTryOn: () -> Unit,
    onSaveLook: () -> Unit,
    onMarkWorn: () -> Unit,
    onSuggestNewPair: () -> Unit,
) {
    val context = LocalContext.current
    val harmony = remember(matchedGarments) {
        WardrobeStylingEngine.evaluateColorHarmony(matchedGarments)
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stylist_recommendation_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = recommendation.outfitTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = EspressoInk,
                    contentColor = ChampagneGold,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stylist_confidence_badge, recommendation.confidenceScore),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Live Color Harmony Palette Badge & Swatch Dots
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${harmony.score}% · ${harmony.paletteLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        harmony.swatchHexes.forEach { hex ->
                            val swatch = remember(hex) {
                                runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(ChampagneGold)
                            }
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            )
                        }
                    }
                }
            }

            // Rain Gear Layering Pill when weather is rainy/monsoon
            if (!recommendation.rainGearNote.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Umbrella,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = recommendation.rainGearNote,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            if (recommendation.stylingSummary.isNotBlank()) {
                Text(
                    text = recommendation.stylingSummary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (matchedGarments.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.stylist_selected_pieces_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(matchedGarments, key = { it.id }) { garment ->
                        val imageRequest = remember(garment.filePath) {
                            ImageRequest.Builder(context)
                                .data(File(garment.filePath))
                                .crossfade(true)
                                .build()
                        }
                        Box(
                            modifier = Modifier
                                .width(126.dp)
                                .aspectRatio(0.78f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            AsyncImage(
                                model = imageRequest,
                                contentDescription = garment.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, EspressoInk.copy(alpha = 0.88f))
                                        )
                                    ),
                            )
                            if (garment.wearCount > 0) {
                                Surface(
                                    color = EspressoInk.copy(alpha = 0.82f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.closet_previously_worn_badge, garment.wearCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (garment.tags.isNotEmpty()) {
                                    GarmentTagMiniRow(tags = garment.tags, maxVisible = 1)
                                }
                                Text(
                                    text = garment.displayTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarmAlabaster,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (recommendation.weatherAdaptationTip.isNotBlank()) {
                InsightBlock(
                    icon = Icons.Default.Thermostat,
                    label = stringResource(R.string.stylist_weather_tip_label),
                    body = recommendation.weatherAdaptationTip,
                )
            }

            if (recommendation.occasionAlignmentNote.isNotBlank()) {
                InsightBlock(
                    icon = Icons.Default.CalendarMonth,
                    label = stringResource(R.string.stylist_occasion_tip_label),
                    body = recommendation.occasionAlignmentNote,
                )
            }

            if (recommendation.colorHarmonyNote.isNotBlank()) {
                InsightBlock(
                    icon = Icons.Default.Palette,
                    label = stringResource(R.string.stylist_color_tip_label),
                    body = recommendation.colorHarmonyNote,
                )
            }

            if (recommendation.repeatCheckNote.isNotBlank()) {
                InsightBlock(
                    icon = Icons.Default.History,
                    label = stringResource(R.string.stylist_repeat_tip_label),
                    body = recommendation.repeatCheckNote,
                )
            }

            if (recommendation.suggestedAdditions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.stylist_additions_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    recommendation.suggestedAdditions.forEach { addition ->
                        Text(
                            text = "• $addition",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val feedbackText = wornConfirmation ?: lookSavedConfirmation
            if (feedbackText != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = feedbackText,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            if (recommendation.selectedItemIds.isNotEmpty()) {
                OutlinedButton(
                    onClick = onSaveLook,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stylist_save_look_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.stylist_save_look_cta))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onSuggestNewPair,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stylist_new_pair_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.stylist_suggest_new_pair_cta),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (recommendation.selectedItemIds.isNotEmpty()) {
                    Button(
                        onClick = onMarkWorn,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EspressoInk,
                            contentColor = ChampagneGold,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stylist_mark_worn_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.stylist_mark_worn_cta),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 4+ Curated Daily Looks Browser at the bottom of the recommendation card
            if (dailyLooks.isNotEmpty()) {
                DailyLooksBrowserSection(
                    dailyLooks = dailyLooks,
                    selectedLookId = selectedDailyLookId,
                    wardrobe = wardrobe,
                    onSelectLook = onSelectDailyLook,
                )
            }
        }
    }
}

@Composable
private fun DailyLooksBrowserSection(
    dailyLooks: List<DailyLookOption>,
    selectedLookId: String?,
    wardrobe: List<CapturedGarmentPhoto>,
    onSelectLook: (DailyLookOption) -> Unit,
) {
    val wardrobeById = remember(wardrobe) { wardrobe.associateBy { it.id } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.stylist_daily_looks_title, dailyLooks.size),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(dailyLooks, key = { it.id }) { look ->
                val isSelected = look.id == selectedLookId
                val items = remember(look.itemIds, wardrobeById) {
                    look.itemIds.mapNotNull { wardrobeById[it] }
                }
                Surface(
                    onClick = { onSelectLook(look) },
                    color = if (isSelected) EspressoInk else MaterialTheme.colorScheme.background,
                    contentColor = if (isSelected) WarmAlabaster else MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 0.75.dp,
                        if (isSelected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier
                        .width(196.dp)
                        .testTag("daily_look_card_${look.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = look.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${look.matchScore}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) WarmAlabaster else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items.take(3).forEach { garment ->
                                AsyncImage(
                                    model = File(garment.filePath),
                                    contentDescription = garment.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            look.harmony.swatchHexes.take(4).forEach { hex ->
                                val c = remember(hex) {
                                    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(ChampagneGold)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(c),
                                )
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = look.harmony.paletteLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) WarmAlabaster.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightBlock(
    icon: ImageVector,
    label: String,
    body: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
