package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AnalyzedGarmentMetadata
import com.example.ai.GeminiClient
import com.example.ai.GeminiSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val TAG = "ClothingCameraVM"

class ClothingCameraViewModel(
    private val storage: ClothingPhotoStorage,
    private val settingsStore: GeminiSettingsStore,
    private val geminiClient: GeminiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ClothingCameraUiState(autoLaundryWorn = settingsStore.autoLaundryWorn.value)
    )
    val uiState: StateFlow<ClothingCameraUiState> = _uiState.asStateFlow()

    init {
        refreshSavedPhotos()
    }

    fun createPendingCaptureFile(): File = storage.createPendingCaptureFile()

    fun toggleLensFacing() {
        _uiState.update { state ->
            val nextLens = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            state.copy(lensFacing = nextLens, errorMessage = null)
        }
    }

    fun cycleFlash() {
        _uiState.update { state ->
            state.copy(flashSetting = state.flashSetting.next())
        }
    }

    fun selectCategory(category: ClothingCategory) {
        _uiState.update { state ->
            val updatedPending = state.pendingReviewPhoto?.let { it.relabel(category = category) }
            state.copy(
                selectedCategory = category,
                pendingReviewPhoto = updatedPending,
            )
        }
    }

    private fun CapturedGarmentPhoto.relabel(
        category: ClothingCategory = this.category,
        color: String = this.color,
        hex: String = this.colorHex,
    ): CapturedGarmentPhoto {
        val autoTitle = title.isBlank() || title == GarmentImageScanner.title(this.color, this.category)
        return copy(category = category, color = color, colorHex = hex,
            title = if (autoTitle) GarmentImageScanner.title(color, category) else title)
    }

    fun changePendingColor(name: String, hex: String) {
        _uiState.update { it.copy(pendingReviewPhoto = it.pendingReviewPhoto?.relabel(color = name, hex = hex)) }
    }

    fun switchPreview() {
        _uiState.update { state ->
            val photo = state.pendingReviewPhoto ?: return@update state
            val original = state.sourcePath ?: return@update state
            val clean = state.cleanedPath ?: return@update state
            val useClean = photo.filePath == original
            state.copy(pendingReviewPhoto = photo.copy(
                filePath = if (useClean) clean else original,
                originalFilePath = if (useClean) original else null,
                isEnhancedFlatlay = useClean,
            ))
        }
    }

    fun onCaptureStarted() {
        _uiState.update { it.copy(isCapturing = true, errorMessage = null) }
    }

    internal var lastMask: FloatArray? = null
    internal var lastRotation = 0f

    internal fun applyMask(mask: FloatArray, angle: Float) {
        val state = _uiState.value
        val source = state.sourcePath ?: return
        val photo = state.pendingReviewPhoto ?: return
        _uiState.update { it.copy(isLocalScan = true) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val bitmap = requireNotNull(LocalCutout.decode(File(source)))
                    try {
                        val output = requireNotNull(LocalCutout.render(bitmap,photo.category,mask,angle,true)).first
                        try {
                            storage.saveEnhancedFlatlayForPending(photo.copy(filePath=source,originalFilePath=null), output)
                                .copy(signature=Texture.signature(output))
                        } finally { output.recycle() }
                    } finally { bitmap.recycle() }
                }
                if (_uiState.value.pendingReviewPhoto?.id != photo.id) {
                    storage.discardFile(result.filePath)
                    return@launch
                }
                lastMask = mask
                lastRotation = angle
                _uiState.update { it.copy(isLocalScan=false, pendingReviewPhoto=result,cleanedPath=result.filePath,
                    pendingScanMessage="Edges updated · Check the preview") }
                state.cleanedPath?.takeIf { it != result.filePath }?.let { storage.discardFile(it) }
            } catch (e: Exception) {
                _uiState.update { if (it.pendingReviewPhoto?.id == photo.id) it.copy(isLocalScan=false,
                    pendingScanMessage="Could not apply this mask. Restore more of the garment.") else it }
            }
        }
    }

    fun details(pattern:String, style:String, material:String) {
        _uiState.update { it.copy(pendingReviewPhoto=it.pendingReviewPhoto?.copy(
            pattern=pattern.take(40), aesthetic=style.take(40), fabric=material.take(40))) }
    }

    fun onPhotoCaptured(file: File) {
        lastMask = null
        lastRotation = 0f
        val currentCategory = if (queue.isNotEmpty() || inBatch) ClothingCategory.TOP else _uiState.value.selectedCategory
        val pending = CapturedGarmentPhoto(
            id = file.nameWithoutExtension,
            filePath = file.absolutePath,
            category = currentCategory,
            capturedAtMillis = System.currentTimeMillis(),
        )
        _uiState.update {
            it.copy(
                isCapturing = false,
                pendingReviewPhoto = pending,
                duplicateOf = null,
                pendingScanMessage = "Scanning on this device…",
                isLocalScan = true,
                cleanedPath = null,
                sourcePath = file.absolutePath,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val (scan, cleaned) = storage.scan(file, currentCategory)
                if (_uiState.value.pendingReviewPhoto?.id != pending.id) {
                    cleaned?.delete()
                    return@launch
                }
                val scanned = pending.copy(
                    category = scan.suggestedCategory,
                    colorHex = scan.dominantColorHex,
                    color = scan.dominantColorName,
                    title = scan.suggestedTitle,
                    pattern = scan.pattern, aesthetic = scan.style, fabric = scan.material,
                    signature = scan.signature,
                    filePath = cleaned?.absolutePath ?: pending.filePath,
                    originalFilePath = if (cleaned != null) pending.filePath else null,
                    isEnhancedFlatlay = cleaned != null,
                )
                val duplicate = storage.duplicate(scanned,_uiState.value.savedPhotos)
                if (_uiState.value.pendingReviewPhoto?.id != pending.id) { cleaned?.delete(); return@launch }
                _uiState.update { it.copy(
                    pendingReviewPhoto = scanned,
                    duplicateOf = duplicate,
                    isLocalScan = false,
                    cleanedPath = cleaned?.absolutePath,
                    pendingScanMessage = if (cleaned != null) "Scanned on device · Check the details"
                        else "Background unclear · Original kept",
                ) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { state ->
                    if (state.pendingReviewPhoto?.id != pending.id) state
                    else state.copy(isLocalScan = false, pendingScanMessage = "Scan unavailable · Review manually")
                }
            }
        }
    }

    fun updatePendingDetails(
        title: String,
        priceAmount: Double?,
        isRainGear: Boolean,
    ) {
        _uiState.update { state ->
            val pending = state.pendingReviewPhoto ?: return@update state
            state.copy(
                pendingReviewPhoto = pending.copy(
                    title = title,
                    priceAmount = priceAmount,
                    isRainGear = isRainGear,
                )
            )
        }
    }

    fun setPendingVisionScanning(scanning: Boolean, message: String? = null) {
        _uiState.update {
            it.copy(
                isScanningPending = scanning,
                pendingScanMessage = message ?: it.pendingScanMessage,
            )
        }
    }

    fun applyPendingVisionMetadata(metadata: AnalyzedGarmentMetadata) {
        _uiState.update { state ->
            val pending = state.pendingReviewPhoto ?: return@update state
            val detectedCategory = if (metadata.categoryKey.isNotBlank()) {
                ClothingCategory.fromKey(metadata.categoryKey)
            } else {
                pending.category
            }
            val mergedTags = (pending.tags + metadata.suggestedTags)
                .map { GarmentTagPresets.normalize(it) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(12)
            state.copy(
                isScanningPending = false,
                pendingScanMessage = "Gemini Vision tagged: ${metadata.title}",
                pendingReviewPhoto = pending.copy(
                    category = detectedCategory,
                    title = metadata.title.ifBlank { pending.title },
                    color = metadata.color.ifBlank { pending.color },
                    colorHex = metadata.colorHex.takeIf { it.startsWith("#") && it.length == 7 } ?: pending.colorHex,
                    pattern = metadata.pattern.ifBlank { pending.pattern },
                    aesthetic = metadata.aesthetic.ifBlank { pending.aesthetic },
                    fabric = metadata.fabric.ifBlank { pending.fabric },
                    warmthLevel = metadata.warmthLevel.ifBlank { pending.warmthLevel },
                    formality = metadata.formality.ifBlank { pending.formality },
                    styleNotes = metadata.styleNotes.ifBlank { pending.styleNotes },
                    isRainGear = metadata.isRainGear || pending.isRainGear,
                    tags = mergedTags,
                ),
            )
        }
    }

    fun onCaptureFailed(message: String) {
        Log.e(TAG, "Capture failed: $message")
        _uiState.update {
            it.copy(
                isCapturing = false,
                errorMessage = message,
            )
        }
    }

    fun onCameraError(message: String) {
        Log.e(TAG, "Camera initialization error: $message")
        _uiState.update { it.copy(errorMessage = message) }
    }

    private val queue = java.util.ArrayDeque<Uri>()
    private var importError = ""
    private var inBatch = false
    fun importBatch(uris: List<Uri>, fallbackErrorMessage: String) {
        if (uris.isEmpty() || _uiState.value.pendingReviewPhoto != null || _uiState.value.isCapturing) return
        importError = fallbackErrorMessage
        inBatch = uris.size > 1
        queue.addAll(uris.take(30))
        nextPhoto()
    }
    fun cancelQueue() {
        queue.clear()
        inBatch = false
        _uiState.update { it.copy(remainingImports=0) }
        discardPendingPhoto()
    }
    private fun nextPhoto() {
        val uri = queue.poll() ?: run { inBatch=false; return }
        _uiState.update { it.copy(remainingImports=queue.size) }
        importPhotoFromPicker(uri, importError)
    }

    fun importPhotoFromPicker(uri: Uri, fallbackErrorMessage: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true, errorMessage = null) }
            try {
                val importedFile = storage.importFromUri(uri)
                onPhotoCaptured(importedFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import photo from picker", e)
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        errorMessage = fallbackErrorMessage,
                        statusMessage = "Choose a valid garment photo under 48 MB.",
                    )
                }
                nextPhoto()
            }
        }
    }

    fun togglePendingTag(rawTag: String) {
        val tag = GarmentTagPresets.normalize(rawTag)
        if (tag.isBlank()) return
        _uiState.update { state ->
            val pending = state.pendingReviewPhoto ?: return@update state
            val updatedTags = if (tag in pending.tags) {
                pending.tags - tag
            } else {
                (pending.tags + tag).distinct().take(12)
            }
            state.copy(pendingReviewPhoto = pending.copy(tags = updatedTags))
        }
    }

    fun addCustomPendingTag(rawTag: String) {
        val tag = GarmentTagPresets.normalize(rawTag)
        if (tag.isBlank()) return
        _uiState.update { state ->
            val pending = state.pendingReviewPhoto ?: return@update state
            if (tag in pending.tags) return@update state
            state.copy(pendingReviewPhoto = pending.copy(tags = (pending.tags + tag).take(12)))
        }
    }

    fun commitPendingPhoto(savedConfirmation: String) {
        val stateAtSave = _uiState.value
        val pending = stateAtSave.pendingReviewPhoto ?: return
        if (stateAtSave.isSavingPiece || stateAtSave.isLocalScan || stateAtSave.isScanningPending || stateAtSave.isEnhancingFlatlay) return
        _uiState.update { it.copy(isSavingPiece = true) }
        viewModelScope.launch {
            try {
                val committed = storage.commitPendingPhoto(pending)
                stateAtSave.cleanedPath?.takeIf { it != pending.filePath }?.let { storage.discardFile(it) }
                _uiState.update { state ->
                    state.copy(
                        pendingReviewPhoto = null,
                        isSavingPiece = false,
                        sourcePath = null,
                        cleanedPath = null,
                        pendingScanMessage = null,
                        isScanningPending = false,
                        savedPhotos = listOf(committed) + state.savedPhotos,
                        statusMessage = savedConfirmation,
                        errorMessage = null,
                    )
                }
                nextPhoto()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save captured garment photo", e)
                _uiState.update {
                    it.copy(isSavingPiece = false, pendingScanMessage = "Could not save. Check storage and try again.")
                }
            }
        }
    }

    fun discardPendingPhoto() {
        val state = _uiState.value
        if (state.isSavingPiece) return
        val pending = state.pendingReviewPhoto ?: return
        _uiState.update { it.copy(pendingReviewPhoto = null, pendingScanMessage = null,
            isLocalScan = false, isScanningPending = false, cleanedPath = null, sourcePath = null) }
        viewModelScope.launch {
            setOfNotNull(pending.filePath, pending.originalFilePath, state.cleanedPath).forEach { storage.discardFile(it) }
        }
        nextPhoto()
    }

    fun deleteSavedPhoto(photo: CapturedGarmentPhoto) {
        viewModelScope.launch {
            if (!runCatching { storage.deleteSavedPhoto(photo) }.getOrDefault(false)) {
                setStatusBanner("Could not finish deleting the piece. Please check your closet.")
                refreshSavedPhotos()
                return@launch
            }
            _uiState.update { state ->
                val remaining = state.savedPhotos.filterNot { it.id == photo.id }
                val updatedInspected = if (state.inspectedPhoto?.id == photo.id) null else state.inspectedPhoto
                val activeTagStillExists = state.activeFilterTag == null ||
                    remaining.any { state.activeFilterTag in it.tags }
                state.copy(
                    savedPhotos = remaining,
                    deletedPhotos = state.deletedPhotos + photo,
                    selectedBatchIds = state.selectedBatchIds - photo.id,
                    inspectedPhoto = updatedInspected,
                    activeFilterTag = if (activeTagStillExists) state.activeFilterTag else null,
                )
            }
        }
    }

    fun setFilterCategory(category: ClothingCategory?) {
        _uiState.update { it.copy(activeFilterCategory = category) }
    }

    fun setFilterTag(tag: String?) {
        _uiState.update { state ->
            val next = if (state.activeFilterTag == tag) null else tag
            state.copy(activeFilterTag = next)
        }
    }

    fun searchCloset(query: String) {
        _uiState.update { it.copy(searchQuery = query.take(100)) }
    }

    fun clearAllFilters() {
        _uiState.update {
            it.copy(
                activeFilterCategory = null,
                searchQuery = "",
                activeFilterTag = null,
                hideLaundryItems = false,
            )
        }
    }

    fun toggleHideLaundry() {
        _uiState.update { it.copy(hideLaundryItems = !it.hideLaundryItems) }
    }

    fun setAutoLaundryWorn(enabled: Boolean) {
        settingsStore.setAutoLaundryWorn(enabled)
        _uiState.update { it.copy(autoLaundryWorn = enabled) }
    }

    fun washAllLaundry(confirmationMessage: String) {
        val laundryItems = _uiState.value.savedPhotos.filter { it.inLaundry }
        if (laundryItems.isEmpty()) return
        viewModelScope.launch {
            try {
                val updatedMap = storage.batchUpdateLaundry(laundryItems, inLaundry = false)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { updatedMap[it.id] ?: it },
                        inspectedPhoto = state.inspectedPhoto?.let { updatedMap[it.id] ?: it },
                        hideLaundryItems = false,
                        statusMessage = confirmationMessage,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to wash all laundry items", e)
            }
        }
    }

    fun toggleBatchMode() {
        _uiState.update { state ->
            val entering = !state.isBatchMode
            state.copy(
                isBatchMode = entering,
                selectedBatchIds = emptySet(),
            )
        }
    }

    fun toggleBatchSelection(photoId: String) {
        _uiState.update { state ->
            val next = if (photoId in state.selectedBatchIds) {
                state.selectedBatchIds - photoId
            } else {
                state.selectedBatchIds + photoId
            }
            state.copy(selectedBatchIds = next)
        }
    }

    fun selectAllFilteredForBatch() {
        _uiState.update { state ->
            val filteredIds = state.filteredPhotos.map { it.id }.toSet()
            val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in state.selectedBatchIds }
            state.copy(
                selectedBatchIds = if (allSelected) emptySet() else filteredIds,
            )
        }
    }

    fun batchAddTagToSelected(rawTag: String, confirmationFormatter: (String, Int) -> String) {
        val normalized = GarmentTagPresets.normalize(rawTag)
        if (normalized.isBlank()) return
        val selectedIds = _uiState.value.selectedBatchIds
        val targets = _uiState.value.savedPhotos.filter { it.id in selectedIds }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            try {
                val updatedMap = storage.batchAddTag(targets, normalized)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { updatedMap[it.id] ?: it },
                        statusMessage = confirmationFormatter(normalized, updatedMap.size),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to batch tag garments", e)
            }
        }
    }

    fun batchSetLaundryForSelected(inLaundry: Boolean) {
        val selectedIds = _uiState.value.selectedBatchIds
        val targets = _uiState.value.savedPhotos.filter { it.id in selectedIds }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            try {
                val updatedMap = storage.batchUpdateLaundry(targets, inLaundry)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { updatedMap[it.id] ?: it },
                        isBatchMode = false,
                        selectedBatchIds = emptySet(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to batch update laundry status", e)
            }
        }
    }

    fun toggleLaundryStatus(photo: CapturedGarmentPhoto) {
        val nextLaundry = !photo.inLaundry
        viewModelScope.launch {
            try {
                val updated = storage.updateLaundryStatus(photo, nextLaundry)
                _uiState.update { state ->
                    val updatedList = state.savedPhotos.map { if (it.id == updated.id) updated else it }
                    val updatedInspected = if (state.inspectedPhoto?.id == updated.id) updated else state.inspectedPhoto
                    val hasLaundryLeft = updatedList.any { it.inLaundry }
                    state.copy(
                        savedPhotos = updatedList,
                        inspectedPhoto = updatedInspected,
                        hideLaundryItems = if (hasLaundryLeft) state.hideLaundryItems else false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update laundry status", e)
            }
        }
    }

    fun updateSavedPhotoPricingAndRainGear(
        photo: CapturedGarmentPhoto,
        priceAmount: Double?,
        isRainGear: Boolean,
    ) {
        viewModelScope.launch {
            try {
                val updated = storage.updatePhotoPricingAndRainGear(photo, priceAmount, isRainGear)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { if (it.id == updated.id) updated else it },
                        inspectedPhoto = if (state.inspectedPhoto?.id == updated.id) updated else state.inspectedPhoto,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update garment pricing/rain gear", e)
            }
        }
    }

    fun importUserPortrait(uri: Uri, fallbackError: String) {
        if (_uiState.value.importingPortrait) return
        _uiState.update { it.copy(importingPortrait=true,errorMessage=null) }
        viewModelScope.launch {
            try {
                val path = storage.saveUserPortraitFromUri(uri)
                _uiState.update { it.copy(userPortraitPath = path, errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save user portrait", e)
                _uiState.update { it.copy(errorMessage = fallbackError) }
            } finally {
                _uiState.update { it.copy(importingPortrait=false) }
            }
        }
    }

    fun toggleSortOrder() {
        _uiState.update { it.copy(sortOrder = it.sortOrder.toggled()) }
    }

    fun updateSavedPhotoCategory(photo: CapturedGarmentPhoto, newCategory: ClothingCategory) {
        if (photo.category == newCategory) return
        viewModelScope.launch {
            try {
                val updated = storage.updatePhotoCategory(photo, newCategory)
                _uiState.update { state ->
                    val updatedList = state.savedPhotos.map { item ->
                        if (item.id == photo.id) updated else item
                    }
                    val updatedInspected = if (state.inspectedPhoto?.id == photo.id) updated else state.inspectedPhoto
                    state.copy(
                        savedPhotos = updatedList,
                        inspectedPhoto = updatedInspected,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update garment category", e)
            }
        }
    }

    fun toggleSavedPhotoTag(photo: CapturedGarmentPhoto, rawTag: String) {
        val tag = GarmentTagPresets.normalize(rawTag)
        if (tag.isBlank()) return
        val nextTags = if (tag in photo.tags) {
            photo.tags - tag
        } else {
            (photo.tags + tag).distinct().take(12)
        }
        persistTagsForSavedPhoto(photo, nextTags)
    }

    fun addCustomSavedPhotoTag(photo: CapturedGarmentPhoto, rawTag: String) {
        val tag = GarmentTagPresets.normalize(rawTag)
        if (tag.isBlank() || tag in photo.tags) return
        persistTagsForSavedPhoto(photo, (photo.tags + tag).take(12))
    }

    private fun persistTagsForSavedPhoto(photo: CapturedGarmentPhoto, nextTags: List<String>) {
        viewModelScope.launch {
            try {
                val updated = storage.updatePhotoTags(photo, nextTags)
                _uiState.update { state ->
                    val updatedList = state.savedPhotos.map { item ->
                        if (item.id == photo.id) updated else item
                    }
                    val updatedInspected = if (state.inspectedPhoto?.id == photo.id) updated else state.inspectedPhoto
                    val activeTagStillExists = state.activeFilterTag == null ||
                        updatedList.any { state.activeFilterTag in it.tags }
                    state.copy(
                        savedPhotos = updatedList,
                        inspectedPhoto = updatedInspected,
                        activeFilterTag = if (activeTagStillExists) state.activeFilterTag else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update garment tags", e)
            }
        }
    }

    fun applyAnalyzedMetadata(garmentId: String, metadata: AnalyzedGarmentMetadata) {
        val target = _uiState.value.savedPhotos.firstOrNull { it.id == garmentId } ?: return
        viewModelScope.launch {
            try {
                val updated = storage.saveAnalyzedMetadata(target, metadata)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { if (it.id == updated.id) updated else it },
                        inspectedPhoto = if (state.inspectedPhoto?.id == updated.id) updated else state.inspectedPhoto,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist analyzed garment metadata", e)
            }
        }
    }

    fun markGarmentsAsWorn(garmentIds: List<String>) {
        if (garmentIds.isEmpty()) return
        val targets = _uiState.value.savedPhotos.filter { it.id in garmentIds }
        if (targets.isEmpty()) return
        val autoLaundry = _uiState.value.autoLaundryWorn
        viewModelScope.launch {
            try {
                val updatedMap = storage.markGarmentsWorn(targets, autoLaundry = autoLaundry)
                _uiState.update { state ->
                    state.copy(
                        savedPhotos = state.savedPhotos.map { updatedMap[it.id] ?: it },
                        inspectedPhoto = state.inspectedPhoto?.let { updatedMap[it.id] ?: it },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to record worn history", e)
            }
        }
    }

    suspend fun exportWardrobeMetadataJson(): JSONObject = storage.exportMetadataJson()

    suspend fun importWardrobeMetadataJson(incoming: JSONObject) {
        storage.importMetadataJson(incoming)
        val restored = storage.loadSavedPhotos()
        _uiState.update { it.copy(savedPhotos = restored, inspectedPhoto = null) }
    }

    fun setStatusBanner(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun setShowClosetSheet(show: Boolean) {
        _uiState.update { it.copy(showClosetSheet = show) }
    }

    fun inspectPhoto(photo: CapturedGarmentPhoto?) {
        _uiState.update { it.copy(inspectedPhoto = photo) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun recover(photo: CapturedGarmentPhoto) {
        viewModelScope.launch {
            runCatching { storage.recover(photo) }
                .onSuccess { refreshSavedPhotos() }
                .onFailure { setStatusBanner("Could not restore this piece.") }
        }
    }

    fun refreshSavedPhotos() {
        viewModelScope.launch {
            try {
                val photos = storage.loadSavedPhotos()
                val deleted = storage.loadSavedPhotos(deleted = true)
                val portraitPath = storage.loadUserPortraitPath()
                _uiState.update {
                    it.copy(
                        savedPhotos = photos,
                        deletedPhotos = deleted,
                        userPortraitPath = portraitPath,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load saved garment photos", e)
                setStatusBanner("Could not open your closet. Your files have been kept.")
            }
        }
    }

    fun enhancePendingFlatlay() {
        val pending = _uiState.value.pendingReviewPhoto ?: return
        if (_uiState.value.isEnhancingFlatlay) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEnhancingFlatlay = true,
                    enhancingPhotoId = pending.id,
                    pendingScanMessage = "Transforming into clean studio flatlay…",
                )
            }
            try {
                val srcBitmap = decodeBitmapForFlatlay(pending.filePath)
                    ?: throw IllegalStateException("Unable to load garment photo.")
                val enhanced = geminiClient.generateTryOnImage(
                    prompt = buildFlatlayPrompt(pending),
                    images = listOf(srcBitmap),
                )
                val updatedPending = storage.saveEnhancedFlatlayForPending(pending, enhanced)
                if (_uiState.value.pendingReviewPhoto?.id != pending.id) {
                    _uiState.update { it.copy(isEnhancingFlatlay = false, enhancingPhotoId = null) }
                    storage.discardFile(updatedPending.filePath)
                    return@launch
                }
                val previous = _uiState.value.cleanedPath
                _uiState.update {
                    it.copy(
                        isEnhancingFlatlay = false,
                        enhancingPhotoId = null,
                        pendingReviewPhoto = updatedPending,
                        cleanedPath = updatedPending.filePath,
                        pendingScanMessage = "Enhanced Studio Flatlay ready!",
                    )
                }
                if (previous != null) storage.discardFile(previous)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pending flatlay enhancement failed", e)
                _uiState.update {
                    it.copy(
                        isEnhancingFlatlay = false,
                        enhancingPhotoId = null,
                        pendingScanMessage = e.localizedMessage ?: "Flatlay enhancement failed.",
                    )
                }
            }
        }
    }

    fun enhanceSavedFlatlay(photo: CapturedGarmentPhoto) {
        if (_uiState.value.isEnhancingFlatlay) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEnhancingFlatlay = true,
                    enhancingPhotoId = photo.id,
                    errorMessage = null,
                )
            }
            try {
                val srcBitmap = decodeBitmapForFlatlay(photo.filePath)
                    ?: throw IllegalStateException("Unable to decode garment image.")
                val enhanced = geminiClient.generateTryOnImage(
                    prompt = buildFlatlayPrompt(photo),
                    images = listOf(srcBitmap),
                )
                val updated = storage.saveEnhancedFlatlayForSaved(photo, enhanced)
                _uiState.update { state ->
                    state.copy(
                        isEnhancingFlatlay = false,
                        enhancingPhotoId = null,
                        savedPhotos = state.savedPhotos.map { if (it.id == updated.id) updated else it },
                        inspectedPhoto = if (state.inspectedPhoto?.id == updated.id) updated else state.inspectedPhoto,
                        statusMessage = "Transformed \"${updated.displayTitle}\" into an Enhanced Studio Flatlay.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Saved flatlay enhancement failed", e)
                _uiState.update {
                    it.copy(
                        isEnhancingFlatlay = false,
                        enhancingPhotoId = null,
                        statusMessage = e.localizedMessage ?: "Flatlay enhancement failed.",
                    )
                }
            }
        }
    }

    fun revertSavedFlatlay(photo: CapturedGarmentPhoto) {
        viewModelScope.launch {
            val reverted = storage.revertEnhancedFlatlay(photo)
            _uiState.update { state ->
                state.copy(
                    savedPhotos = state.savedPhotos.map { if (it.id == reverted.id) reverted else it },
                    inspectedPhoto = if (state.inspectedPhoto?.id == reverted.id) reverted else state.inspectedPhoto,
                    statusMessage = "Restored original photo for \"${reverted.displayTitle}\".",
                )
            }
        }
    }

    private fun buildFlatlayPrompt(photo: CapturedGarmentPhoto): String = buildString {
        appendLine("Transform this raw clothing photo into a clean, professional luxury e-commerce studio flatlay product photograph.")
        appendLine("Garment category: ${photo.category.key}, item: ${photo.displayTitle}.")
        appendLine("Requirements:")
        appendLine("- Place the garment neatly laid flat, centered, and wrinkle-smoothed on a clean, seamless warm alabaster studio backdrop (#FBF8F3).")
        appendLine("- Completely remove messy bedroom/floor background clutter, hands, hangers, tags, and harsh shadows.")
        appendLine("- Faithfully preserve the exact garment color, pattern, texture, buttons, collar, and silhouette with soft, diffused studio product lighting.")
    }

    private suspend fun decodeBitmapForFlatlay(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > 1024 || opts.outHeight / sample > 1024) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val settings = GeminiSettingsStore(app.applicationContext)
                ClothingCameraViewModel(
                    storage = ClothingPhotoStorage(app.applicationContext),
                    settingsStore = settings,
                    geminiClient = GeminiClient(settings),
                )
            }
        }
    }
}
