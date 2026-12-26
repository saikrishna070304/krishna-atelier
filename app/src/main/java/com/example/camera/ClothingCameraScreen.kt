package com.example.camera
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.closet.GarmentTagPickerSection
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.WarmAlabaster
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Umbrella
import coil.request.ImageRequest
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClothingCameraScreen(
    viewModel: ClothingCameraViewModel = viewModel(factory = ClothingCameraViewModel.Factory),
    onNavigateToCloset: (() -> Unit)? = null,
    onGeminiVisionScanPending: ((CapturedGarmentPhoto) -> Unit)? = null,
) {
    if (onNavigateToCloset != null) {
        BackHandler(enabled = true) {
            onNavigateToCloset()
        }
    }

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    val importErrorText = stringResource(R.string.camera_import_error)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(30),
    ) { uri ->
        if (uri.isNotEmpty()) {
            viewModel.importBatch(uri, importErrorText)
        }
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var focusIndicatorOffset by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(focusIndicatorOffset) {
        if (focusIndicatorOffset != null) {
            delay(1100L)
            focusIndicatorOffset = null
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(2400L)
            viewModel.clearStatusMessage()
        }
    }

    val savedToastText = stringResource(R.string.camera_saved_toast)
    val captureErrorText = stringResource(R.string.camera_capture_error)
    val initErrorText = stringResource(R.string.camera_init_error)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianSurface),
    ) {
        if (hasCameraPermission) {
            ClothingCameraPreview(
                lensFacing = uiState.lensFacing,
                flashSetting = uiState.flashSetting,
                onImageCaptureReady = { imageCapture = it },
                onCameraError = { viewModel.onCameraError(it) },
                onTapFocusPoint = { x, y -> focusIndicatorOffset = Offset(x, y) },
                fallbackInitError = initErrorText,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("camera_preview_view"),
            )

            // Editorial vignette scrims for top/bottom legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianSurface.copy(alpha = 0.78f),
                                Color.Transparent,
                            )
                        )
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(256.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ObsidianSurface.copy(alpha = 0.90f),
                            )
                        )
                    ),
            )

            // Garment framing guide overlay
            GarmentFramingOverlay(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 148.dp),
            )

            // Tap-to-focus ring indicator
            focusIndicatorOffset?.let { point ->
                val ringRadiusPx = with(LocalDensity.current) { 30.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (point.x - ringRadiusPx).roundToInt(),
                                y = (point.y - ringRadiusPx).roundToInt(),
                            )
                        }
                        .size(60.dp)
                        .border(1.5.dp, ChampagneGold, CircleShape),
                )
            }

            // Top Studio HUD
            CameraTopBar(
                flashSetting = uiState.flashSetting,
                savedCount = uiState.savedPhotos.size,
                onBack = onNavigateToCloset,
                onToggleFlash = viewModel::cycleFlash,
                onFlipCamera = viewModel::toggleLensFacing,
                onOpenCloset = {
                    if (onNavigateToCloset != null) {
                        onNavigateToCloset()
                    } else {
                        viewModel.setShowClosetSheet(true)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )

            // Framing hint pill + Bottom Control Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    color = EspressoInk.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.75.dp, ChampagneGold.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = stringResource(R.string.camera_framing_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = WarmAlabaster.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                CategorySelectorRow(
                    selectedCategory = uiState.selectedCategory,
                    onSelectCategory = viewModel::selectCategory,
                )

                Spacer(modifier = Modifier.height(18.dp))

                CameraBottomControls(
                    isCapturing = uiState.isCapturing,
                    latestPhoto = uiState.savedPhotos.firstOrNull(),
                    savedCount = uiState.savedPhotos.size,
                    onOpenGalleryPicker = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCaptureClick = {
                        val captureUseCase = imageCapture
                        if (captureUseCase == null) {
                            viewModel.onCaptureFailed(initErrorText)
                        } else if (!uiState.isCapturing) {
                            viewModel.onCaptureStarted()
                            val pendingFile = viewModel.createPendingCaptureFile()
                            captureGarmentPhoto(
                                context = context,
                                imageCapture = captureUseCase,
                                outputFile = pendingFile,
                                onSaved = { savedFile -> viewModel.onPhotoCaptured(savedFile) },
                                onError = { viewModel.onCaptureFailed(captureErrorText) },
                            )
                        }
                    },
                    onOpenCloset = {
                        if (onNavigateToCloset != null) {
                            onNavigateToCloset()
                        } else {
                            viewModel.setShowClosetSheet(true)
                        }
                    },
                )
            }
        } else {
            CameraPermissionView(
                permissionRequestedOnce = permissionRequestedOnce,
                savedCount = uiState.savedPhotos.size,
                onBack = onNavigateToCloset,
                onRequestPermission = {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                },
                onOpenSettings = {
                    val settingsIntent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(settingsIntent)
                },
                onPickFromGallery = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onOpenCloset = {
                    if (onNavigateToCloset != null) {
                        onNavigateToCloset()
                    } else {
                        viewModel.setShowClosetSheet(true)
                    }
                },
            )
        }

        // Transient status or error toast pill
        val bannerText = uiState.errorMessage ?: uiState.statusMessage
        val isErrorBanner = uiState.errorMessage != null
        AnimatedVisibility(
            visible = bannerText != null && uiState.pendingReviewPhoto == null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp, start = 20.dp, end = 20.dp),
        ) {
            if (bannerText != null) {
                Surface(
                    color = if (isErrorBanner) MaterialTheme.colorScheme.error else EspressoInk.copy(alpha = 0.92f),
                    contentColor = if (isErrorBanner) MaterialTheme.colorScheme.onError else ChampagneGold,
                    shape = RoundedCornerShape(16.dp),
                    border = if (isErrorBanner) null else BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clickable {
                            viewModel.clearErrorMessage()
                            viewModel.clearStatusMessage()
                        }
                        .testTag("camera_status_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (isErrorBanner) Icons.Default.Close else Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // Full-screen captured garment review overlay
        val pendingPhoto = uiState.pendingReviewPhoto
        AnimatedVisibility(
            visible = pendingPhoto != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (pendingPhoto != null) {
                GarmentReviewOverlay(
                    photo = pendingPhoto, vm = viewModel, state = uiState,
                    isLocalScan = uiState.isLocalScan,
                    isSaving = uiState.isSavingPiece,
                    onSwitchPreview = if (uiState.cleanedPath != null) viewModel::switchPreview else null,
                    onColorChange = viewModel::changePendingColor,
                    isVisionScanning = uiState.isScanningPending,
                    isEnhancingFlatlay = uiState.isEnhancingFlatlay,
                    scanMessage = uiState.pendingScanMessage,
                    onSelectCategory = viewModel::selectCategory,
                    onUpdateDetails = viewModel::updatePendingDetails,
                    onToggleTag = viewModel::togglePendingTag,
                    onAddCustomTag = viewModel::addCustomPendingTag,
                    onGeminiVisionScan = if (onGeminiVisionScanPending != null) {
                        { onGeminiVisionScanPending(pendingPhoto) }
                    } else {
                        null
                    },
                    onEnhanceFlatlay = if (onGeminiVisionScanPending != null) viewModel::enhancePendingFlatlay else null,
                    onRetake = viewModel::discardPendingPhoto,
                    onSave = { viewModel.commitPendingPhoto(savedToastText) },
                )
            }
        }

        // Fullscreen single photo inspection overlay
        val inspected = uiState.inspectedPhoto
        AnimatedVisibility(
            visible = inspected != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (inspected != null) {
                GarmentInspectOverlay(
                    photo = inspected,
                    onClose = { viewModel.inspectPhoto(null) },
                    onDelete = { viewModel.deleteSavedPhoto(inspected) },
                )
            }
        }

        // Captured Closet Bottom Sheet
        if (uiState.showClosetSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { viewModel.setShowClosetSheet(false) },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                CapturedClosetSheetContent(
                    photos = uiState.savedPhotos,
                    onInspectPhoto = { photo ->
                        viewModel.setShowClosetSheet(false)
                        viewModel.inspectPhoto(photo)
                    },
                    onDeletePhoto = viewModel::deleteSavedPhoto,
                )
            }
        }
    }
}

@Composable
private fun CameraTopBar(
    flashSetting: CameraFlashSetting,
    savedCount: Int,
    onBack: (() -> Unit)?,
    onToggleFlash: () -> Unit,
    onFlipCamera: () -> Unit,
    onOpenCloset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val flashIcon = when (flashSetting) {
        CameraFlashSetting.OFF -> Icons.Default.FlashOff
        CameraFlashSetting.AUTO -> Icons.Default.FlashAuto
        CameraFlashSetting.ON -> Icons.Default.FlashOn
    }
    val flashContentDesc = when (flashSetting) {
        CameraFlashSetting.OFF -> stringResource(R.string.camera_flash_off_cd)
        CameraFlashSetting.AUTO -> stringResource(R.string.camera_flash_auto_cd)
        CameraFlashSetting.ON -> stringResource(R.string.camera_flash_on_cd)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onBack != null) {
                StudioIconButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.closet_back_to_closet_cd),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    activeTint = WarmAlabaster,
                    modifier = Modifier.testTag("camera_back_to_closet_button"),
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = WarmAlabaster,
                )
                Text(
                    text = stringResource(R.string.camera_studio_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onOpenCloset,
                color = EspressoInk.copy(alpha = 0.72f),
                contentColor = WarmAlabaster,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("closet_count_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Checkroom,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (savedCount == 1) {
                            stringResource(R.string.closet_pieces_count_one)
                        } else {
                            stringResource(R.string.closet_pieces_count_many, savedCount)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            StudioIconButton(
                onClick = onToggleFlash,
                contentDescription = flashContentDesc,
                icon = flashIcon,
                activeTint = if (flashSetting == CameraFlashSetting.OFF) WarmAlabaster else ChampagneGold,
                modifier = Modifier.testTag("flash_toggle_button"),
            )

            StudioIconButton(
                onClick = onFlipCamera,
                contentDescription = stringResource(R.string.camera_flip_cd),
                icon = Icons.Default.Cameraswitch,
                activeTint = WarmAlabaster,
                modifier = Modifier.testTag("camera_flip_button"),
            )
        }
    }
}

@Composable
private fun StudioIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    activeTint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = EspressoInk.copy(alpha = 0.68f),
        shape = CircleShape,
        border = BorderStroke(0.75.dp, WarmAlabaster.copy(alpha = 0.22f)),
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = activeTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun GarmentFramingOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cornerLength = 28.dp.toPx()
        val strokeWidth = 2.dp.toPx()
        val guideColor = ChampagneGold.copy(alpha = 0.72f)
        val w = size.width
        val h = size.height

        // Top-left bracket
        drawLine(guideColor, Offset(0f, 0f), Offset(cornerLength, 0f), strokeWidth, StrokeCap.Round)
        drawLine(guideColor, Offset(0f, 0f), Offset(0f, cornerLength), strokeWidth, StrokeCap.Round)
        // Top-right bracket
        drawLine(guideColor, Offset(w, 0f), Offset(w - cornerLength, 0f), strokeWidth, StrokeCap.Round)
        drawLine(guideColor, Offset(w, 0f), Offset(w, cornerLength), strokeWidth, StrokeCap.Round)
        // Bottom-left bracket
        drawLine(guideColor, Offset(0f, h), Offset(cornerLength, h), strokeWidth, StrokeCap.Round)
        drawLine(guideColor, Offset(0f, h), Offset(0f, h - cornerLength), strokeWidth, StrokeCap.Round)
        // Bottom-right bracket
        drawLine(guideColor, Offset(w, h), Offset(w - cornerLength, h), strokeWidth, StrokeCap.Round)
        drawLine(guideColor, Offset(w, h), Offset(w, h - cornerLength), strokeWidth, StrokeCap.Round)
    }
}

