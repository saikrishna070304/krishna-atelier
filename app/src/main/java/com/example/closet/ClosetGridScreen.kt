package com.example.closet

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ai.GarmentAnalysisState
import com.example.camera.CapturedGarmentPhoto
import com.example.camera.ClosetSortOrder
import com.example.camera.ClothingCameraUiState
import com.example.camera.ClothingCategory
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.WarmAlabaster
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun ClosetGridScreen(
    uiState: ClothingCameraUiState,
    onSearch: (String) -> Unit = {},
    analysisState: GarmentAnalysisState = GarmentAnalysisState.Idle,
    displaySettings: ClosetDisplaySettings = ClosetDisplaySettings(),
    onOpenDisplaySettings: () -> Unit = {},
    onOpenCamera: () -> Unit,
    onImportPhotoUri: (List<Uri>) -> Unit,
    onSelectFilterCategory: (ClothingCategory?) -> Unit,
    onSelectFilterTag: (String?) -> Unit = {},
    onToggleHideLaundry: () -> Unit = {},
    onToggleAutoLaundryWorn: (Boolean) -> Unit = {},
    onWashAllLaundry: () -> Unit = {},
    onPrivacy: () -> Unit,
    onStyleToday:(CapturedGarmentPhoto)->Unit = {},
    onOpenSettings: () -> Unit = {},
    onClearAllFilters: () -> Unit = { onSelectFilterCategory(null); onSelectFilterTag(null) },
    onToggleSortOrder: () -> Unit,
    onToggleBatchMode: () -> Unit = {},
    onToggleBatchSelection: (String) -> Unit = {},
    onSelectAllForBatch: () -> Unit = {},
    onBatchAddTag: (String) -> Unit = {},
    onBatchSetLaundry: (Boolean) -> Unit = {},
    onInspectPhoto: (CapturedGarmentPhoto?) -> Unit,
    onUpdatePhotoCategory: (CapturedGarmentPhoto, ClothingCategory) -> Unit,
    onUpdatePhotoPricingAndRainGear: (CapturedGarmentPhoto, Double?, Boolean) -> Unit = { _, _, _ -> },
    onTogglePhotoTag: (CapturedGarmentPhoto, String) -> Unit = { _, _ -> },
    onAddCustomPhotoTag: (CapturedGarmentPhoto, String) -> Unit = { _, _ -> },
    onToggleLaundry: (CapturedGarmentPhoto) -> Unit = {},
    onAnalyzePhoto: (CapturedGarmentPhoto) -> Unit = {},
    onEnhanceFlatlay: (CapturedGarmentPhoto) -> Unit = {},
    onRevertFlatlay: (CapturedGarmentPhoto) -> Unit = {},
    onDeletePhoto: (CapturedGarmentPhoto) -> Unit,
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var deleteCandidate by remember { mutableStateOf<CapturedGarmentPhoto?>(null) }
    deleteCandidate?.let { photo ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete this piece?") },
            text = { Text("“${photo.displayTitle}” will move to Recently deleted for 30 days. Restore it from Privacy on Home.") },
            confirmButton = {
                TextButton(onClick = { deleteCandidate = null; onDeletePhoto(photo) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") } },
        )
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(30),
    ) { uri ->
        if (uri.isNotEmpty()) {
            onImportPhotoUri(uri)
        }
    }

    val filteredPhotos = remember(
        uiState.savedPhotos,
        uiState.activeFilterCategory,
        uiState.activeFilterTag,
        uiState.searchQuery,
        uiState.hideLaundryItems,
        uiState.sortOrder,
    ) {
        uiState.filteredPhotos
    }
    val allUsedTags = remember(uiState.savedPhotos) {
        uiState.allUsedTags
    }
    val categoryCounts = remember(uiState.savedPhotos) {
        uiState.savedPhotos.groupingBy { it.category }.eachCount()
    }
    val laundryCount = remember(uiState.savedPhotos) { uiState.laundryCount }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButtonPosition = androidx.compose.material3.FabPosition.Start,
            bottomBar = {
                if (uiState.isBatchMode) {
                    ClosetBatchActionBar(
                        selectedCount = uiState.selectedBatchIds.size,
                        statusMessage = uiState.statusMessage,
                        onSelectAll = onSelectAllForBatch,
                        onApplyBatchTag = onBatchAddTag,
                        onMarkBatchLaundry = { onBatchSetLaundry(true) },
                        onMarkBatchClean = { onBatchSetLaundry(false) },
                        onExitBatchMode = onToggleBatchMode,
                        modifier = Modifier.navigationBarsPadding(),
                    )
                } else {
                    bottomBar()
                }
            },
            floatingActionButton = {
                if (uiState.savedPhotos.isNotEmpty() && !uiState.isBatchMode) {
                    ExtendedFloatingActionButton(
                        onClick = onOpenCamera,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AddAPhoto,
                                contentDescription = null,
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.closet_add_piece_fab),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        modifier = Modifier.testTag("closet_add_piece_fab"),
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                ClosetHeaderBar(
                    totalCount = uiState.savedPhotos.size,
                    query = uiState.searchQuery,
                    onSearch = onSearch,
                    onImportClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenSettings = onOpenSettings,
                )

                ClosetUtilityActionRow(
                    totalCount = uiState.savedPhotos.size,
                    sortOrder = uiState.sortOrder,
                    isBatchMode = uiState.isBatchMode,
                    onToggleBatchMode = onToggleBatchMode,
                    onToggleSortOrder = onToggleSortOrder,
                    displaySettings = displaySettings,
                    laundryCount = laundryCount,
                    autoLaundryWorn = uiState.autoLaundryWorn,
                    onOpenDisplaySettings = onOpenDisplaySettings,
                    onWashAll = onWashAllLaundry,
                    onToggleAutoLaundry = { onToggleAutoLaundryWorn(!uiState.autoLaundryWorn) },
                    onExportJson = onPrivacy,
                    onImportJson = onPrivacy,
                )

                if (!uiState.statusMessage.isNullOrBlank()) {
                    Surface(
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                if (uiState.savedPhotos.isNotEmpty()) {
                    ClosetFilterStrip(
                        activeCategory = uiState.activeFilterCategory,
                        totalCount = uiState.savedPhotos.size,
                        laundryCount = laundryCount,
                        hideLaundryItems = uiState.hideLaundryItems,
                        categoryCounts = categoryCounts,
                        onSelectCategory = onSelectFilterCategory,
                        onToggleHideLaundry = onToggleHideLaundry,
                    )
                    if (allUsedTags.isNotEmpty()) {
                        ClosetTagFilterStrip(
                            tags = allUsedTags,
                            activeTag = uiState.activeFilterTag,
                            onSelectTag = onSelectFilterTag,
                        )
                    }
                }

                when {
                    uiState.savedPhotos.isEmpty() -> {
                        ClosetEmptyState(
                            onOpenCamera = onOpenCamera,
                            onImportPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                        )
                    }

                    filteredPhotos.isEmpty() -> {
                        ClosetEmptyFilterState(
                            onResetFilter = onClearAllFilters,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                        )
                    }

                    else -> {
                        val groupedSections: List<Pair<String?, List<CapturedGarmentPhoto>>> = remember(
                            filteredPhotos,
                            displaySettings.groupBy,
                        ) {
                            when (displaySettings.groupBy) {
                                ClosetGroupBy.NONE -> listOf(null to filteredPhotos)
                                ClosetGroupBy.CATEGORY -> ClothingCategory.entries.mapNotNull { cat ->
                                    val matches = filteredPhotos.filter { it.category == cat }
                                    if (matches.isEmpty()) null else cat.key.replaceFirstChar { it.uppercase() } to matches
                                }
                                ClosetGroupBy.AVAILABILITY -> listOf(
                                    "Clean & Ready" to filteredPhotos.filterNot { it.inLaundry },
                                    "In Laundry" to filteredPhotos.filter { it.inLaundry },
                                ).filter { it.second.isNotEmpty() }
                                ClosetGroupBy.WEAR_TIER -> listOf(
                                    "Most Worn (3+ wears)" to filteredPhotos.filter { it.wearCount >= 3 },
                                    "Lightly Worn (1–2 wears)" to filteredPhotos.filter { it.wearCount in 1..2 },
                                    "Unworn Gems" to filteredPhotos.filter { it.wearCount == 0 },
                                ).filter { it.second.isNotEmpty() }
                            }
                        }

                        val spacing = if (displaySettings.gridColumns >= 3) 8.dp else 10.dp
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(displaySettings.gridColumns.coerceIn(2, 4)),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 12.dp,
                                bottom = 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("closet_wardrobe_grid"),
                        ) {
                            groupedSections.forEach { (sectionTitle, sectionItems) ->
                                if (sectionTitle != null) {
                                    item(
                                        key = "group_hdr_$sectionTitle",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = sectionTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            )
                                            Text(
                                                text = "${sectionItems.size}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }

                                items(
                                    items = sectionItems,
                                    key = { it.id },
                                ) { photo ->
                                    val isSelected = photo.id in uiState.selectedBatchIds
                                    GarmentGridCard(
                                        photo = photo,
                                        displaySettings = displaySettings,
                                        isBatchMode = uiState.isBatchMode,
                                        isBatchSelected = isSelected,
                                        onClick = {
                                            if (uiState.isBatchMode) {
                                                onToggleBatchSelection(photo.id)
                                            } else {
                                                onInspectPhoto(photo)
                                            }
                                        },
                                        onDelete = { deleteCandidate = photo },
                                    )
                                }
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen editorial garment inspection & re-categorization overlay
        val inspected = uiState.inspectedPhoto
        AnimatedVisibility(
            visible = inspected != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (inspected != null) {
                com.example.ui.theme.AtelierTheme(darkTheme=true) { GarmentDetailOverlay(
                    photo = inspected,
                    onStyleToday = { onInspectPhoto(null);onStyleToday(inspected) },
                    analysisState = analysisState,
                    isEnhancingFlatlay = uiState.enhancingPhotoId == inspected.id,
                    onClose = { onInspectPhoto(null) },
                    onSelectCategory = { newCategory ->
                        onUpdatePhotoCategory(inspected, newCategory)
                    },
                    onUpdatePricingAndRainGear = { price, rain ->
                        onUpdatePhotoPricingAndRainGear(inspected, price, rain)
                    },
                    onToggleTag = { tag -> onTogglePhotoTag(inspected, tag) },
                    onAddCustomTag = { custom -> onAddCustomPhotoTag(inspected, custom) },
                    onToggleLaundry = { onToggleLaundry(inspected) },
                    onAnalyze = { onAnalyzePhoto(inspected) },
                    onEnhanceFlatlay = { onEnhanceFlatlay(inspected) },
                    onRevertFlatlay = { onRevertFlatlay(inspected) },
                    onDelete = { deleteCandidate = inspected },
                ) }
            }
        }
    }
}

@Composable
private fun ClosetHeaderBar(
    totalCount: Int,
    query: String,
    onSearch: (String) -> Unit,
    onImportClick: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var searching by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (totalCount > 0 && (searching || query.isNotEmpty())) {
        androidx.activity.compose.BackHandler { onSearch(""); searching = false }
        OutlinedTextField(
            value = query,
            onValueChange = onSearch,
            singleLine = true,
            label = { Text("Name, color, fabric or tag") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                IconButton(onClick = { onSearch(""); searching = false }) {
                    Icon(Icons.Default.Close, "Close search")
                }
            },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                .focusRequester(focus).testTag("closet_search_field"),
        )
        androidx.compose.runtime.LaunchedEffect(searching) { if (searching) focus.requestFocus() }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.closet_screen_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (totalCount == 0) Text(
                    text = stringResource(R.string.closet_screen_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (totalCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = if (totalCount == 1) {
                                stringResource(R.string.closet_pieces_count_one)
                            } else {
                                stringResource(R.string.closet_pieces_count_many, totalCount)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (totalCount > 0) {
                IconButton(onClick = { searching = true }, modifier = Modifier.testTag("closet_search")) {
                    Icon(Icons.Default.Search, contentDescription = "Search closet")
                }
            }
            Row {
                IconButton(
                    onClick = onImportClick,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("closet_import_icon_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.camera_gallery_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("closet_settings_icon_button"),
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
}

@Composable
private fun ClosetUtilityActionRow(
    totalCount: Int,
    sortOrder: ClosetSortOrder,
    isBatchMode: Boolean,
    onToggleBatchMode: () -> Unit,
    onToggleSortOrder: () -> Unit,
    displaySettings: ClosetDisplaySettings,
    laundryCount: Int,
    autoLaundryWorn: Boolean,
    onOpenDisplaySettings: () -> Unit,
    onWashAll: () -> Unit,
    onToggleAutoLaundry: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (totalCount > 0) item(key = "selection_and_sort") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (totalCount > 0) {
                    Surface(
                        onClick = onToggleBatchMode,
                        color = if (isBatchMode) EspressoInk else MaterialTheme.colorScheme.surface,
                        contentColor = if (isBatchMode) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isBatchMode) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.testTag("closet_batch_mode_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (isBatchMode) R.string.closet_batch_done_cta else R.string.closet_batch_select_cta
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                if (totalCount > 1 && !isBatchMode) {
                    Surface(
                        onClick = onToggleSortOrder,
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("closet_sort_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.closet_sort_toggle_cd),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (sortOrder == ClosetSortOrder.NEWEST_FIRST) {
                                    stringResource(R.string.closet_sort_newest)
                                } else {
                                    stringResource(R.string.closet_sort_oldest)
                                },
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

            }
        }
        item(key = "custom_display_chip") {
            Surface(
                onClick = onOpenDisplaySettings,
                color = if (displaySettings.highResolutionMode) EspressoInk else MaterialTheme.colorScheme.surface,
                contentColor = if (displaySettings.highResolutionMode) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (displaySettings.highResolutionMode) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                ),
                modifier = Modifier.testTag("closet_custom_display_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = buildString {
                            append("${displaySettings.gridColumns} Cols")
                            if (displaySettings.highResolutionMode) append(" · HD")
                            if (displaySettings.groupBy != ClosetGroupBy.NONE) {
                                append(" · ${displaySettings.groupBy.label}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        if (laundryCount > 0) {
            item(key = "wash_all") {
                Surface(
                    onClick = onWashAll,
                    color = EspressoInk,
                    contentColor = ChampagneGold,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ChampagneGold),
                    modifier = Modifier.testTag("closet_wash_all_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalLaundryService,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.closet_wash_all_cta, laundryCount),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        item(key = "auto_laundry_toggle") {
            Surface(
                onClick = onToggleAutoLaundry,
                color = if (autoLaundryWorn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (autoLaundryWorn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (autoLaundryWorn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                ),
                modifier = Modifier.testTag("closet_auto_laundry_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (autoLaundryWorn) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.closet_auto_laundry_chip),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        item(key = "export_json") {
            Surface(
                onClick = onExportJson,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("closet_export_json_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.closet_export_json_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        item(key = "import_json") {
            Surface(
                onClick = onImportJson,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("closet_import_json_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.closet_import_json_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClosetFilterStrip(
    activeCategory: ClothingCategory?,
    totalCount: Int,
    laundryCount: Int,
    hideLaundryItems: Boolean,
    categoryCounts: Map<ClothingCategory, Int>,
    onSelectCategory: (ClothingCategory?) -> Unit,
    onToggleHideLaundry: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "filter_all") {
            ClosetFilterChip(
                label = "${stringResource(R.string.closet_filter_all)} ($totalCount)",
                selected = activeCategory == null,
                onClick = { onSelectCategory(null) },
                modifier = Modifier.testTag("closet_filter_all"),
            )
        }

        if (laundryCount > 0) {
            item(key = "filter_hide_laundry") {
                ClosetFilterChip(
                    label = stringResource(R.string.closet_hide_laundry_chip, laundryCount),
                    selected = hideLaundryItems,
                    onClick = onToggleHideLaundry,
                    modifier = Modifier.testTag("closet_filter_hide_laundry"),
                )
            }
        }

        items(ClothingCategory.entries, key = { it.key }) { category ->
            val count = categoryCounts[category] ?: 0
            val labelText = stringResource(category.labelResId)
            ClosetFilterChip(
                label = if (count > 0) "$labelText ($count)" else labelText,
                selected = activeCategory == category,
                onClick = { onSelectCategory(category) },
                modifier = Modifier.testTag("closet_filter_${category.key}"),
            )
        }
    }
}

@Composable
private fun ClosetFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            },
        ),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun GarmentGridCard(
    photo: CapturedGarmentPhoto,
    displaySettings: ClosetDisplaySettings,
    isBatchMode: Boolean,
    isBatchSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val photoFile = File(photo.filePath)
    val lastMod = photoFile.lastModified()
    val imageRequest = remember(photo.filePath, photo.isEnhancedFlatlay, displaySettings.highResolutionMode, lastMod) {
        ImageRequest.Builder(context)
            .data(photoFile)
            .memoryCacheKey("${photo.id}_${photo.isEnhancedFlatlay}_${displaySettings.highResolutionMode}_$lastMod")
            .diskCacheKey("${photo.id}_${photo.isEnhancedFlatlay}_$lastMod")
            .apply {
                if (displaySettings.highResolutionMode) {
                    size(720)
                }
            }
            .crossfade(true)
            .build()
    }
    val formattedDate = remember(photo.capturedAtMillis) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(photo.capturedAtMillis))
    }
    val compactGrid = displaySettings.gridColumns >= 3

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(if (compactGrid) 16.dp else 20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = if (isBatchSelected) 2.5.dp else 0.75.dp,
            color = if (isBatchSelected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(displaySettings.cardAspect.ratio)
            .testTag("closet_grid_card_${photo.id}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = photo.displayTitle,
                contentScale = if (photo.isEnhancedFlatlay) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(Color(0xFFF6F4EF)),
            )

            // Muted veil when item is in laundry
            if (photo.inLaundry) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EspressoInk.copy(alpha = 0.32f)),
                )
            }

            // Bottom editorial legibility gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                EspressoInk.copy(alpha = 0.88f),
                            )
                        )
                    ),
            )

            // Top-right batch selector circle OR delete button
            if (isBatchMode) {
                Surface(
                    color = if (isBatchSelected) ChampagneGold else EspressoInk.copy(alpha = 0.65f),
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, if (isBatchSelected) ChampagneGold else WarmAlabaster),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(28.dp),
                ) {
                    if (isBatchSelected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = EspressoInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            } else {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(48.dp)
                        .testTag("closet_grid_delete_${photo.id}"),
                ) {
                    Surface(
                        color = EspressoInk.copy(alpha = 0.70f),
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.closet_delete_cd),
                                tint = WarmAlabaster,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Top-left status pills: Flatlay, Laundry and/or Worn badge
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (compactGrid) 6.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (photo.isEnhancedFlatlay) {
                    Surface(
                        color = ChampagneGold.copy(alpha = 0.92f),
                        contentColor = EspressoInk,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                            )
                            if (!compactGrid) {
                                Text(
                                    text = stringResource(R.string.flatlay_short_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                if (photo.inLaundry) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondary,
                        contentColor = WarmAlabaster,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalLaundryService,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                            )
                            if (!compactGrid) {
                                Text(
                                    text = stringResource(R.string.closet_laundry_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                if (photo.wearCount > 0 && !compactGrid) {
                    Surface(
                        color = EspressoInk.copy(alpha = 0.80f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.75.dp, ChampagneGold.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = stringResource(R.string.closet_previously_worn_badge, photo.wearCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // Bottom-left garment tag, AI title & date metadata
            if (displaySettings.showLabelsAndPrice || displaySettings.showTagsOverlay) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(if (compactGrid) 8.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (displaySettings.showLabelsAndPrice) {
                        if (!compactGrid) {
                            Surface(
                                color = EspressoInk.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(0.75.dp, ChampagneGold.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = stringResource(photo.category.labelResId),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ChampagneGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }

                        if (photo.title.isNotBlank()) {
                            Text(
                                text = photo.title,
                                style = if (compactGrid) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                                color = WarmAlabaster,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (displaySettings.showTagsOverlay && photo.tags.isNotEmpty() && !compactGrid) {
                        GarmentTagMiniRow(
                            tags = photo.tags,
                            maxVisible = 2,
                        )
                    }

                    if (displaySettings.showLabelsAndPrice && !compactGrid) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val dotColor = remember(photo.colorHex) {
                                runCatching { Color(android.graphics.Color.parseColor(photo.colorHex)) }.getOrDefault(ChampagneGold)
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(0.75.dp, WarmAlabaster.copy(alpha = 0.8f), CircleShape),
                            )
                            Text(
                                text = photo.costPerWear?.let { cpw ->
                                    "$formattedDate · $${"%.0f".format(cpw)}/wear"
                                } ?: formattedDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmAlabaster.copy(alpha = 0.88f),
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
private fun ClosetEmptyState(
    onOpenCamera: () -> Unit,
    onImportPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_closet_empty_1796021038884),
                    contentDescription = stringResource(R.string.closet_sheet_empty_title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.closet_sheet_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.closet_sheet_empty_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onOpenCamera,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_closet_open_camera_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.closet_open_camera),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onImportPhoto,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_closet_import_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.closet_import_photo),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ClosetEmptyFilterState(
    onResetFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Default.Checkroom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.closet_empty_filter_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.closet_empty_filter_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            OutlinedButton(
                onClick = onResetFilter,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("closet_reset_filter_button"),
            ) {
                Text(
                    text = stringResource(R.string.closet_show_all_cta),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun GarmentDetailOverlay(
    onStyleToday:()->Unit,
    photo: CapturedGarmentPhoto,
    analysisState: GarmentAnalysisState,
    isEnhancingFlatlay: Boolean = false,
    onClose: () -> Unit,
    onSelectCategory: (ClothingCategory) -> Unit,
    onUpdatePricingAndRainGear: (priceAmount: Double?, isRainGear: Boolean) -> Unit,
    onToggleTag: (String) -> Unit,
    onAddCustomTag: (String) -> Unit,
    onToggleLaundry: () -> Unit,
    onAnalyze: () -> Unit,
    onEnhanceFlatlay: () -> Unit,
    onRevertFlatlay: () -> Unit,
    onDelete: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var priceInput by remember(photo.id, photo.priceAmount) {
        mutableStateOf(photo.priceAmount?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty())
    }

    val context = LocalContext.current
    val detailFile = File(photo.filePath)
    val detailModified = detailFile.lastModified()
    val imageRequest = remember(photo.filePath, photo.isEnhancedFlatlay, detailModified) {
        ImageRequest.Builder(context)
            .data(detailFile)
            .memoryCacheKey("${photo.id}_detail_${photo.isEnhancedFlatlay}_$detailModified")
            .diskCacheKey("${photo.id}_${photo.isEnhancedFlatlay}_$detailModified")
            .size(1920)
            .crossfade(true)
            .build()
    }
    val formattedDate = remember(photo.capturedAtMillis) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(photo.capturedAtMillis))
    }
    val isAnalyzing = (analysisState as? GarmentAnalysisState.Analyzing)?.garmentId == photo.id
    val analysisError = (analysisState as? GarmentAnalysisState.Error)?.message

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianSurface)
            .clickable(enabled = false, onClick = {})
            .testTag("closet_garment_detail_overlay"),
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = stringResource(R.string.closet_item_photo_cd),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 92.dp, bottom = 360.dp, start = 12.dp, end = 16.dp)
                .clip(RoundedCornerShape(24.dp)),
        )

        // Top Detail Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = photo.title.ifBlank { stringResource(photo.category.labelResId) },
                    style = MaterialTheme.typography.headlineMedium,
                    color = WarmAlabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitleMeta = buildString {
                    append(stringResource(R.string.closet_detail_captured_label, formattedDate))
                    if (photo.wearCount > 0) {
                        append(" · ")
                        append(stringResource(R.string.closet_previously_worn_badge, photo.wearCount))
                    }
                    if (photo.inLaundry) {
                        append(" · ")
                        append(stringResource(R.string.closet_laundry_badge))
                    }
                }
                Text(
                    text = subtitleMeta,
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold,
                )
            }

            Surface(
                onClick = onClose,
                color = EspressoInk.copy(alpha = 0.78f),
                shape = CircleShape,
                border = BorderStroke(0.75.dp, WarmAlabaster.copy(alpha = 0.25f)),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_close_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.closet_close_cd),
                        tint = WarmAlabaster,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Bottom Re-categorization, Tags, Laundry, Gemini Analysis & Delete Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, ObsidianSurface.copy(alpha = 0.96f))
                    )
                )
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(onStyleToday,Modifier.fillMaxWidth(),enabled=!photo.inLaundry) { Text(if(photo.inLaundry) "In laundry" else "Wear this today") }
            val metadataLine = listOf(photo.color, photo.pattern, photo.aesthetic, photo.fabric, photo.warmthLevel, photo.formality)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (metadataLine.isNotBlank()) {
                Text(
                    text = metadataLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // Pricing (Cost-Per-Wear) & Rain Gear Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { next ->
                        val cleaned = next.filter { it.isDigit() || it == '.' }
                        priceInput = cleaned
                        onUpdatePricingAndRainGear(cleaned.toDoubleOrNull(), photo.isRainGear)
                    },
                    label = {
                        Text(
                            photo.costPerWear?.let { "$/wear: $${"%.1f".format(it)}" }
                                ?: stringResource(R.string.review_price_label)
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = WarmAlabaster,
                        unfocusedTextColor = WarmAlabaster,
                        focusedBorderColor = ChampagneGold,
                        unfocusedBorderColor = WarmAlabaster.copy(alpha = 0.3f),
                        focusedLabelColor = ChampagneGold,
                        unfocusedLabelColor = WarmAlabaster.copy(alpha = 0.65f),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    onClick = { onUpdatePricingAndRainGear(priceInput.toDoubleOrNull(), !photo.isRainGear) },
                    color = if (photo.effectiveRainGear) ChampagneGold else EspressoInk,
                    contentColor = if (photo.effectiveRainGear) EspressoInk else WarmAlabaster,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (photo.effectiveRainGear) ChampagneGold else WarmAlabaster.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.testTag("detail_rain_gear_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Umbrella,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.review_rain_gear_chip),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            if (analysisError != null) {
                Text(
                    text = analysisError,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            Text(
                text = stringResource(R.string.closet_detail_category_label),
                style = MaterialTheme.typography.labelMedium,
                color = WarmAlabaster.copy(alpha = 0.75f),
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ClothingCategory.entries, key = { it.key }) { category ->
                    val selected = category == photo.category
                    Surface(
                        onClick = { onSelectCategory(category) },
                        color = if (selected) ChampagneGold else EspressoInk.copy(alpha = 0.78f),
                        contentColor = if (selected) EspressoInk else WarmAlabaster,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) ChampagneGold else WarmAlabaster.copy(alpha = 0.28f),
                        ),
                        modifier = Modifier.testTag("detail_category_${category.key}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = stringResource(category.labelResId),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            GarmentTagPickerSection(
                selectedTags = photo.tags,
                onToggleTag = onToggleTag,
                onAddCustomTag = onAddCustomTag,
            )

            // Laundry Availability Toggle
            OutlinedButton(
                onClick = onToggleLaundry,
                border = BorderStroke(
                    1.dp,
                    if (photo.inLaundry) ChampagneGold else WarmAlabaster.copy(alpha = 0.35f),
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (photo.inLaundry) ChampagneGold else WarmAlabaster,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(48.dp)
                    .testTag("detail_toggle_laundry_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.LocalLaundryService,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (photo.inLaundry) {
                            R.string.closet_detail_mark_clean
                        } else {
                            R.string.closet_detail_mark_laundry
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            // Enhanced Studio Flatlay Row (Enhance + Optional Revert to Original)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onEnhanceFlatlay,
                    enabled = !isEnhancingFlatlay && !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EspressoInk,
                        contentColor = ChampagneGold,
                    ),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("detail_enhance_flatlay_button"),
                ) {
                    if (isEnhancingFlatlay) {
                        CircularProgressIndicator(
                            color = ChampagneGold,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.flatlay_enhancing_label),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.flatlay_enhance_cta),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (photo.isEnhancedFlatlay && !photo.originalFilePath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onRevertFlatlay,
                        enabled = !isEnhancingFlatlay,
                        border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmAlabaster),
                        modifier = Modifier
                            .height(46.dp)
                            .testTag("detail_revert_flatlay_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.flatlay_revert_cta),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onAnalyze,
                    enabled = !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = EspressoInk,
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("detail_analyze_button"),
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            color = EspressoInk,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.closet_detail_analyzing),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.closet_detail_analyze_cta),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("detail_delete_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.closet_detail_delete_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
