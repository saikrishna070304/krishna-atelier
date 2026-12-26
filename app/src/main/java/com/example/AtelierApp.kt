package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.GeminiSettingsDialog
import com.example.ai.shotFor
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.delay
import com.example.ai.GeminiSettingsStore
import com.example.ai.OutfitStylistViewModel
import com.example.calendar.OutfitCalendarScreen
import com.example.camera.ClothingCameraScreen
import com.example.camera.ClothingCameraViewModel
import com.example.camera.GarmentReviewOverlay
import com.example.chat.FloatingGeminiChatOverlay
import com.example.chat.StylistChatViewModel
import com.example.closet.ClosetDisplaySettingsDialog
import com.example.closet.ClosetDisplaySettingsStore
import com.example.closet.ClosetGridScreen
import com.example.lookbook.LookbookScreen
import com.example.lookbook.LookbookViewModel
import com.example.notifications.AtelierNotificationHelper
import com.example.notifications.NotificationPreferencesDialog
import com.example.notifications.NotificationPreferencesStore
import com.example.notifications.OutfitReminderScheduler
import com.example.packing.PackingPlannerViewModel
import com.example.studio.StudioHubViewModel
import com.example.stylist.StylistScreen
import com.example.stylist.WardrobeStylingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import java.util.Calendar
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp

enum class AtelierDestination {
    HOME, SCAN,
    CLOSET,
    STYLIST,
    PLANNER,
    CALENDAR,
    CAMERA,
}

