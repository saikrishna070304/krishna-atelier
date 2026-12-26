package com.example.stylist

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ai.TryOnMode
import com.example.ai.VirtualTryOnState
import com.example.lookbook.LookbookCollection
import com.example.studio.VirtualSelfieAllowance
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.WarmAlabaster
import java.io.File

@Composable
fun VirtualTryOnStudioCard(
    userPortraitPath: String?,
    tryOnMode: TryOnMode,
    tryOnState: VirtualTryOnState,
    hasRecommendedGarments: Boolean,
    virtualSelfieAllowance: VirtualSelfieAllowance = VirtualSelfieAllowance(),
    onSelectTryOnMode: (TryOnMode) -> Unit,
    onPickPortraitUri: (Uri) -> Unit,
    onGenerateTryOn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val portraitPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            onPickPortraitUri(uri)
        }
    }

    var consent by remember { mutableStateOf(false) }
    if (consent) AlertDialog(onDismissRequest={consent=false}, title={ Text("Generate a try-on?") },
        text={ Text("This sends " + (if (tryOnMode == TryOnMode.USER_PHOTO) "your portrait, " else "") +
            "the selected garments and outfit context to Google Gemini using your key. Results are visual estimates. Fit and color can vary.") },
        confirmButton={ TextButton({ consent=false; onGenerateTryOn() }) { Text("Generate") } },
        dismissButton={ TextButton({ consent=false }) { Text("Cancel") } })
    val canGenerate = hasRecommendedGarments &&
        (tryOnMode == TryOnMode.STUDIO_MODEL || !userPortraitPath.isNullOrBlank())

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("virtual_tryon_studio_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!userPortraitPath.isNullOrBlank() && tryOnMode == TryOnMode.USER_PHOTO) {
                    val portraitRequest = remember(userPortraitPath) {
                        ImageRequest.Builder(context)
                            .data(File(userPortraitPath))
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = portraitRequest,
                        contentDescription = stringResource(R.string.tryon_portrait_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                    )
                } else {
                    Surface(
                        color = EspressoInk,
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.tryon_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = when {
                            tryOnMode == TryOnMode.STUDIO_MODEL -> stringResource(R.string.tryon_studio_model_ready)
                            userPortraitPath != null -> stringResource(R.string.tryon_portrait_ready)
                            else -> stringResource(R.string.tryon_section_subtitle)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Mode Switcher: My Full-Body Photo vs Studio Model
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TryOnModeChip(
                    label = stringResource(R.string.tryon_mode_user_photo),
                    selected = tryOnMode == TryOnMode.USER_PHOTO,
                    onClick = { onSelectTryOnMode(TryOnMode.USER_PHOTO) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tryon_mode_user"),
                )
                TryOnModeChip(
                    label = stringResource(R.string.tryon_mode_studio_model),
                    selected = tryOnMode == TryOnMode.STUDIO_MODEL,
                    onClick = { onSelectTryOnMode(TryOnMode.STUDIO_MODEL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tryon_mode_studio"),
                )
            }

            when (tryOnState) {
                VirtualTryOnState.Idle -> Unit

                VirtualTryOnState.Generating -> {
                    Surface(
                        color = EspressoInk,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tryon_loading_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = ChampagneGold,
                                strokeWidth = 3.dp,
                            )
                            Text(
                                text = stringResource(R.string.tryon_loading_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmAlabaster,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                is VirtualTryOnState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tryon_error_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tryOnState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                is VirtualTryOnState.Success -> {
                    val imageBitmap = remember(tryOnState.previewBitmap) {
                        tryOnState.previewBitmap.asImageBitmap()
                    }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 4f)
                            .testTag("tryon_result_image"),
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = stringResource(R.string.tryon_result_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tryOnMode == TryOnMode.USER_PHOTO) {
                    OutlinedButton(
                        onClick = {
                            portraitPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tryon_pick_portrait_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (userPortraitPath == null) {
                                    R.string.tryon_pick_portrait_cta
                                } else {
                                    R.string.tryon_change_portrait_cta
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Button(
                    onClick = { consent = true },
                    enabled = canGenerate && tryOnState !is VirtualTryOnState.Generating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EspressoInk,
                        contentColor = ChampagneGold,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("tryon_generate_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (tryOnState is VirtualTryOnState.Success) {
                                R.string.tryon_regenerate_cta
                            } else {
                                R.string.tryon_generate_realistic_cta
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TryOnModeChip(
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
            1.dp,
            if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        ),
        modifier = modifier.height(40.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CityWeatherSyncDialog(
    onDismiss: () -> Unit,
    onSyncCity: (String) -> Unit,
) {
    var cityInput by remember { mutableStateOf("") }
    val quickCities = listOf("New York", "London", "Tokyo", "Mumbai", "Paris", "Singapore")

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.LocationCity,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.stylist_city_sync_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text(stringResource(R.string.stylist_city_input_label)) },
                    placeholder = { Text(stringResource(R.string.stylist_city_input_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_sync_input"),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickCities) { city ->
                        Surface(
                            onClick = { cityInput = city },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = city,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (cityInput.isNotBlank()) onSyncCity(cityInput.trim()) },
                enabled = cityInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
                modifier = Modifier.testTag("city_sync_confirm_button"),
            ) {
                Text(stringResource(R.string.stylist_city_sync_cta))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.stylist_event_cancel_cta))
            }
        },
    )
}

@Composable
fun SaveLookCollectionDialog(
    outfitTitle: String,
    onDismiss: () -> Unit,
    onSaveToCollection: (LookbookCollection) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.BookmarkAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.lookbook_choose_collection_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.lookbook_choose_collection_body, outfitTitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LookbookCollection.entries.forEach { collection ->
                    Surface(
                        onClick = { onSaveToCollection(collection) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_collection_${collection.key}"),
                    ) {
                        Text(
                            text = collection.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.stylist_event_cancel_cta))
            }
        },
    )
}

@Composable
fun AddCustomEventDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, timeWindow: String, occasion: String, dressCode: String, venue: String) -> Unit,
) {
    val occasions = listOf("Work Meeting", "Date Night", "Party", "Casual Outing", "Formal Event", "Athletic")
    val dressCodes = listOf("Smart Casual", "Smart Business", "Elevated Chic", "Cocktail", "Relaxed", "Activewear")

    var title by remember { mutableStateOf("") }
    var timeWindow by remember { mutableStateOf("6:30 PM – 9:00 PM") }
    var selectedOccasion by remember { mutableStateOf(occasions.first()) }
    var selectedDressCode by remember { mutableStateOf(dressCodes.first()) }
    var venue by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.stylist_custom_event_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.stylist_event_title_label)) },
                    placeholder = { Text(stringResource(R.string.stylist_event_title_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_event_title_input"),
                )
                OutlinedTextField(
                    value = timeWindow,
                    onValueChange = { timeWindow = it },
                    label = { Text(stringResource(R.string.stylist_event_time_label)) },
                    placeholder = { Text(stringResource(R.string.stylist_event_time_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.stylist_event_occasion_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(occasions) { occasion ->
                        val active = occasion == selectedOccasion
                        Surface(
                            onClick = { selectedOccasion = occasion },
                            color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                            contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = occasion,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.stylist_event_dress_code_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(dressCodes) { code ->
                        val active = code == selectedDressCode
                        Surface(
                            onClick = { selectedDressCode = code },
                            color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                            contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text(stringResource(R.string.stylist_event_venue_label)) },
                    placeholder = { Text(stringResource(R.string.stylist_event_venue_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title, timeWindow, selectedOccasion, selectedDressCode, venue)
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("custom_event_save_button"),
            ) {
                Text(stringResource(R.string.stylist_event_save_cta))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.stylist_event_cancel_cta))
            }
        },
    )
}