@Composable
private fun CategorySelectorRow(
    selectedCategory: ClothingCategory,
    onSelectCategory: (ClothingCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ClothingCategory.entries, key = { it.key }) { category ->
            val selected = category == selectedCategory
            Surface(
                onClick = { onSelectCategory(category) },
                color = if (selected) ChampagneGold else EspressoInk.copy(alpha = 0.72f),
                contentColor = if (selected) EspressoInk else WarmAlabaster,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) ChampagneGold else WarmAlabaster.copy(alpha = 0.25f),
                ),
                modifier = Modifier.testTag("category_chip_${category.key}"),
            ) {
                Text(
                    text = stringResource(category.labelResId),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun CameraBottomControls(
    isCapturing: Boolean,
    latestPhoto: CapturedGarmentPhoto?,
    savedCount: Int,
    onOpenGalleryPicker: () -> Unit,
    onCaptureClick: () -> Unit,
    onOpenCloset: () -> Unit,
) {
    val shutterScale by animateFloatAsState(
        targetValue = if (isCapturing) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "shutter_scale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: Zero-permission Android Photo Picker
        Surface(
            onClick = onOpenGalleryPicker,
            color = EspressoInk.copy(alpha = 0.75f),
            shape = CircleShape,
            border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.28f)),
            modifier = Modifier
                .size(54.dp)
                .testTag("gallery_picker_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = stringResource(R.string.camera_gallery_cd),
                    tint = WarmAlabaster,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // Center: Editorial Tactile Shutter Button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(82.dp)
                .scale(shutterScale)
                .clip(CircleShape)
                .border(3.dp, WarmAlabaster, CircleShape)
                .clickable(enabled = !isCapturing, onClick = onCaptureClick)
                .padding(7.dp)
                .testTag("shutter_button"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(if (isCapturing) ChampagneGold else WarmAlabaster),
                contentAlignment = Alignment.Center,
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        color = EspressoInk,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = stringResource(R.string.camera_shutter_cd),
                        tint = EspressoInk,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        // Right: Captured Closet Thumbnail Button
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(EspressoInk.copy(alpha = 0.75f))
                .border(1.25.dp, ChampagneGold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenCloset)
                .testTag("recent_closet_thumbnail"),
            contentAlignment = Alignment.Center,
        ) {
            if (latestPhoto != null) {
                AsyncImage(
                    model = File(latestPhoto.filePath),
                    contentDescription = stringResource(R.string.camera_closet_badge_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (savedCount > 1) {
                    Surface(
                        color = EspressoInk.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(topStart = 8.dp),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) {
                        Text(
                            text = savedCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Default.Checkroom,
                    contentDescription = stringResource(R.string.camera_closet_badge_cd),
                    tint = ChampagneGold,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

private val reviewPalette = listOf(
    "Black" to "#1D1D20", "White" to "#F9F9F6", "Gray" to "#87888B",
    "Navy" to "#1B3158", "Blue" to "#3978BB", "Sky blue" to "#91C3DA",
    "Beige" to "#D9C5A2", "Brown" to "#81553E", "Olive" to "#747843",
    "Green" to "#257452", "Teal" to "#1F8884", "Red" to "#C13934",
    "Burgundy" to "#792B3D", "Pink" to "#EA92B2", "Purple" to "#86589B",
    "Orange" to "#E57936", "Yellow" to "#E2B238",
)

@Composable
internal fun GarmentReviewOverlay(
    vm: ClothingCameraViewModel,
    state: ClothingCameraUiState,
    photo: CapturedGarmentPhoto,
    isLocalScan: Boolean,
    isSaving: Boolean,
    onSwitchPreview: (() -> Unit)?,
    onColorChange: (String, String) -> Unit,
    isVisionScanning: Boolean = false,
    isEnhancingFlatlay: Boolean = false,
    scanMessage: String? = null,
    onSelectCategory: (ClothingCategory) -> Unit,
    onUpdateDetails: (title: String, priceAmount: Double?, isRainGear: Boolean) -> Unit = { _, _, _ -> },
    onToggleTag: (String) -> Unit,
    onAddCustomTag: (String) -> Unit,
    onGeminiVisionScan: (() -> Unit)? = null,
    onEnhanceFlatlay: (() -> Unit)? = null,
    onRetake: () -> Unit,
    onSave: () -> Unit,
) {
    val working = isLocalScan || isSaving || isVisionScanning || isEnhancingFlatlay
    var brush by remember(photo.id) { mutableStateOf(false) }
    if (brush) Brush(photo, vm) { brush = false }
    BackHandler { if (!working) vm.cancelQueue() }

    val titleText = photo.title
    val swatchColor = remember(photo.colorHex) {
        runCatching { Color(android.graphics.Color.parseColor(photo.colorHex)) }.getOrDefault(ChampagneGold)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianSurface)
            .testTag("garment_review_overlay"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Review Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.remainingImports > 0) "Review · ${state.remainingImports + 1} left" else stringResource(R.string.camera_review_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarmAlabaster,
                    )
                    if (!scanMessage.isNullOrBlank()) {
                        Text(
                            text = scanMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                StudioIconButton(
                    onClick = { if (!working) vm.cancelQueue() },
                    contentDescription = "Close review and discard queue",
                    icon = Icons.Default.Close,
                    activeTint = WarmAlabaster,
                    modifier = Modifier.testTag("review_close_button"),
                )
            }

            if (isLocalScan || isSaving) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(color = ChampagneGold)
                        Text(if (isSaving) "Saving your piece…" else "Separating the garment from its background…",
                            style = MaterialTheme.typography.bodyMedium, color = WarmAlabaster)
                    }
                }
            } else Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val reviewContext = LocalContext.current
                val previewFile = File(photo.filePath)
                val previewModified = previewFile.lastModified()
                val previewRequest = remember(photo.filePath, photo.isEnhancedFlatlay, previewModified) {
                    ImageRequest.Builder(reviewContext)
                        .data(previewFile)
                        .memoryCacheKey("${photo.id}_${photo.isEnhancedFlatlay}_$previewModified")
                        .diskCacheKey("${photo.id}_${photo.isEnhancedFlatlay}_$previewModified")
                        .crossfade(true)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(256.dp)
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(EspressoInk),
                ) {
                    AsyncImage(
                        model = previewRequest,
                        contentDescription = stringResource(R.string.camera_review_image_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (photo.isEnhancedFlatlay) {
                        Surface(
                            color = ChampagneGold,
                            contentColor = EspressoInk,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(R.string.flatlay_enhanced_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    // Detected Color Swatch Pill
                    Surface(
                        color = EspressoInk.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.75.dp, ChampagneGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(0.75.dp, WarmAlabaster.copy(alpha = 0.7f), CircleShape),
                            )
                            Text(
                                text = listOf(photo.color.ifBlank { photo.colorHex }, photo.warmthLevel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmAlabaster,
                            )
                        }
                    }
                }

                state.savedPhotos.firstOrNull { it.id==state.duplicateOf }?.let { match ->
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        coil.compose.AsyncImage(java.io.File(photo.filePath),"New photo",Modifier.size(70.dp))
                        coil.compose.AsyncImage(java.io.File(match.filePath),"Saved photo",Modifier.size(70.dp))
                        Text("Possible duplicate • New / saved\n"+match.displayTitle,color=ChampagneGold,style=MaterialTheme.typography.labelMedium)
                    }
                }
                if (onSwitchPreview != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Clean background", "Original").forEachIndexed { index, label ->
                            val selected = photo.isEnhancedFlatlay == (index == 0)
                            Surface(
                                onClick = { if (!selected) onSwitchPreview() },
                                enabled = !working,
                                color = if (selected) ChampagneGold else EspressoInk,
                                contentColor = if (selected) EspressoInk else WarmAlabaster,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("review_view_$index"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                CategorySelectorRow(selectedCategory = photo.category, onSelectCategory = onSelectCategory)
                Text(
                    text = "Color · ${photo.color.ifBlank { "Choose a shade" }}",
                    color = WarmAlabaster,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    items(reviewPalette) { (name, hex) ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(48.dp)
                                .clickable { onColorChange(name, hex) }
                                .semantics { contentDescription = name }
                                .testTag("shade_$name"),
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(hex)))
                                .border(if (photo.colorHex == hex) 3.dp else 1.dp,
                                    if (photo.colorHex == hex) ChampagneGold else WarmAlabaster.copy(alpha = .55f), CircleShape))
                        }
                    }
                }

                OutlinedButton({ brush = true }, Modifier.padding(horizontal=20.dp).fillMaxWidth()
                    .testTag("brush_button"), enabled = !working) { Text("Refine edges & straighten") }
                // Editable garment name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { next ->
                            onUpdateDetails(next, photo.priceAmount, photo.isRainGear)
                        },
                        label = { Text(stringResource(R.string.review_garment_name_label)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = WarmAlabaster,
                            unfocusedTextColor = WarmAlabaster,
                            focusedBorderColor = ChampagneGold,
                            unfocusedBorderColor = WarmAlabaster.copy(alpha = 0.35f),
                            focusedLabelColor = ChampagneGold,
                            unfocusedLabelColor = WarmAlabaster.copy(alpha = 0.65f),
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.45f)
                            .testTag("review_title_input"),
                    )
                }

                // Rain Gear Toggle Chip + Fabric/Formality Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            onUpdateDetails(titleText, photo.priceAmount, !photo.isRainGear)
                        },
                        color = if (photo.effectiveRainGear) ChampagneGold else EspressoInk,
                        contentColor = if (photo.effectiveRainGear) EspressoInk else WarmAlabaster,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (photo.effectiveRainGear) ChampagneGold else WarmAlabaster.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier.testTag("review_rain_gear_toggle"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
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

                    val extraMeta = listOf(photo.fabric, photo.formality).filter { it.isNotBlank() }.joinToString(" · ")
                    if (extraMeta.isNotBlank()) {
                        Text(
                            text = extraMeta,
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmAlabaster.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Column(Modifier.padding(horizontal=20.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Visual estimates · Check the care label for fabric", style=MaterialTheme.typography.labelSmall, color=ChampagneGold)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(photo.pattern, { vm.details(it,photo.aesthetic,photo.fabric) },
                            Modifier.weight(1f), singleLine=true,label={Text("Pattern")})
                        OutlinedTextField(photo.aesthetic, { vm.details(photo.pattern,it,photo.fabric) },
                            Modifier.weight(1f), singleLine=true,label={Text("Style")})
                    }
                    OutlinedTextField(photo.fabric, { vm.details(photo.pattern,photo.aesthetic,it) },
                        Modifier.fillMaxWidth(),singleLine=true,label={Text("Fabric, if known")})
                }
                GarmentTagPickerSection(
                    selectedTags = photo.tags,
                    onToggleTag = onToggleTag,
                    onAddCustomTag = onAddCustomTag,
                )
                // Optional online tools are available after enabling Gemini.

                if (onGeminiVisionScan != null || onEnhanceFlatlay != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (onGeminiVisionScan != null) {
                            Button(
                                onClick = onGeminiVisionScan,
                                enabled = !isVisionScanning && !isEnhancingFlatlay,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold.copy(alpha = 0.18f),
                                    contentColor = ChampagneGold,
                                ),
                                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("review_gemini_vision_scan_button"),
                            ) {
                                if (isVisionScanning) {
                                    CircularProgressIndicator(
                                        color = ChampagneGold,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.review_vision_scanning),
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
                                        text = stringResource(R.string.review_vision_scan_cta),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (onEnhanceFlatlay != null) {
                            Button(
                                onClick = onEnhanceFlatlay,
                                enabled = !isEnhancingFlatlay && !isVisionScanning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold,
                                    contentColor = EspressoInk,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("review_enhance_flatlay_button"),
                            ) {
                                if (isEnhancingFlatlay) {
                                    CircularProgressIndicator(
                                        color = EspressoInk,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.flatlay_enhancing_label),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.flatlay_enhance_cta),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

            }

            // Bottom Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onRetake, enabled = !working,
                    border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmAlabaster),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("review_retake_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.remainingImports > 0) "Skip" else stringResource(R.string.camera_review_retake),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Button(
                    onClick = onSave,
                    enabled = !working,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = EspressoInk,
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                        .testTag("review_save_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.camera_review_save),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionView(
    permissionRequestedOnce: Boolean,
    savedCount: Int,
    onBack: (() -> Unit)?,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenCloset: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(EspressoInk, ObsidianSurface)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        if (onBack != null) {
            StudioIconButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.closet_back_to_closet_cd),
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                activeTint = WarmAlabaster,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .testTag("permission_back_to_closet_button"),
            )
        }

        if (savedCount > 0) {
            Surface(
                onClick = onOpenCloset,
                color = EspressoInk,
                contentColor = WarmAlabaster,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("permission_closet_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Checkroom,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (savedCount == 1) {
                            stringResource(R.string.closet_pieces_count_one)
                        } else {
                            stringResource(R.string.closet_pieces_count_many, savedCount)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                color = ChampagneGold.copy(alpha = 0.14f),
                shape = CircleShape,
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                modifier = Modifier.size(88.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineLarge,
                color = WarmAlabaster,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.camera_permission_body),
                style = MaterialTheme.typography.bodyLarge,
                color = WarmAlabaster.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChampagneGold,
                    contentColor = EspressoInk,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("enable_camera_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.camera_permission_cta),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (permissionRequestedOnce) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ChampagneGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_settings_button"),
                ) {
                    Text(
                        text = stringResource(R.string.camera_permission_settings_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onPickFromGallery,
                border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.28f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmAlabaster),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("permission_pick_gallery_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.camera_pick_from_gallery),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun CapturedClosetSheetContent(
    photos: List<CapturedGarmentPhoto>,
    onInspectPhoto: (CapturedGarmentPhoto) -> Unit,
    onDeletePhoto: (CapturedGarmentPhoto) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.closet_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = if (photos.size == 1) {
                    stringResource(R.string.closet_pieces_count_one)
                } else {
                    stringResource(R.string.closet_pieces_count_many, photos.size)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (photos.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.Checkroom,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.closet_sheet_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.closet_sheet_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .testTag("captured_closet_grid"),
            ) {
                items(photos, key = { it.id }) { photo ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.82f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onInspectPhoto(photo) }
                            .testTag("closet_item_${photo.id}"),
                    ) {
                        AsyncImage(
                            model = File(photo.filePath),
                            contentDescription = stringResource(R.string.closet_item_photo_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        Surface(
                            color = EspressoInk.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp),
                        ) {
                            Text(
                                text = stringResource(photo.category.labelResId),
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        IconButton(
                            onClick = { onDeletePhoto(photo) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(48.dp)
                                .testTag("delete_item_${photo.id}"),
                        ) {
                            Surface(
                                color = EspressoInk.copy(alpha = 0.72f),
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
                }
            }
        }
    }
}

@Composable
private fun GarmentInspectOverlay(
    photo: CapturedGarmentPhoto,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianSurface)
            .testTag("garment_inspect_overlay"),
    ) {
        AsyncImage(
            model = File(photo.filePath),
            contentDescription = stringResource(R.string.closet_item_photo_cd),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 84.dp, horizontal = 16.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                color = EspressoInk.copy(alpha = 0.82f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = stringResource(photo.category.labelResId),
                    style = MaterialTheme.typography.labelLarge,
                    color = ChampagneGold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioIconButton(
                    onClick = onDelete,
                    contentDescription = stringResource(R.string.closet_delete_cd),
                    icon = Icons.Default.DeleteOutline,
                    activeTint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("inspect_delete_button"),
                )
                StudioIconButton(
                    onClick = onClose,
                    contentDescription = stringResource(R.string.closet_close_cd),
                    icon = Icons.Default.Close,
                    activeTint = WarmAlabaster,
                    modifier = Modifier.testTag("inspect_close_button"),
                )
            }
        }
    }
}