@Composable
fun AtelierApp(
    notificationTargetDestination: String? = null,
    notificationApplyTransition: Boolean = false,
    notificationNonce: Int = 0,
    closetViewModel: ClothingCameraViewModel = viewModel(factory = ClothingCameraViewModel.Factory),
    stylistViewModel: OutfitStylistViewModel = viewModel(factory = OutfitStylistViewModel.Factory),
    lookbookViewModel: LookbookViewModel = viewModel(factory = LookbookViewModel.Factory),
    packingViewModel: PackingPlannerViewModel = viewModel(factory = PackingPlannerViewModel.Factory),
    chatViewModel: StylistChatViewModel = viewModel(factory = StylistChatViewModel.Factory),
    studioHubViewModel: StudioHubViewModel = viewModel(factory = StudioHubViewModel.Factory),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settingsStore = remember(context) { GeminiSettingsStore(context.applicationContext) }
    val notificationPrefsStore = remember(context) { NotificationPreferencesStore(context.applicationContext) }
    val displaySettingsStore = remember(context) { ClosetDisplaySettingsStore(context.applicationContext) }

    val closetState by closetViewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(closetState.savedPhotos){
        if(!DeviceLink.owner(context) && RelaySync.enabled(context)){
            kotlinx.coroutines.delay(4000)
            RelaySync.runOnce(context.applicationContext)
        }
    }
    val stylistState by stylistViewModel.uiState.collectAsStateWithLifecycle()
    val lookbookState by lookbookViewModel.uiState.collectAsStateWithLifecycle()
    val packingState by packingViewModel.uiState.collectAsStateWithLifecycle()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val studioState by studioHubViewModel.uiState.collectAsStateWithLifecycle()
    val notificationPrefs by notificationPrefsStore.preferences.collectAsStateWithLifecycle()
    val displaySettings by displaySettingsStore.settings.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(AtelierDestination.HOME) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showNotificationsDialog by rememberSaveable { mutableStateOf(false) }
    var showDisplaySettingsDialog by rememberSaveable { mutableStateOf(false) }
    var hasSavedKey by remember { mutableStateOf(settingsStore.hasApiKey()) }

    val importErrorText = stringResource(R.string.camera_import_error)
    val savedToastText = stringResource(R.string.camera_saved_toast)
    val lookSavedToastText = stringResource(R.string.stylist_look_saved_toast)
    val washAllDoneText = stringResource(R.string.closet_wash_all_done)
    var canvas by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    val openPrivacy = { closetViewModel.refreshSavedPhotos(); privacy = true }
    BackHandler(enabled = currentDestination != AtelierDestination.HOME && currentDestination != AtelierDestination.CAMERA) {
        currentDestination = if (currentDestination == AtelierDestination.CALENDAR) AtelierDestination.PLANNER else AtelierDestination.HOME
    }
    if (privacy) PrivacyPanel(closetState, closetViewModel, lookbookViewModel, packingViewModel) { privacy = false }

    val plannedUpcomingIds = remember(lookbookState.plannedOutfits) {
        lookbookState.plannedOutfits.filter { it.dateKey >= WardrobeStylingEngine.todayDateKey() }.flatMap { it.garmentIds }.toSet()
    }

    // Handle deep links when tapping a Daily Outfit Reminder or Day-to-Night Transition notification
    LaunchedEffect(notificationNonce) {
        if (notificationNonce > 0) {
            when (notificationTargetDestination) {
                "HOME" -> currentDestination = AtelierDestination.HOME
                AtelierNotificationHelper.DEST_CALENDAR -> {
                    currentDestination = AtelierDestination.CALENDAR
                }
                AtelierNotificationHelper.DEST_STYLIST -> {
                    currentDestination = AtelierDestination.STYLIST
                    if (notificationApplyTransition && closetState.savedPhotos.isNotEmpty()) {
                        stylistViewModel.applyDayToNightTransition(closetState.savedPhotos)
                    }
                }
            }
        }
    }

    val resolvedTransitionTimeLabel = remember(notificationPrefs, stylistState.calendarPresets) {
        val (h, m) = OutfitReminderScheduler.resolveTransitionTriggerTime(
            defaultHour = notificationPrefs.transitionHour,
            defaultMinute = notificationPrefs.transitionMinute,
            calendarEvents = stylistState.calendarPresets,
        )
        com.example.notifications.NotificationPreferences.formatTimeLabel(h, m)
    }

    // Keep daily outfit reminder & calendar-driven Day-to-Night alert alarms synchronized
    LaunchedEffect(notificationPrefs, stylistState.calendarPresets) {
        OutfitReminderScheduler.syncSchedule(
            context = context.applicationContext,
            prefs = notificationPrefs,
            calendarEvents = stylistState.calendarPresets,
        )
    }

    // Sync Day-to-Night alert context for scheduled notifications & fire immediate alert when newly detected
    LaunchedEffect(stylistState.dayToNightAlert, notificationPrefs.dayToNightAlertsEnabled) {
        AtelierNotificationHelper.syncAndMaybeNotifyDayToNight(
            context = context.applicationContext,
            alert = stylistState.dayToNightAlert,
            prefsStore = notificationPrefsStore,
        )
    }

    LaunchedEffect(closetState.savedPhotos, plannedUpcomingIds, lookbookState.savedLooks) {
        stylistViewModel.wardrobeChanged(closetState.savedPhotos, plannedUpcomingIds, lookbookState.savedLooks)
    }

    LaunchedEffect(stylistState.recommendationState,stylistState.selectedWeather,closetState.savedPhotos) {
        withContext(Dispatchers.IO) { DailyWidget.capture(context,stylistState.resolveSelectedGarments(closetState.cleanPhotos),stylistState.selectedWeather) }
    }
    val runPendingVisionScan: (com.example.camera.CapturedGarmentPhoto) -> Unit = { pendingPhoto ->
        closetViewModel.setPendingVisionScanning(true)
        stylistViewModel.analyzeGarmentPhoto(
            photo = pendingPhoto,
            onMetadataExtracted = { _, metadata ->
                if (closetViewModel.uiState.value.pendingReviewPhoto?.id == pendingPhoto.id) closetViewModel.applyPendingVisionMetadata(metadata)
            },
            onError = { errorMsg ->
                if (closetViewModel.uiState.value.pendingReviewPhoto?.id == pendingPhoto.id) closetViewModel.setPendingVisionScanning(false, errorMsg)
            },
        )
    }

    val boardItems = stylistState.resolveSelectedGarments(closetState.cleanPhotos)
    var automatic by remember { mutableStateOf(context.privatePrefs.getBoolean("dailyPortraits",false) && hasSavedKey) }
    var local40 by remember {mutableStateOf(!automatic && context.privatePrefs.getBoolean("local40",false))}
    var dressing by rememberSaveable {
        mutableStateOf(notificationNonce==0 && !automatic && !local40 && !context.privatePrefs.getBoolean("introSeen5",false))
    }
    val portraits=stylistViewModel.portraits
    fun enablePortraits(value:Boolean) {
        automatic=value
        local40=false
        WarmLooks.cancel(context)
        context.privatePrefs.edit().putBoolean("local40",false).apply()
        context.privatePrefs.edit().putBoolean("dailyPortraits",value).apply()
        portraits.clear()
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var day by remember { mutableStateOf(WardrobeStylingEngine.todayDateKey()) }
    LaunchedEffect(lifecycle) {
        while(lifecycle==Lifecycle.State.RESUMED) {
            day=WardrobeStylingEngine.todayDateKey()
            delay(60000)
        }
    }
    val showingLook=currentDestination==AtelierDestination.HOME || currentDestination==AtelierDestination.STYLIST
    val request=if((local40 || (automatic && hasSavedKey)) && showingLook && !closetState.importingPortrait)
        shotFor(day,closetState.userPortraitPath,boardItems,portraits.revision)?.copy(local=local40) else null
    val visible=lifecycle==Lifecycle.State.RESUMED && !privacy && !showSettingsDialog && !dressing && canvas==null
    LaunchedEffect(request,visible) {
        if(visible && request!=null) {
            delay(380)
            if(!local40) stylistViewModel.showDaily(request,boardItems)
            else {
                portraits.show(request) {
                    try { Adaptive.render(context,request.source,boardItems) }
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:IllegalStateException){throw e}
                    catch(_:OutOfMemoryError){error("Low memory. Pause local previews in Portraits.")}
                    catch(_:Exception){error("Local preview failed. Try Compact or pause in Portraits.")}
                }
                if(portraits.frame?.photo!=null) {
                    val clean=closetState.cleanPhotos.associateBy{it.id}
                    val looks=stylistState.dailyLooks
                    val at=looks.indexOfFirst{it.itemIds.toSet()==boardItems.map{g->g.id}.toSet()}
                    val next=(1..minOf(2,looks.size)).map{looks[(at+it)%looks.size].itemIds.mapNotNull(clean::get)}
                        .filter{it.isNotEmpty() && it.toSet()!=boardItems.toSet()}
                    WarmLooks.queue(context,request.source,next)
                }
            }
        }
    }
    val daily=request?.let { shot -> portraits.frame?.takeIf { it.shot==shot } ?: com.example.ai.DailyFrame(shot) }
    if(dressing) {
        DressMe(closetState,boardItems,automatic,hasSavedKey,local40,{on->
            enablePortraits(false)
            local40=on
            context.privatePrefs.edit().putBoolean("local40",on).apply()
            if(on){
                context.privatePrefs.edit().putBoolean("introSeen5",true).apply()
                dressing=false
            }
        },
            { key -> settingsStore.saveApiKey(key).also { if(it) hasSavedKey=true } },
            { uri ->
                enablePortraits(false)
                stylistViewModel.setTryOnMode(com.example.ai.TryOnMode.USER_PHOTO)
                closetViewModel.importUserPortrait(uri,importErrorText)
            },::enablePortraits,{
                context.privatePrefs.edit().putBoolean("introSeen5",true).apply()
                dressing=false
            })
        return
    }
    if(canvas!=null && boardItems.isNotEmpty()) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            BoardScreen(boardItems,canvas==true) {canvas=null}
        }
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        when (currentDestination) {
            AtelierDestination.CAMERA -> {
                com.example.ui.theme.AtelierTheme(darkTheme=true) { ClothingCameraScreen(
                    viewModel = closetViewModel,
                    onNavigateToCloset = { currentDestination = AtelierDestination.CLOSET },
                    onGeminiVisionScanPending = if (hasSavedKey) runPendingVisionScan else null,
                ) }
            }

            AtelierDestination.HOME, AtelierDestination.SCAN,
            AtelierDestination.CLOSET,
            AtelierDestination.STYLIST,
            AtelierDestination.PLANNER,
            AtelierDestination.CALENDAR,
            -> {
                val tabs = listOf(AtelierDestination.HOME, AtelierDestination.CLOSET, AtelierDestination.SCAN,
                    AtelierDestination.STYLIST, AtelierDestination.PLANNER)
                val names = listOf("Home","Closet","Scan","Studio","Planner")
                val icons = listOf(Icons.Filled.Home,Icons.Filled.Checkroom,Icons.Filled.AddAPhoto,
                    Icons.Filled.AutoAwesome,Icons.Filled.CalendarMonth)
                val active = if (currentDestination == AtelierDestination.CALENDAR) AtelierDestination.PLANNER else currentDestination
                val navBar: @Composable () -> Unit = {
                    if (!isExpanded) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        (if(context.privatePrefs.getBoolean("swap512",false))listOf(0,3,2,1,4) else listOf(0,1,2,3,4)).forEach { i ->
                            val tab=tabs[i]
                            NavigationBarItem(alwaysShowLabel = !context.privatePrefs.getBoolean("compact511",false),selected = active == tab, onClick = { currentDestination = tab },
                                icon = { Icon(icons[i],null,tint = if (i == 2 || tab == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                                label = { Text(names[i],fontSize = 11.sp,maxLines=1) },
                                modifier = Modifier.testTag("nav_bar_${tab.name.lowercase()}"))
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isExpanded) NavigationRail(Modifier.statusBarsPadding().navigationBarsPadding()) {
                            (if(context.privatePrefs.getBoolean("swap512",false))listOf(0,3,2,1,4) else listOf(0,1,2,3,4)).forEach { i ->
                            val tab=tabs[i]
                                NavigationRailItem(selected = active == tab, onClick = { currentDestination = tab },
                                    icon = { Icon(icons[i],null) }, label = { Text(names[i]) },
                                    modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            if (active == AtelierDestination.PLANNER) Row(Modifier.fillMaxWidth().statusBarsPadding(),
                                horizontalArrangement = Arrangement.Center) {
                                listOf(AtelierDestination.PLANNER,AtelierDestination.CALENDAR).forEach { tab ->
                                    FilterChip(selected=tab == currentDestination,onClick={currentDestination=tab},
                                        label={Text(if (tab == AtelierDestination.CALENDAR) "Calendar" else "Plans & looks")},
                                        modifier=Modifier.padding(horizontal=6.dp).testTag("plan_${tab.name.lowercase()}"))
                                }
                            }
                            val fade = remember { androidx.compose.animation.core.Animatable(1f) }
                            LaunchedEffect(currentDestination) {
                                fade.snapTo(.70f)
                                fade.animateTo(1f, androidx.compose.animation.core.tween(200))
                            }
                            Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = fade.value }) {
                            when (currentDestination) {
                                AtelierDestination.HOME, AtelierDestination.SCAN -> {
                                    Today(currentDestination == AtelierDestination.SCAN, closetState, stylistState, lookbookState,
                                        closetViewModel, stylistViewModel, lookbookViewModel, openPrivacy, daily, { dressing=true },
                                        { currentDestination = it }, navBar)
                                }
                                AtelierDestination.CLOSET -> {
                                    ClosetGridScreen(
                                        uiState = closetState,
                                        analysisState = stylistState.analysisState,
                                        displaySettings = displaySettings,
                                        onOpenDisplaySettings = { showDisplaySettingsDialog = true },
                                        onOpenCamera = { currentDestination = AtelierDestination.CAMERA },
                                        onImportPhotoUri = { uri ->
                                            closetViewModel.importBatch(uri, importErrorText)
                                        },
                                        onSearch = closetViewModel::searchCloset,
                                        onSelectFilterCategory = closetViewModel::setFilterCategory,
                                        onSelectFilterTag = closetViewModel::setFilterTag,
                                        onToggleHideLaundry = closetViewModel::toggleHideLaundry,
                                        onToggleAutoLaundryWorn = closetViewModel::setAutoLaundryWorn,
                                        onWashAllLaundry = {
                                            closetViewModel.washAllLaundry(washAllDoneText)
                                        },
                                        onPrivacy = openPrivacy,
                                        onStyleToday = {
                                            stylistViewModel.styleSpecificGarmentToday(it,closetState.cleanPhotos)
                                            currentDestination=AtelierDestination.STYLIST
                                        },
                                        onOpenSettings = { showSettingsDialog = true },
                                        onClearAllFilters = closetViewModel::clearAllFilters,
                                        onToggleSortOrder = closetViewModel::toggleSortOrder,
                                        onToggleBatchMode = closetViewModel::toggleBatchMode,
                                        onToggleBatchSelection = closetViewModel::toggleBatchSelection,
                                        onSelectAllForBatch = closetViewModel::selectAllFilteredForBatch,
                                        onBatchAddTag = { rawTag ->
                                            closetViewModel.batchAddTagToSelected(rawTag) { tag, count ->
                                                context.getString(R.string.closet_batch_tag_applied, tag, count)
                                            }
                                        },
                                        onBatchSetLaundry = closetViewModel::batchSetLaundryForSelected,
                                        onInspectPhoto = { photo ->
                                            stylistViewModel.clearAnalysisState()
                                            closetViewModel.inspectPhoto(photo)
                                        },
                                        onUpdatePhotoCategory = closetViewModel::updateSavedPhotoCategory,
                                        onUpdatePhotoPricingAndRainGear = closetViewModel::updateSavedPhotoPricingAndRainGear,
                                        onTogglePhotoTag = closetViewModel::toggleSavedPhotoTag,
                                        onAddCustomPhotoTag = closetViewModel::addCustomSavedPhotoTag,
                                        onToggleLaundry = closetViewModel::toggleLaundryStatus,
                                        onAnalyzePhoto = { photo ->
                                            stylistViewModel.analyzeGarmentPhoto(
                                                photo = photo,
                                                onMetadataExtracted = { id, metadata ->
                                                    closetViewModel.applyAnalyzedMetadata(id, metadata)
                                                },
                                            )
                                        },
                                        onEnhanceFlatlay = closetViewModel::enhanceSavedFlatlay,
                                        onRevertFlatlay = closetViewModel::revertSavedFlatlay,
                                        onDeletePhoto = closetViewModel::deleteSavedPhoto,
                                        bottomBar = navBar,
                                    )
                                }

                                AtelierDestination.STYLIST -> {
                                    StylistScreen(
                                        editor = { OutfitEditor(closetState.userPortraitPath, closetState.cleanPhotos,stylistState,stylistViewModel,lookbookViewModel,lookbookState,daily,{ dressing=true }) { canvas=false } },
                                        online = hasSavedKey,
                                        stylistState = stylistState,
                                        wardrobe = closetState.savedPhotos,
                                        userPortraitPath = closetState.userPortraitPath,
                                        onSelectWeather = { weather ->
                                            stylistViewModel.selectWeather(weather, closetState.savedPhotos)
                                        },
                                        onSyncLiveWeather = {
                                            stylistViewModel.syncLiveWeather(wardrobe = closetState.savedPhotos)
                                        },
                                        onSyncWeatherByCity = { city ->
                                            stylistViewModel.syncWeatherByCity(city, closetState.savedPhotos)
                                        },
                                        onLocationDenied = { msg ->
                                            stylistViewModel.notifyLocationDenied(msg)
                                        },
                                        onSelectCalendarEvent = { event ->
                                            stylistViewModel.selectCalendarEvent(event, closetState.savedPhotos)
                                        },
                                        onSyncDeviceCalendar = {
                                            stylistViewModel.syncDeviceCalendar(closetState.savedPhotos)
                                        },
                                        onCalendarDenied = stylistViewModel::notifyCalendarDenied,
                                        onAddCustomEvent = { title, time, occasion, dressCode, venue ->
                                            stylistViewModel.addCustomCalendarEvent(
                                                title = title,
                                                timeWindow = time,
                                                occasionType = occasion,
                                                dressCode = dressCode,
                                                venueNotes = venue,
                                                wardrobe = closetState.savedPhotos,
                                            )
                                        },
                                        onSelectMood = { mood ->
                                            stylistViewModel.selectMood(mood, closetState.savedPhotos)
                                        },
                                        onApplyDayToNightTransition = {
                                            stylistViewModel.applyDayToNightTransition(closetState.savedPhotos)
                                        },
                                        onSelectDailyLook = stylistViewModel::selectDailyLook,
                                        onSelectTryOnMode = stylistViewModel::setTryOnMode,
                                        onUpdateCustomNote = stylistViewModel::updateCustomNote,
                                        onToggleAvoidRepeats = stylistViewModel::toggleAvoidRecentlyWorn,
                                        onCurateOutfit = { requestFresh ->
                                            if (!hasSavedKey) stylistViewModel.nextLook() else stylistViewModel.generateOutfitRecommendation(
                                                wardrobe = closetState.savedPhotos,
                                                requestFreshAlternative = requestFresh,
                                                plannedUpcomingIds = plannedUpcomingIds,
                                            )
                                        },
                                        onPickPortraitUri = { uri ->
                                            closetViewModel.importUserPortrait(uri, importErrorText)
                                        },
                                        onGenerateTryOn = { garments, title ->
                                            stylistViewModel.generateVirtualTryOn(
                                                userPortraitPath = closetState.userPortraitPath,
                                                selectedGarments = garments,
                                                outfitTitle = title,
                                                onVirtualSelfieSuccess = studioHubViewModel::recordVirtualSelfieGenerated,
                                            )
                                        },
                                        onSaveLookToLookbook = { rec, tryOnPath, collection ->
                                            lookbookViewModel.saveLook(
                                                title = rec.outfitTitle,
                                                garmentIds = rec.selectedItemIds,
                                                occasionLabel = stylistState.selectedEvent.occasionType,
                                                weatherSummary = "${stylistState.selectedWeather.temperatureCelsius}°C ${stylistState.selectedWeather.label}",
                                                stylingSummary = rec.stylingSummary,
                                                tryOnImagePath = tryOnPath,
                                                collection = collection,
                                            )
                                            stylistViewModel.notifyLookSaved(lookSavedToastText)
                                        },
                                        onMarkOutfitWorn = { rec, confirmation ->
                                            closetViewModel.markGarmentsAsWorn(rec.selectedItemIds)
                                            lookbookViewModel.logOutfitWorn(
                                                outfitTitle = rec.outfitTitle,
                                                garmentIds = rec.selectedItemIds,
                                                occasionLabel = stylistState.selectedEvent.occasionType,
                                                weatherSummary = "${stylistState.selectedWeather.temperatureCelsius}°C ${stylistState.selectedWeather.label}",
                                            )
                                            stylistViewModel.notifyOutfitLogged(confirmation)
                                        },
                                        onOpenCamera = { currentDestination = AtelierDestination.CAMERA },
                                        virtualSelfieAllowance = studioState.virtualSelfieAllowance,
                                        notificationsActive = notificationPrefs.dailyReminderEnabled || notificationPrefs.dayToNightAlertsEnabled,
                                        onOpenNotifications = { showNotificationsDialog = true },
                                        onOpenSettings = { showSettingsDialog = true },
                                        bottomBar = navBar,
                                    )
                                }

                                AtelierDestination.PLANNER -> {
                                    LookbookScreen(
                                        uiState = lookbookState,
                                        packingState = packingState,
                                        studioState = studioState,
                                        wardrobe = closetState.savedPhotos,
                                        onSelectPlannerSubTab = lookbookViewModel::selectPlannerSubTab,
                                        onSelectCollectionFilter = lookbookViewModel::selectCollectionFilter,
                                        onToggleFavoritesFilter = lookbookViewModel::toggleFavoritesFilter,
                                        onRefreshWeeklySchedule = {
                                            lookbookViewModel.generateOrRefreshWeeklySchedule(
                                                wardrobe = closetState.savedPhotos,
                                                weather = stylistState.selectedWeather,
                                                mood = stylistState.selectedMood,
                                            )
                                        },
                                        onSwapWeeklyDay = { dayIndex ->
                                            lookbookViewModel.swapWeeklyDay(
                                                dayIndex = dayIndex,
                                                wardrobe = closetState.savedPhotos,
                                                weather = stylistState.selectedWeather,
                                                mood = stylistState.selectedMood,
                                            )
                                        },
                                        onToggleFavorite = lookbookViewModel::toggleFavorite,
                                        onDeleteLook = lookbookViewModel::deleteLook,
                                        onLoadLookIntoStylist = { look ->
                                            stylistViewModel.loadSavedLookIntoStylist(look)
                                            currentDestination = AtelierDestination.STYLIST
                                        },
                                        onWearLookToday = { look ->
                                            closetViewModel.markGarmentsAsWorn(look.garmentIds)
                                            lookbookViewModel.logOutfitWorn(
                                                outfitTitle = look.title,
                                                garmentIds = look.garmentIds,
                                                occasionLabel = look.occasionLabel,
                                                weatherSummary = look.weatherSummary,
                                                lookId = look.id,
                                            )
                                        },
                                        onStyleGarmentToday = { garment ->
                                            stylistViewModel.styleSpecificGarmentToday(
                                                garment = garment,
                                                wardrobe = closetState.savedPhotos,
                                            )
                                            currentDestination = AtelierDestination.STYLIST
                                        },
                                        onOpenStylist = { currentDestination = AtelierDestination.STYLIST },
                                        onOpenSettings = { showSettingsDialog = true },
                                        onTripMode = packingViewModel::mode, onUpdateDestination = packingViewModel::updateDestination,
                                        onUpdateTripDays = packingViewModel::updateTripDays,
                                        onSelectClimate = packingViewModel::selectClimate,
                                        onToggleActivity = packingViewModel::toggleActivity,
                                        onUpdateNotes = packingViewModel::updateNotes,
                                        onGeneratePlan = {
                                            packingViewModel.generatePackingPlan(closetState.savedPhotos)
                                        },
                                        onToggleShowBuilder = packingViewModel::setShowBuilderForm,
                                        onSelectSavedPlan = packingViewModel::selectSavedPlan,
                                        onToggleItemPacked = packingViewModel::toggleItemPacked,
                                        onDeletePlan = packingViewModel::deletePlan,
                                        onAddInspirationPin = studioHubViewModel::addInspirationPin,
                                        onDeleteInspirationPin = studioHubViewModel::deleteInspirationPin,
                                        onRecreateInspiration = { pin ->
                                            studioHubViewModel.recreateInspirationFromCloset(
                                                pin = pin,
                                                wardrobe = closetState.savedPhotos,
                                            ) { title, ids, summary ->
                                                stylistViewModel.loadCustomMatchedOutfit(
                                                    outfitTitle = title,
                                                    garmentIds = ids,
                                                    stylingSummary = summary,
                                                    sourceLabel = "Inspiration: ${pin.title}",
                                                )
                                                currentDestination = AtelierDestination.STYLIST
                                            }
                                        },
                                        onBuildShareInvite = studioHubViewModel::buildClosetShareInviteText,
                                        onBuildShareLookReply = studioHubViewModel::buildShareableStyledLookReply,
                                        onSaveFriendStyledLook = studioHubViewModel::saveFriendStyledLook,
                                        onImportFriendLookReply = { raw ->
                                            studioHubViewModel.importFriendStyledLookText(
                                                rawText = raw,
                                                wardrobe = closetState.savedPhotos,
                                            )
                                        },
                                        onToggleFriendLookFavorite = studioHubViewModel::toggleFriendLookFavorite,
                                        onDeleteFriendLook = studioHubViewModel::deleteFriendLook,
                                        onLoadFriendLookInStylist = { friendLook ->
                                            stylistViewModel.loadCustomMatchedOutfit(
                                                outfitTitle = friendLook.outfitTitle,
                                                garmentIds = friendLook.garmentIds,
                                                stylingSummary = friendLook.stylingNote.ifBlank {
                                                    "Styled for you by ${friendLook.stylistName}."
                                                },
                                                sourceLabel = "Styled by ${friendLook.stylistName}",
                                            )
                                            currentDestination = AtelierDestination.STYLIST
                                        },
                                        bottomBar = navBar,
                                    )
                                }

                                AtelierDestination.CALENDAR -> {
                                    OutfitCalendarScreen(
                                        uiState = lookbookState,
                                        wardrobe = closetState.savedPhotos,
                                        onSelectDate = lookbookViewModel::selectCalendarDate,
                                        onPlanOutfitForDate = lookbookViewModel::planOutfitForDate,
                                        onLogOutfitWornForDate = { dateKey, title, garmentIds, occasion, removePlan ->
                                            closetViewModel.markGarmentsAsWorn(garmentIds)
                                            lookbookViewModel.logOutfitWornForDate(
                                                dateKey = dateKey,
                                                outfitTitle = title,
                                                garmentIds = garmentIds,
                                                occasionLabel = occasion,
                                                weatherSummary = "${stylistState.selectedWeather.temperatureCelsius}°C ${stylistState.selectedWeather.label}",
                                                removeMatchingPlan = removePlan,
                                            )
                                        },
                                        onAttachMirrorSelfie = { entryId, uri ->
                                            coroutineScope.launch {
                                                runCatching { studioHubViewModel.importMirrorSelfie(uri) }
                                                    .onSuccess { savedPath ->
                                                        lookbookViewModel.attachMirrorSelfieToWearEntry(
                                                            entryId = entryId,
                                                            mirrorSelfiePath = savedPath,
                                                        )
                                                    }
                                            }
                                        },
                                        onDeletePlannedOutfit = lookbookViewModel::deletePlannedOutfit,
                                        onSuggestVariedOutfit = { dateKey, occasion ->
                                            lookbookViewModel.suggestVariedFutureOutfit(
                                                dateKey = dateKey,
                                                occasionNote = occasion,
                                                wardrobe = closetState.savedPhotos,
                                                weather = stylistState.selectedWeather,
                                                mood = stylistState.selectedMood,
                                            )
                                        },
                                        notificationPrefs = notificationPrefs,
                                        resolvedTransitionTimeLabel = resolvedTransitionTimeLabel,
                                        onOpenNotifications = { showNotificationsDialog = true },
                                        onOpenSettings = { showSettingsDialog = true },
                                        bottomBar = navBar,
                                    )
                                }

                                AtelierDestination.CAMERA -> Unit
                            }
                            }
                        }
                    }

                    // Floating circular Gemini sparkle logo & anchored popover chatbot
                    if (currentDestination == AtelierDestination.STYLIST) FloatingGeminiChatOverlay(
                        chatState = chatState,
                        weatherSummary = "${stylistState.selectedWeather.temperatureCelsius}°C ${stylistState.selectedWeather.label}",
                        moodLabel = stylistState.selectedMood.displayName,
                        onToggleOpen = chatViewModel::toggleOpen,
                        onClose = chatViewModel::close,
                        onUpdateDraft = chatViewModel::updateDraft,
                        onSend = { promptOverride ->
                            chatViewModel.sendMessage(
                                promptOverride = promptOverride,
                                wardrobe = closetState.savedPhotos,
                                weather = stylistState.selectedWeather,
                                event = stylistState.selectedEvent,
                                mood = stylistState.selectedMood,
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(
                                end = 16.dp,
                                bottom = if (isExpanded) 24.dp else 94.dp,
                            ),
                    )
                }

                val pendingFromCloset = closetState.pendingReviewPhoto
                if (pendingFromCloset != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        GarmentReviewOverlay(
                            photo = pendingFromCloset, vm = closetViewModel, state = closetState,
                            isLocalScan = closetState.isLocalScan,
                            isSaving = closetState.isSavingPiece,
                            onSwitchPreview = if (closetState.cleanedPath != null) closetViewModel::switchPreview else null,
                            onColorChange = closetViewModel::changePendingColor,
                            isVisionScanning = closetState.isScanningPending,
                            isEnhancingFlatlay = closetState.isEnhancingFlatlay,
                            scanMessage = closetState.pendingScanMessage,
                            onSelectCategory = closetViewModel::selectCategory,
                            onUpdateDetails = closetViewModel::updatePendingDetails,
                            onToggleTag = closetViewModel::togglePendingTag,
                            onAddCustomTag = closetViewModel::addCustomPendingTag,
                            onGeminiVisionScan = if (hasSavedKey) ({ runPendingVisionScan(pendingFromCloset) }) else null,
                            onEnhanceFlatlay = if (hasSavedKey) closetViewModel::enhancePendingFlatlay else null,
                            onRetake = closetViewModel::discardPendingPhoto,
                            onSave = {
                                closetViewModel.commitPendingPhoto(savedToastText)
                                if (closetState.remainingImports == 0) currentDestination = AtelierDestination.CLOSET
                            },
                        )
                    }
                }
            }
        }

        if (showSettingsDialog) {
            GeminiSettingsDialog(
                hasSavedKey = hasSavedKey,
                onSaveApiKey = { newKey ->
                    settingsStore.saveApiKey(newKey).also { if (it) hasSavedKey = true }
                },
                onRemoveApiKey = {
                    settingsStore.clearApiKey()
                    enablePortraits(false)
                    hasSavedKey = false
                    showSettingsDialog = false
                },
                onDismiss = { showSettingsDialog = false },
            )
        }

        if (showNotificationsDialog) {
            NotificationPreferencesDialog(
                preferences = notificationPrefs,
                resolvedTransitionTimeLabel = resolvedTransitionTimeLabel,
                onSetDailyReminderEnabled = { enabled ->
                    notificationPrefsStore.setDailyReminderEnabled(enabled)
                },
                onSetReminderTime = { hour, minute ->
                    notificationPrefsStore.setReminderTime(hour, minute)
                },
                onSetDayToNightAlertsEnabled = { enabled ->
                    notificationPrefsStore.setDayToNightAlertsEnabled(enabled)
                },
                onSetTransitionAlertTime = { hour, minute ->
                    notificationPrefsStore.setTransitionAlertTime(hour, minute)
                },
                onSendTestDailyReminder = {
                    val todayKey = WardrobeStylingEngine.todayDateKey()
                    val todayPlanned = lookbookState.plannedOutfits.firstOrNull { it.dateKey == todayKey }
                    val wardrobeById = closetState.savedPhotos.associateBy { it.id }
                    val garmentNames = todayPlanned?.garmentIds
                        ?.mapNotNull { wardrobeById[it]?.displayTitle }
                        .orEmpty()
                    val dayOffset = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7
                    val weeklyFallback = lookbookState.weeklySchedule
                        .firstOrNull { it.dayIndex == dayOffset }
                        ?.outfitTitle
                    AtelierNotificationHelper.showDailyCalendarReminder(
                        context = context.applicationContext,
                        plannedOutfit = todayPlanned,
                        garmentNames = garmentNames,
                        weeklyFallbackTitle = weeklyFallback,
                    )
                },
                onSendTestDayToNightAlert = {
                    val activeAlert = stylistState.dayToNightAlert
                    AtelierNotificationHelper.showDayToNightTransitionAlert(
                        context = context.applicationContext,
                        headline = activeAlert?.headline ?: "Day-to-Night Layering Shift",
                        summary = activeAlert?.summary
                            ?: "Pack a removable blazer or jacket to transition effortlessly from daytime meetings to evening plans.",
                        dayEventTitle = activeAlert?.dayEventTitle ?: "Daytime Schedule",
                        nightEventTitle = activeAlert?.nightEventTitle ?: "Evening Plans",
                    )
                },
                onDismiss = { showNotificationsDialog = false },
            )
        }

        if (showDisplaySettingsDialog) {
            ClosetDisplaySettingsDialog(
                settings = displaySettings,
                onUpdateSettings = displaySettingsStore::update,
                onDismiss = { showDisplaySettingsDialog = false },
            )
        }
    }
}
