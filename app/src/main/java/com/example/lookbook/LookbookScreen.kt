package com.example.lookbook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.net.Uri
import com.example.R
import com.example.camera.CapturedGarmentPhoto
import com.example.packing.PackingPlannerContent
import com.example.packing.PackingPlannerUiState
import com.example.studio.FriendStyledLook
import com.example.studio.InspirationBoardSection
import com.example.studio.InspirationPin
import com.example.studio.InvestmentDashboardCard
import com.example.studio.SocialStylingSection
import com.example.studio.StudioHubUiState
import com.example.studio.VirtualSelfieAllowance
import com.example.stylist.WardrobeStylingEngine
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.SageAccent
import com.example.ui.theme.WarmAlabaster
import java.io.File

@Composable
fun LookbookScreen(
    uiState: LookbookUiState,
    packingState: PackingPlannerUiState,
    studioState: StudioHubUiState = StudioHubUiState(),
    wardrobe: List<CapturedGarmentPhoto>,
    onSelectPlannerSubTab: (PlannerSubTab) -> Unit,
    onSelectCollectionFilter: (LookbookCollection?) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onRefreshWeeklySchedule: () -> Unit,
    onSwapWeeklyDay: (Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteLook: (String) -> Unit,
    onLoadLookIntoStylist: (SavedOutfitLook) -> Unit,
    onWearLookToday: (SavedOutfitLook) -> Unit,
    onStyleGarmentToday: (CapturedGarmentPhoto) -> Unit,
    onOpenStylist: () -> Unit,
    onOpenSettings: () -> Unit,
    // Packing callbacks for embedded Travel Pack sub-view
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
    // Inspiration & Social Styling callbacks
    onAddInspirationPin: (uri: Uri, title: String, vibe: String, notes: String) -> Unit = { _, _, _, _ -> },
    onDeleteInspirationPin: (InspirationPin) -> Unit = {},
    onRecreateInspiration: (InspirationPin) -> Unit = {},
    onBuildShareInvite: (String, List<CapturedGarmentPhoto>) -> String = { _, _ -> "" },
    onBuildShareLookReply: (FriendStyledLook) -> String = { "" },
    onSaveFriendStyledLook: (stylistName: String, title: String, note: String, garmentIds: List<String>) -> Unit = { _, _, _, _ -> },
    onImportFriendLookReply: (String) -> Boolean = { false },
    onToggleFriendLookFavorite: (String) -> Unit = {},
    onDeleteFriendLook: (String) -> Unit = {},
    onLoadFriendLookInStylist: (FriendStyledLook) -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val wardrobeById = remember(wardrobe) { wardrobe.associateBy { it.id } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
        modifier = modifier,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Editorial Planner Header + Gear Settings Icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.planner_screen_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.planner_screen_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("planner_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.settings_open_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            // 6 Sub-view Pills: 7-Day Schedule, Travel Pack, Lookbooks, Dashboard, Inspiration, Social
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "sub_weekly") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_weekly),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.WEEKLY_SCHEDULE,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.WEEKLY_SCHEDULE) },
                        modifier = Modifier.testTag("planner_tab_weekly"),
                    )
                }
                item(key = "sub_pack") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_travel_pack),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.TRAVEL_PACK,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.TRAVEL_PACK) },
                        modifier = Modifier.testTag("planner_tab_travel_pack"),
                    )
                }
                item(key = "sub_lookbooks") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_lookbooks),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.LOOKBOOKS,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.LOOKBOOKS) },
                        modifier = Modifier.testTag("planner_tab_lookbooks"),
                    )
                }
                item(key = "sub_insights") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_dashboard),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.INSIGHTS,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.INSIGHTS) },
                        modifier = Modifier.testTag("planner_tab_insights"),
                    )
                }
                item(key = "sub_inspiration") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_inspiration),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.INSPIRATION,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.INSPIRATION) },
                        modifier = Modifier.testTag("planner_tab_inspiration"),
                    )
                }
                item(key = "sub_social") {
                    PlannerSubTabChip(
                        label = stringResource(R.string.planner_tab_social),
                        selected = uiState.activePlannerSubTab == PlannerSubTab.SOCIAL_STYLING,
                        onClick = { onSelectPlannerSubTab(PlannerSubTab.SOCIAL_STYLING) },
                        modifier = Modifier.testTag("planner_tab_social"),
                    )
                }
            }

            when (uiState.activePlannerSubTab) {
                PlannerSubTab.WEEKLY_SCHEDULE -> {
                    WeeklyScheduleSection(
                        days = uiState.weeklySchedule,
                        wardrobeById = wardrobeById,
                        hasCleanWardrobe = wardrobe.any { !it.inLaundry },
                        onRefresh = onRefreshWeeklySchedule,
                        onSwapDay = onSwapWeeklyDay,
                    )
                }

                PlannerSubTab.TRAVEL_PACK -> {
                    PackingPlannerContent(
                        uiState = packingState,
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
                        showTitleHeader = false,
                    )
                }

                PlannerSubTab.LOOKBOOKS -> {
                    SavedLookbooksSection(
                        uiState = uiState,
                        wardrobeById = wardrobeById,
                        onSelectCollectionFilter = onSelectCollectionFilter,
                        onToggleFavoritesFilter = onToggleFavoritesFilter,
                        onToggleFavorite = onToggleFavorite,
                        onDeleteLook = onDeleteLook,
                        onLoadLookIntoStylist = onLoadLookIntoStylist,
                        onWearLookToday = onWearLookToday,
                        onOpenStylist = onOpenStylist,
                    )
                }

                PlannerSubTab.INSIGHTS -> {
                    WardrobeInsightsSection(
                        wardrobe = wardrobe,
                        wearHistory = uiState.wearHistory,
                        savedLooks = uiState.savedLooks,
                        virtualSelfieAllowance = studioState.virtualSelfieAllowance,
                        onStyleGarmentToday = onStyleGarmentToday,
                    )
                }

                PlannerSubTab.INSPIRATION -> {
                    InspirationBoardSection(
                        studioState = studioState,
                        wardrobe = wardrobe,
                        wardrobeById = wardrobeById,
                        onAddPin = onAddInspirationPin,
                        onDeletePin = onDeleteInspirationPin,
                        onRecreateFromCloset = onRecreateInspiration,
                    )
                }

                PlannerSubTab.SOCIAL_STYLING -> {
                    SocialStylingSection(
                        studioState = studioState,
                        wardrobe = wardrobe,
                        wardrobeById = wardrobeById,
                        onBuildShareInvite = onBuildShareInvite,
                        onBuildShareLookReply = onBuildShareLookReply,
                        onSaveFriendStyledLook = onSaveFriendStyledLook,
                        onImportFriendLookReply = onImportFriendLookReply,
                        onToggleFavorite = onToggleFriendLookFavorite,
                        onDeleteFriendLook = onDeleteFriendLook,
                        onLoadLookInStylist = onLoadFriendLookInStylist,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlannerSubTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = if (selected) EspressoInk else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
        modifier = modifier.height(42.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WeeklyScheduleSection(
    days: List<WeeklyPlanDay>,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    hasCleanWardrobe: Boolean,
    onRefresh: () -> Unit,
    onSwapDay: (Int) -> Unit,
) {
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("planner_weekly_list"),
    ) {
        item(key = "weekly_header_card") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.planner_weekly_headline),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.planner_weekly_subcopy),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onRefresh,
                        enabled = hasCleanWardrobe,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_weekly_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.planner_weekly_generate_cta))
                    }
                }
            }
        }

        if (days.isEmpty()) {
            item(key = "weekly_empty") {
                Text(
                    text = if (hasCleanWardrobe) {
                        stringResource(R.string.planner_weekly_empty_ready)
                    } else {
                        stringResource(R.string.packing_empty_wardrobe_note)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else {
            items(days, key = { it.dayIndex }) { day ->
                val garments = remember(day.garmentIds, wardrobeById) {
                    day.garmentIds.mapNotNull { wardrobeById[it] }
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("weekly_day_card_${day.dayIndex}"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${day.dayName} · ${day.occasionLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = day.outfitTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { onSwapDay(day.dayIndex) },
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("weekly_swap_day_${day.dayIndex}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.planner_swap_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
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
                                            .size(62.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                }
                            }
                        }

                        if (day.swatchHexes.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                day.swatchHexes.forEach { hex ->
                                    val c = remember(hex) {
                                        runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(ChampagneGold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                    )
                                }
                                if (day.harmonyLabel.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = day.harmonyLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun SavedLookbooksSection(
    uiState: LookbookUiState,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onSelectCollectionFilter: (LookbookCollection?) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteLook: (String) -> Unit,
    onLoadLookIntoStylist: (SavedOutfitLook) -> Unit,
    onWearLookToday: (SavedOutfitLook) -> Unit,
    onOpenStylist: () -> Unit,
) {
    val context = LocalContext.current
    val looks = uiState.visibleLooks

    Column(modifier = Modifier.fillMaxSize()) {
        // Collection Filter Bar: All, Work Staples, Date Nights, Everyday, Monsoon Ready + Favorites
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "col_all") {
                CollectionChip(
                    label = stringResource(R.string.closet_filter_all),
                    selected = uiState.activeCollectionFilter == null && !uiState.showFavoritesOnly,
                    onClick = { onSelectCollectionFilter(null) },
                )
            }
            items(LookbookCollection.entries, key = { it.key }) { col ->
                CollectionChip(
                    label = col.label,
                    selected = uiState.activeCollectionFilter == col,
                    onClick = { onSelectCollectionFilter(col) },
                )
            }
            item(key = "col_fav") {
                CollectionChip(
                    label = "♥ Favorites",
                    selected = uiState.showFavoritesOnly,
                    onClick = onToggleFavoritesFilter,
                )
            }
        }

        if (looks.isEmpty()) {
            LookbookEmptyState(
                title = stringResource(R.string.lookbook_empty_looks_title),
                body = stringResource(R.string.lookbook_empty_looks_body),
                onOpenStylist = onOpenStylist,
            )
            return
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("lookbook_saved_list"),
        ) {
            items(looks, key = { it.id }) { look ->
                val garments = remember(look.garmentIds, wardrobeById) {
                    look.garmentIds.mapNotNull { wardrobeById[it] }
                }
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lookbook_card_${look.id}"),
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = look.collection.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Text(
                                    text = look.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${look.occasionLabel} • ${look.weatherSummary}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Row {
                                IconButton(
                                    onClick = { onToggleFavorite(look.id) },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = if (look.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = stringResource(R.string.lookbook_favorite_cd),
                                        tint = if (look.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteLook(look.id) },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = stringResource(R.string.lookbook_delete_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (!look.tryOnImagePath.isNullOrBlank() && File(look.tryOnImagePath).exists()) {
                            val tryOnRequest = remember(look.tryOnImagePath) {
                                ImageRequest.Builder(context)
                                    .data(File(look.tryOnImagePath))
                                    .crossfade(true)
                                    .build()
                            }
                            AsyncImage(
                                model = tryOnRequest,
                                contentDescription = look.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(16.dp)),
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
                                            .size(68.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                }
                            }
                        }

                        if (look.stylingSummary.isNotBlank()) {
                            Text(
                                text = look.stylingSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onLoadLookIntoStylist(look) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("lookbook_load_look_${look.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.lookbook_load_look_cta),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Button(
                                onClick = { onWearLookToday(look) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EspressoInk,
                                    contentColor = ChampagneGold,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("lookbook_wear_today_${look.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.lookbook_wear_today_cta),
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
}

@Composable
private fun CollectionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun WardrobeInsightsSection(
    wardrobe: List<CapturedGarmentPhoto>,
    wearHistory: List<WearLogEntry>,
    savedLooks: List<SavedOutfitLook>,
    virtualSelfieAllowance: VirtualSelfieAllowance,
    onStyleGarmentToday: (CapturedGarmentPhoto) -> Unit,
) {
    val context = LocalContext.current
    val totalCount = wardrobe.size
    val wornItems = remember(wardrobe) { wardrobe.filter { it.wearCount > 0 }.sortedByDescending { it.wearCount } }
    val unwornItems = remember(wardrobe) { wardrobe.filter { it.wearCount == 0 && !it.inLaundry } }
    val laundryItems = remember(wardrobe) { wardrobe.filter { it.inLaundry } }
    val costPerWearLeaders = remember(wardrobe) {
        wardrobe.filter { it.costPerWear != null }.sortedBy { it.costPerWear }
    }
    val wardrobeGaps = remember(wardrobe) {
        WardrobeStylingEngine.analyzeWardrobeGaps(wardrobe)
    }
    val utilizationPercent = if (totalCount == 0) 0 else ((wornItems.size * 100) / totalCount)

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("lookbook_insights_list"),
    ) {
        // Deeper Wardrobe Investment Analytics & Mirror/Virtual Selfies Gallery
        item(key = "investment_dashboard") {
            InvestmentDashboardCard(
                wardrobe = wardrobe,
                wearHistory = wearHistory,
                savedLooks = savedLooks,
                virtualSelfieAllowance = virtualSelfieAllowance,
            )
        }

        // Utilization Score Card
        item(key = "utilization") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = EspressoInk),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lookbook_insights_utilization_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )
                    Text(
                        text = stringResource(
                            R.string.lookbook_insights_utilization_body,
                            wornItems.size,
                            totalCount,
                            utilizationPercent,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmAlabaster,
                    )
                    LinearProgressIndicator(
                        progress = { if (totalCount == 0) 0f else wornItems.size.toFloat() / totalCount.toFloat() },
                        color = ChampagneGold,
                        trackColor = WarmAlabaster.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }

        // Unworn Pieces with One-Click "Style Today" Button
        item(key = "unworn_gems") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.lookbook_insights_unworn_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (unwornItems.isEmpty() && totalCount > 0) {
                        stringResource(R.string.lookbook_insights_all_worn)
                    } else {
                        stringResource(R.string.lookbook_insights_unworn_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unwornItems.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(unwornItems, key = { it.id }) { item ->
                            val req = remember(item.filePath) {
                                ImageRequest.Builder(context)
                                    .data(File(item.filePath))
                                    .crossfade(true)
                                    .build()
                            }
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                modifier = Modifier.width(136.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AsyncImage(
                                        model = req,
                                        contentDescription = item.displayTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.85f)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                    Text(
                                        text = item.displayTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Button(
                                        onClick = { onStyleGarmentToday(item) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EspressoInk,
                                            contentColor = ChampagneGold,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(36.dp)
                                            .testTag("insights_style_today_${item.id}"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.insights_style_today_cta),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cost-Per-Wear Leaderboard
        item(key = "cpw_leaderboard") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.insights_cpw_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (costPerWearLeaders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.insights_cpw_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    costPerWearLeaders.take(5).forEachIndexed { rank, item ->
                        val cpw = item.costPerWear ?: 0.0
                        val price = item.priceAmount ?: 0.0
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "#${rank + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                AsyncImage(
                                    model = File(item.filePath),
                                    contentDescription = item.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$${"%.0f".format(price)} · ${item.wearCount} wears",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    color = EspressoInk,
                                    contentColor = ChampagneGold,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = "$${"%.1f".format(cpw)}/wear",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Wardrobe Gap & Shopping Advisor
        item(key = "wardrobe_gap_advisor") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.insights_gap_advisor_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (wardrobeGaps.isEmpty()) {
                    Text(
                        text = stringResource(R.string.insights_gap_complete),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SageAccent,
                    )
                } else {
                    wardrobeGaps.forEach { gap ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ShoppingBag,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = gap.stapleTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.insights_gap_unlocks_badge, gap.unlockedPairsCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = gap.reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Most-Worn Staples
        if (wornItems.isNotEmpty()) {
            item(key = "most_worn") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.lookbook_insights_most_worn_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    wornItems.take(5).forEach { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = File(item.filePath),
                                    contentDescription = item.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(item.category.labelResId),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.lookbook_worn_times, item.wearCount),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (laundryItems.isNotEmpty()) {
            item(key = "laundry_overview") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalLaundryService,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "${stringResource(R.string.lookbook_insights_laundry_title)}: ${laundryItems.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LookbookEmptyState(
    title: String,
    body: String,
    onOpenStylist: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CollectionsBookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onOpenStylist,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("lookbook_open_stylist_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.lookbook_open_stylist_cta))
            }
        }
    }
}
