package com.example.calendar

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.camera.CapturedGarmentPhoto
import com.example.lookbook.LookbookUiState
import com.example.lookbook.PlannedCalendarOutfit
import com.example.lookbook.SavedOutfitLook
import com.example.lookbook.WearLogEntry
import com.example.notifications.NotificationPreferences
import com.example.stylist.WardrobeStylingEngine
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.SageAccent
import com.example.ui.theme.TerracottaPrimary
import com.example.ui.theme.WarmAlabaster
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun OutfitCalendarScreen(
    uiState: LookbookUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    onSelectDate: (String) -> Unit,
    onPlanOutfitForDate: (dateKey: String, title: String, garmentIds: List<String>, occasionNote: String) -> Unit,
    onLogOutfitWornForDate: (dateKey: String, title: String, garmentIds: List<String>, occasionNote: String, removeMatchingPlan: Boolean) -> Unit = { _, _, _, _, _ -> },
    onAttachMirrorSelfie: (entryId: String, uri: Uri) -> Unit = { _, _ -> },
    onDeletePlannedOutfit: (String) -> Unit,
    onSuggestVariedOutfit: (dateKey: String, occasionNote: String) -> Unit,
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    resolvedTransitionTimeLabel: String? = null,
    onOpenNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val todayCal = remember { Calendar.getInstance() }
    var displayedYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var showPlanDialog by remember { mutableStateOf(false) }
    var occasionQuickInput by remember { mutableStateOf("") }
    var pendingMirrorSelfieEntryId by remember { mutableStateOf<String?>(null) }

    val mirrorSelfiePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        val targetId = pendingMirrorSelfieEntryId
        pendingMirrorSelfieEntryId = null
        if (uri != null && targetId != null) {
            onAttachMirrorSelfie(targetId, uri)
        }
    }

    val wardrobeById = remember(wardrobe) { wardrobe.associateBy { it.id } }
    val todayKey = remember { WardrobeStylingEngine.todayDateKey() }

    val wornByDate = remember(uiState.wearHistory) {
        uiState.wearHistory.groupBy { WardrobeStylingEngine.dateKeyFromMillis(it.wornAtMillis) }
    }
    val plannedByDate = remember(uiState.plannedOutfits) {
        uiState.plannedOutfits.associateBy { it.dateKey }
    }

    val selectedDateKey = uiState.selectedCalendarDateKey
    val selectedWornEntries = wornByDate[selectedDateKey].orEmpty()
    val selectedPlanned = plannedByDate[selectedDateKey]

    val monthTitle = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    val monthCells = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sun
        val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        buildList<Int?> {
            repeat(firstDayOfWeek) { add(null) }
            for (d in 1..maxDays) add(d)
            while (size % 7 != 0) add(null)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
        modifier = modifier,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("outfit_calendar_screen"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item(key = "calendar_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calendar_screen_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.calendar_screen_subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val alertsActive = notificationPrefs.dailyReminderEnabled || notificationPrefs.dayToNightAlertsEnabled
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("calendar_notifications_button"),
                        ) {
                            Icon(
                                imageVector = if (alertsActive) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Outlined.Notifications
                                },
                                contentDescription = stringResource(R.string.notif_open_cd),
                                tint = if (alertsActive) TerracottaPrimary else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("calendar_settings_button"),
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

            // Daily Reminder & Day-to-Night Alerts Quick Status Card
            item(key = "calendar_reminder_banner") {
                val reminderActive = notificationPrefs.dailyReminderEnabled
                Surface(
                    onClick = onOpenNotifications,
                    color = if (reminderActive) EspressoInk else MaterialTheme.colorScheme.surface,
                    contentColor = if (reminderActive) WarmAlabaster else MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        1.dp,
                        if (reminderActive) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_reminder_status_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (reminderActive) {
                                Icons.Default.NotificationsActive
                            } else {
                                Icons.Outlined.Notifications
                            },
                            contentDescription = null,
                            tint = if (reminderActive) ChampagneGold else TerracottaPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (reminderActive) {
                                    stringResource(R.string.calendar_reminder_card_active, notificationPrefs.formattedTime)
                                } else {
                                    stringResource(R.string.calendar_reminder_card_inactive)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (reminderActive) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (notificationPrefs.dayToNightAlertsEnabled) {
                                    stringResource(
                                        R.string.calendar_reminder_d2n_scheduled,
                                        resolvedTransitionTimeLabel ?: notificationPrefs.formattedTransitionTime,
                                    )
                                } else {
                                    stringResource(R.string.calendar_reminder_d2n_off)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (reminderActive) {
                                    WarmAlabaster.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Surface(
                            color = if (reminderActive) ChampagneGold else EspressoInk,
                            contentColor = if (reminderActive) EspressoInk else ChampagneGold,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.calendar_reminder_configure_cta),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Visual Monthly Calendar Grid Card
            item(key = "calendar_month_card") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Month Navigation Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = {
                                    if (displayedMonth == 0) {
                                        displayedMonth = 11
                                        displayedYear -= 1
                                    } else {
                                        displayedMonth -= 1
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("calendar_prev_month"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous month",
                                )
                            }
                            Text(
                                text = monthTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            IconButton(
                                onClick = {
                                    if (displayedMonth == 11) {
                                        displayedMonth = 0
                                        displayedYear += 1
                                    } else {
                                        displayedMonth += 1
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("calendar_next_month"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next month",
                                )
                            }
                        }

                        // Weekday labels
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEach { dayLetter ->
                                Text(
                                    text = dayLetter,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // Weeks grid
                        monthCells.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                week.forEach { dayNum ->
                                    if (dayNum == null) {
                                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val dateKey = WardrobeStylingEngine.formatDateKey(displayedYear, displayedMonth, dayNum)
                                        val isSelected = dateKey == selectedDateKey
                                        val isToday = dateKey == todayKey
                                        val dayWorn = wornByDate[dateKey].orEmpty()
                                        val dayPlanned = plannedByDate[dateKey]
                                        val hasWorn = dayWorn.isNotEmpty()
                                        val hasPlanned = dayPlanned != null
                                        val previewGarment = (dayWorn.firstOrNull()?.garmentIds
                                            ?: dayPlanned?.garmentIds)
                                            ?.firstNotNullOfOrNull { wardrobeById[it] }

                                        Surface(
                                            onClick = { onSelectDate(dateKey) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = when {
                                                isSelected -> EspressoInk
                                                isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                else -> MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
                                            },
                                            border = if (isSelected) {
                                                BorderStroke(1.25.dp, ChampagneGold)
                                            } else if (isToday) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                            } else {
                                                null
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(0.92f)
                                                .testTag("calendar_day_$dateKey"),
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) WarmAlabaster else MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (previewGarment != null) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Box(contentAlignment = Alignment.BottomEnd) {
                                                        AsyncImage(
                                                            model = File(previewGarment.filePath),
                                                            contentDescription = previewGarment.displayTitle,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .clip(CircleShape),
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    if (hasWorn) ChampagneGold else TerracottaPrimary
                                                                ),
                                                        )
                                                    }
                                                } else if (hasWorn || hasPlanned) {
                                                    Spacer(modifier = Modifier.height(3.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                        if (hasWorn) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(6.dp)
                                                                    .clip(CircleShape)
                                                                    .background(ChampagneGold),
                                                            )
                                                        }
                                                        if (hasPlanned) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(6.dp)
                                                                    .clip(CircleShape)
                                                                    .background(TerracottaPrimary),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Legend + Monthly Variety Metric
                        val monthPrefix = remember(displayedYear, displayedMonth) {
                            String.format(Locale.US, "%04d-%02d-", displayedYear, displayedMonth + 1)
                        }
                        val monthWornList = remember(wornByDate, monthPrefix) {
                            wornByDate.filterKeys { it.startsWith(monthPrefix) }.values.flatten()
                        }
                        val monthPlannedList = remember(plannedByDate, monthPrefix) {
                            plannedByDate.filterKeys { it.startsWith(monthPrefix) }.values.toList()
                        }
                        val monthVarietyPercent = remember(monthWornList, monthPlannedList) {
                            val allIds = monthWornList.flatMap { it.garmentIds } + monthPlannedList.flatMap { it.garmentIds }
                            if (allIds.isEmpty()) 100 else ((allIds.distinct().size * 100) / allIds.size).coerceIn(0, 100)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(ChampagneGold))
                                    Text(
                                        text = stringResource(R.string.calendar_legend_worn),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(TerracottaPrimary))
                                    Text(
                                        text = stringResource(R.string.calendar_legend_planned),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.calendar_month_summary,
                                    monthWornList.size,
                                    monthPlannedList.size,
                                    monthVarietyPercent,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = SageAccent,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Selected Date Action Card
            item(key = "selected_date_actions") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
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
                            Column {
                                Text(
                                    text = stringResource(R.string.calendar_selected_date_title, selectedDateKey),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.calendar_variety_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = occasionQuickInput,
                            onValueChange = { occasionQuickInput = it },
                            label = { Text(stringResource(R.string.calendar_occasion_label)) },
                            placeholder = { Text(stringResource(R.string.calendar_occasion_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (!uiState.futurePlanError.isNullOrBlank()) {
                            Text(
                                text = uiState.futurePlanError,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { onSuggestVariedOutfit(selectedDateKey, occasionQuickInput) },
                                enabled = !uiState.isGeneratingFuturePlan && wardrobe.any { !it.inLaundry },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EspressoInk,
                                    contentColor = ChampagneGold,
                                ),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("calendar_ai_suggest_button"),
                            ) {
                                if (uiState.isGeneratingFuturePlan) {
                                    CircularProgressIndicator(
                                        color = ChampagneGold,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.calendar_ai_suggest_cta),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = { showPlanDialog = true },
                                enabled = wardrobe.isNotEmpty(),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("calendar_pick_outfit_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.calendar_pick_outfit_cta),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (selectedPlanned != null) {
                            PlannedOutfitSummaryCard(
                                plan = selectedPlanned,
                                wardrobeById = wardrobeById,
                                onLogAsWorn = {
                                    onLogOutfitWornForDate(
                                        selectedPlanned.dateKey,
                                        selectedPlanned.outfitTitle,
                                        selectedPlanned.garmentIds,
                                        selectedPlanned.occasionNote,
                                        true,
                                    )
                                },
                                onDelete = { onDeletePlannedOutfit(selectedPlanned.id) },
                            )
                        }

                        if (selectedWornEntries.isNotEmpty()) {
                            selectedWornEntries.forEach { entry ->
                                WornDateSummaryCard(
                                    entry = entry,
                                    wardrobeById = wardrobeById,
                                    onAddOrUpdateMirrorSelfie = {
                                        pendingMirrorSelfieEntryId = entry.id
                                        mirrorSelfiePickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                )
                            }
                        }

                        if (selectedPlanned == null && selectedWornEntries.isEmpty()) {
                            Text(
                                text = stringResource(R.string.calendar_date_empty_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Upcoming Planned Outfits List
            if (uiState.plannedOutfits.isNotEmpty()) {
                item(key = "upcoming_header") {
                    Text(
                        text = stringResource(R.string.calendar_upcoming_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                items(uiState.plannedOutfits, key = { it.id }) { plan ->
                    PlannedOutfitSummaryCard(
                        plan = plan,
                        wardrobeById = wardrobeById,
                        onLogAsWorn = {
                            onLogOutfitWornForDate(
                                plan.dateKey,
                                plan.outfitTitle,
                                plan.garmentIds,
                                plan.occasionNote,
                                true,
                            )
                        },
                        onDelete = { onDeletePlannedOutfit(plan.id) },
                        onClick = { onSelectDate(plan.dateKey) },
                    )
                }
            }
        }
    }

    if (showPlanDialog) {
        ManualPlanOutfitDialog(
            dateKey = selectedDateKey,
            isPastOrToday = selectedDateKey <= todayKey,
            defaultOccasion = occasionQuickInput,
            savedLooks = uiState.savedLooks,
            wardrobe = wardrobe.filterNot { it.inLaundry },
            wearHistory = uiState.wearHistory,
            plannedOutfits = uiState.plannedOutfits,
            onDismiss = { showPlanDialog = false },
            onConfirmPlan = { title, ids, occasion ->
                showPlanDialog = false
                onPlanOutfitForDate(selectedDateKey, title, ids, occasion)
            },
            onConfirmLogWorn = { title, ids, occasion ->
                showPlanDialog = false
                onLogOutfitWornForDate(selectedDateKey, title, ids, occasion, false)
            },
        )
    }
}

@Composable
private fun PlannedOutfitSummaryCard(
    plan: PlannedCalendarOutfit,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onLogAsWorn: () -> Unit,
    onDelete: () -> Unit,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val garments = remember(plan.garmentIds, wardrobeById) {
        plan.garmentIds.mapNotNull { wardrobeById[it] }
    }
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (plan.hasOverlapWarning) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else TerracottaPrimary.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${plan.dateKey} · ${plan.outfitTitle}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (plan.occasionNote.isNotBlank()) {
                        Text(
                            text = plan.occasionNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        onClick = onLogAsWorn,
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("calendar_log_worn_${plan.dateKey}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.calendar_log_worn_cta),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove planned outfit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (plan.varietyNote.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (plan.hasOverlapWarning) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (plan.hasOverlapWarning) MaterialTheme.colorScheme.error else SageAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = plan.varietyNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plan.hasOverlapWarning) MaterialTheme.colorScheme.error else SageAccent,
                    )
                }
            }

            if (garments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(garments, key = { it.id }) { item ->
                        val req = remember(item.filePath) {
                            ImageRequest.Builder(context).data(File(item.filePath)).crossfade(true).build()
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
private fun WornDateSummaryCard(
    entry: WearLogEntry,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onAddOrUpdateMirrorSelfie: () -> Unit,
) {
    val context = LocalContext.current
    val garments = remember(entry.garmentIds, wardrobeById) {
        entry.garmentIds.mapNotNull { wardrobeById[it] }
    }
    val hasMirrorSelfie = !entry.mirrorSelfiePath.isNullOrBlank() && File(entry.mirrorSelfiePath).exists()

    Surface(
        color = EspressoInk,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Worn: ${entry.outfitTitle}",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entry.occasionLabel} · ${entry.weatherSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmAlabaster.copy(alpha = 0.8f),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onAddOrUpdateMirrorSelfie,
                    color = ChampagneGold.copy(alpha = 0.18f),
                    contentColor = ChampagneGold,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("calendar_mirror_selfie_${entry.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraFront,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(
                                if (hasMirrorSelfie) R.string.calendar_update_mirror_selfie_cta
                                else R.string.calendar_add_mirror_selfie_cta
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            if (hasMirrorSelfie) {
                val selfieFile = File(entry.mirrorSelfiePath.orEmpty())
                val selfieReq = remember(entry.mirrorSelfiePath, selfieFile.lastModified()) {
                    ImageRequest.Builder(context)
                        .data(selfieFile)
                        .crossfade(true)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp)),
                ) {
                    AsyncImage(
                        model = selfieReq,
                        contentDescription = stringResource(R.string.selfies_mirror_tag),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        color = EspressoInk.copy(alpha = 0.84f),
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.selfies_mirror_tag),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (garments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(garments, key = { it.id }) { item ->
                        val req = remember(item.filePath) {
                            ImageRequest.Builder(context).data(File(item.filePath)).crossfade(true).build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualPlanOutfitDialog(
    dateKey: String,
    isPastOrToday: Boolean,
    defaultOccasion: String,
    savedLooks: List<SavedOutfitLook>,
    wardrobe: List<CapturedGarmentPhoto>,
    wearHistory: List<WearLogEntry>,
    plannedOutfits: List<PlannedCalendarOutfit>,
    onDismiss: () -> Unit,
    onConfirmPlan: (title: String, garmentIds: List<String>, occasion: String) -> Unit,
    onConfirmLogWorn: (title: String, garmentIds: List<String>, occasion: String) -> Unit,
) {
    var logAsWornMode by remember(dateKey) { mutableStateOf(isPastOrToday) }
    var title by remember(dateKey) {
        mutableStateOf(if (isPastOrToday) "Daily Look" else "Planned Look")
    }
    var occasion by remember { mutableStateOf(defaultOccasion) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    val liveVarietyCheck = remember(dateKey, selectedIds, wearHistory, plannedOutfits) {
        WardrobeStylingEngine.checkCalendarVariety(
            targetDateKey = dateKey,
            candidateGarmentIds = selectedIds.toList(),
            wearHistory = wearHistory,
            plannedOutfits = plannedOutfits,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${if (logAsWornMode) "Log Outfit" else "Plan Outfit"} · $dateKey",
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Mode switcher: Plan Date vs Log as Worn
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { logAsWornMode = false },
                        color = if (!logAsWornMode) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (!logAsWornMode) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calendar_dialog_mode_plan"),
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_mode_plan),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    Surface(
                        onClick = { logAsWornMode = true },
                        color = if (logAsWornMode) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (logAsWornMode) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calendar_dialog_mode_worn"),
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_mode_log_worn),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Outfit title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = occasion,
                    onValueChange = { occasion = it },
                    label = { Text("Occasion / Note") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Live Variety Check against Past Wear History & Adjacent Plans
                if (selectedIds.isNotEmpty()) {
                    Surface(
                        color = if (liveVarietyCheck.isVaried) {
                            SageAccent.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (liveVarietyCheck.isVaried) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (liveVarietyCheck.isVaried) SageAccent else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = liveVarietyCheck.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (liveVarietyCheck.isVaried) SageAccent else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (savedLooks.isNotEmpty()) {
                    Text(
                        text = "Quick-pick from Saved Lookbooks",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(savedLooks, key = { it.id }) { look ->
                            Surface(
                                onClick = {
                                    title = look.title
                                    selectedIds = look.garmentIds.toSet()
                                    if (occasion.isBlank()) occasion = look.occasionLabel
                                },
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = look.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Select pieces (${selectedIds.size} chosen)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(wardrobe, key = { it.id }) { item ->
                        val picked = item.id in selectedIds
                        val isRepeatedNearby = item.id in liveVarietyCheck.repeatedGarmentIds
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    selectedIds = if (picked) selectedIds - item.id else selectedIds + item.id
                                },
                        ) {
                            AsyncImage(
                                model = File(item.filePath),
                                contentDescription = item.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (picked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(EspressoInk.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isRepeatedNearby) Icons.Default.WarningAmber else Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (isRepeatedNearby) TerracottaPrimary else ChampagneGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (logAsWornMode) {
                        onConfirmLogWorn(title, selectedIds.toList(), occasion)
                    } else {
                        onConfirmPlan(title, selectedIds.toList(), occasion)
                    }
                },
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
            ) {
                Text(
                    text = stringResource(
                        if (logAsWornMode) R.string.calendar_save_worn_cta else R.string.calendar_save_plan_cta
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.stylist_event_cancel_cta))
            }
        },
    )
}
