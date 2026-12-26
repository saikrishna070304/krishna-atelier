package com.example.studio

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.camera.CapturedGarmentPhoto
import com.example.camera.ClothingCategory
import com.example.lookbook.SavedOutfitLook
import com.example.lookbook.WearLogEntry
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.SageAccent
import com.example.ui.theme.TerracottaPrimary
import com.example.ui.theme.WarmAlabaster
import java.io.File
import java.util.Locale

private val InspirationVibes = listOf(
    "Minimal",
    "Editorial",
    "Office Chic",
    "Streetwear",
    "Date Night",
    "Resort",
)

@Composable
fun InspirationBoardSection(
    studioState: StudioHubUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onAddPin: (uri: Uri, title: String, vibe: String, notes: String) -> Unit,
    onDeletePin: (InspirationPin) -> Unit,
    onRecreateFromCloset: (InspirationPin) -> Unit,
) {
    var pendingPickedUri by remember { mutableStateOf<Uri?>(null) }
    var activeVibeFilter by remember { mutableStateOf<String?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) pendingPickedUri = uri
    }

    val visiblePins = remember(studioState.inspirationPins, activeVibeFilter) {
        if (activeVibeFilter == null) {
            studioState.inspirationPins
        } else {
            studioState.inspirationPins.filter { it.styleVibe.equals(activeVibeFilter, ignoreCase = true) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("inspiration_board_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Header Card
        item(key = "inspo_header") {
            Surface(
                color = EspressoInk,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.inspo_headline),
                            style = MaterialTheme.typography.titleLarge,
                            color = WarmAlabaster,
                        )
                    }
                    Text(
                        text = stringResource(R.string.inspo_subcopy),
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmAlabaster.copy(alpha = 0.85f),
                    )
                    Button(
                        onClick = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = EspressoInk,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("inspo_add_pin_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.inspo_add_cta))
                    }
                }
            }
        }

        if (!studioState.statusMessage.isNullOrBlank()) {
            item(key = "inspo_status") {
                Surface(
                    color = SageAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = studioState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = SageAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (!studioState.errorMessage.isNullOrBlank()) {
            item(key = "inspo_error") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = studioState.errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Vibe Filter Row
        item(key = "inspo_vibe_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val active = activeVibeFilter == null
                    Surface(
                        onClick = { activeVibeFilter = null },
                        color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                        contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = stringResource(R.string.closet_filter_all),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                items(InspirationVibes) { vibe ->
                    val active = activeVibeFilter == vibe
                    Surface(
                        onClick = { activeVibeFilter = if (active) null else vibe },
                        color = if (active) EspressoInk else MaterialTheme.colorScheme.surface,
                        contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (active) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        ),
                    ) {
                        Text(
                            text = vibe,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        if (visiblePins.isEmpty()) {
            item(key = "inspo_empty") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.inspo_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(R.string.inspo_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(visiblePins, key = { it.id }) { pin ->
                InspirationPinCard(
                    pin = pin,
                    wardrobeById = wardrobeById,
                    isMatching = studioState.isMatchingInspirationId == pin.id,
                    canRecreate = wardrobe.any { !it.inLaundry },
                    onRecreate = { onRecreateFromCloset(pin) },
                    onDelete = { onDeletePin(pin) },
                )
            }
        }
    }

    val pickedUri = pendingPickedUri
    if (pickedUri != null) {
        AddInspirationPinDialog(
            previewUri = pickedUri,
            onDismiss = { pendingPickedUri = null },
            onConfirm = { title, vibe, notes ->
                pendingPickedUri = null
                onAddPin(pickedUri, title, vibe, notes)
            },
        )
    }
}

@Composable
private fun InspirationPinCard(
    pin: InspirationPin,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    isMatching: Boolean,
    canRecreate: Boolean,
    onRecreate: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val matchedGarments = remember(pin.matchedGarmentIds, wardrobeById) {
        pin.matchedGarmentIds.mapNotNull { wardrobeById[it] }
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f),
            ) {
                AsyncImage(
                    model = remember(pin.imagePath) {
                        ImageRequest.Builder(context).data(File(pin.imagePath)).crossfade(true).build()
                    },
                    contentDescription = pin.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    color = EspressoInk.copy(alpha = 0.86f),
                    contentColor = ChampagneGold,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = pin.styleVibe,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(EspressoInk.copy(alpha = 0.65f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.inspo_delete_cd),
                        tint = WarmAlabaster,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = pin.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (pin.notes.isNotBlank()) {
                    Text(
                        text = pin.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (matchedGarments.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.inspo_matched_pieces_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = SageAccent,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(matchedGarments, key = { it.id }) { garment ->
                            AsyncImage(
                                model = File(garment.filePath),
                                contentDescription = garment.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                        }
                    }
                }
                Button(
                    onClick = onRecreate,
                    enabled = canRecreate && !isMatching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EspressoInk,
                        contentColor = ChampagneGold,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("inspo_recreate_${pin.id}"),
                ) {
                    if (isMatching) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isMatching) R.string.inspo_matching_cta else R.string.inspo_recreate_cta
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AddInspirationPinDialog(
    previewUri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (title: String, vibe: String, notes: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var selectedVibe by remember { mutableStateOf(InspirationVibes.first()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.inspo_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AsyncImage(
                    model = previewUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.inspo_title_label)) },
                    placeholder = { Text(stringResource(R.string.inspo_title_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InspirationVibes) { vibe ->
                        val active = vibe == selectedVibe
                        Surface(
                            onClick = { selectedVibe = vibe },
                            color = if (active) EspressoInk else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = vibe,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.inspo_notes_label)) },
                    placeholder = { Text(stringResource(R.string.inspo_notes_hint)) },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, selectedVibe, notes) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
            ) {
                Text(stringResource(R.string.inspo_save_pin_cta))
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
fun SocialStylingSection(
    studioState: StudioHubUiState,
    wardrobe: List<CapturedGarmentPhoto>,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onBuildShareInvite: (String, List<CapturedGarmentPhoto>) -> String,
    onBuildShareLookReply: (FriendStyledLook) -> String,
    onSaveFriendStyledLook: (stylistName: String, title: String, note: String, garmentIds: List<String>) -> Unit,
    onImportFriendLookReply: (String) -> Boolean,
    onToggleFavorite: (String) -> Unit,
    onDeleteFriendLook: (String) -> Unit,
    onLoadLookInStylist: (FriendStyledLook) -> Unit,
) {
    val context = LocalContext.current
    var occasionPrompt by remember { mutableStateOf("") }
    var showSelection by remember { mutableStateOf(false) }
    var showFriendStylistModal by remember { mutableStateOf(false) }
    var showImportReplyModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("social_styling_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Share My Closet Invite Card
        item(key = "social_share_card") {
            Surface(
                color = EspressoInk,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.social_headline),
                            style = MaterialTheme.typography.titleLarge,
                            color = WarmAlabaster,
                        )
                    }
                    Text(
                        text = stringResource(R.string.social_subcopy),
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmAlabaster.copy(alpha = 0.85f),
                    )
                    OutlinedTextField(
                        value = occasionPrompt,
                        onValueChange = { occasionPrompt = it.take(250) },
                        label = { Text(stringResource(R.string.social_request_label)) },
                        placeholder = { Text(stringResource(R.string.social_request_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { showSelection = true },
                        enabled = wardrobe.any { !it.inLaundry },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = EspressoInk,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("social_share_closet_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.social_share_cta))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showFriendStylistModal = true },
                            enabled = wardrobe.isNotEmpty(),
                            border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("social_friend_mode_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.social_friend_mode_cta),
                                color = ChampagneGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { showImportReplyModal = true },
                            enabled = wardrobe.isNotEmpty(),
                            border = BorderStroke(1.dp, WarmAlabaster.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("social_import_reply_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.social_import_reply_cta),
                                color = WarmAlabaster,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (!studioState.statusMessage.isNullOrBlank()) {
            item(key = "social_status") {
                Surface(
                    color = SageAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = studioState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = SageAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (!studioState.errorMessage.isNullOrBlank()) {
            item(key = "social_error") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = studioState.errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (studioState.friendStyledLooks.isEmpty()) {
            item(key = "social_empty") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.social_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(R.string.social_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(studioState.friendStyledLooks, key = { it.id }) { look ->
                FriendStyledLookCard(
                    look = look,
                    wardrobeById = wardrobeById,
                    onToggleFavorite = { onToggleFavorite(look.id) },
                    onShareBack = {
                        val replyText = onBuildShareLookReply(look)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Atelier Look: ${look.outfitTitle}")
                            putExtra(Intent.EXTRA_TEXT, replyText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Styled Look"))
                    },
                    onDelete = { onDeleteFriendLook(look.id) },
                    onLoadInStylist = { onLoadLookInStylist(look) },
                )
            }
        }
    }

    if (showSelection) {
        val available = wardrobe.filterNot { it.inLaundry }
        var selected by remember { mutableStateOf(emptySet<String>()) }
        val pieces = available.filter { it.id in selected }
        AlertDialog(
            onDismissRequest = { showSelection = false },
            title = { Text("Share pieces · ${pieces.size}/30") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    item {
                        Text(
                            "Your request and the selected names, categories, colors and IDs will be sent as text. No photos or wear history.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    items(available, key = { it.id }) { piece ->
                        val checked = piece.id in selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().toggleable(
                                value = checked,
                                enabled = checked || pieces.size < 30,
                                onValueChange = { selected = if (it) selected + piece.id else selected - piece.id },
                            ).padding(vertical = 6.dp),
                        ) {
                            AsyncImage(model = File(piece.filePath), contentDescription = null, modifier = Modifier.size(44.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(piece.displayTitle, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                Text(listOf(piece.color, piece.category.key).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Checkbox(checked = checked, onCheckedChange = null, enabled = checked || pieces.size < 30)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pieces.isNotEmpty(),
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Style my Atelier closet")
                            putExtra(Intent.EXTRA_TEXT, onBuildShareInvite(occasionPrompt, pieces))
                        }
                        showSelection = false
                        context.startActivity(Intent.createChooser(intent, "Share selected pieces"))
                    },
                ) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showSelection = false }) { Text("Cancel") } },
        )
    }

    if (showFriendStylistModal) {
        FriendStylistBuilderDialog(
            wardrobe = wardrobe.filterNot { it.inLaundry },
            onDismiss = { showFriendStylistModal = false },
            onConfirm = { stylistName, title, note, ids ->
                showFriendStylistModal = false
                onSaveFriendStyledLook(stylistName, title, note, ids)
            },
        )
    }

    if (showImportReplyModal) {
        ImportFriendLookDialog(
            onDismiss = { showImportReplyModal = false },
            onImport = { raw ->
                if (onImportFriendLookReply(raw)) {
                    showImportReplyModal = false
                }
            },
        )
    }
}

@Composable
private fun FriendStyledLookCard(
    look: FriendStyledLook,
    wardrobeById: Map<String, CapturedGarmentPhoto>,
    onToggleFavorite: () -> Unit,
    onShareBack: () -> Unit,
    onDelete: () -> Unit,
    onLoadInStylist: () -> Unit,
) {
    val garments = remember(look.garmentIds, wardrobeById) {
        look.garmentIds.mapNotNull { wardrobeById[it] }
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.social_styled_by_badge, look.stylistName),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = look.outfitTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = if (look.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.lookbook_favorite_cd),
                            tint = if (look.isFavorite) TerracottaPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onShareBack, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.social_share_look_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.lookbook_delete_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (look.stylingNote.isNotBlank()) {
                Text(
                    text = "\"${look.stylingNote}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (garments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(garments, key = { it.id }) { item ->
                        AsyncImage(
                            model = File(item.filePath),
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }

            Button(
                onClick = onLoadInStylist,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.social_load_and_tryon_cta))
            }
        }
    }
}

@Composable
private fun FriendStylistBuilderDialog(
    wardrobe: List<CapturedGarmentPhoto>,
    onDismiss: () -> Unit,
    onConfirm: (stylistName: String, title: String, note: String, ids: List<String>) -> Unit,
) {
    var stylistName by remember { mutableStateOf("") }
    var outfitTitle by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.social_friend_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stylistName,
                    onValueChange = { stylistName = it },
                    label = { Text(stringResource(R.string.social_stylist_name_label)) },
                    placeholder = { Text("e.g. Maya, Alex") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = outfitTitle,
                    onValueChange = { outfitTitle = it },
                    label = { Text(stringResource(R.string.social_outfit_title_label)) },
                    placeholder = { Text("e.g. Gallery Night Edit") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.social_stylist_note_label)) },
                    placeholder = { Text("e.g. French tuck the shirt + gold hoop earrings") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Pick pieces (${selectedIds.size} chosen)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(wardrobe, key = { it.id }) { item ->
                        val picked = item.id in selectedIds
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(12.dp))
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
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ChampagneGold,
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
                onClick = { onConfirm(stylistName, outfitTitle, note, selectedIds.toList()) },
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
            ) {
                Text(stringResource(R.string.social_save_look_cta))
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
private fun ImportFriendLookDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    var rawJson by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.social_import_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.social_import_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    placeholder = { Text("""{"stylistName":"Maya","outfitTitle":"Brunch","garmentIds":[...]}""") },
                    minLines = 4,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawJson) },
                enabled = rawJson.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EspressoInk,
                    contentColor = ChampagneGold,
                ),
            ) {
                Text(stringResource(R.string.social_import_confirm_cta))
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
fun InvestmentDashboardCard(
    wardrobe: List<CapturedGarmentPhoto>,
    wearHistory: List<WearLogEntry>,
    savedLooks: List<SavedOutfitLook>,
    virtualSelfieAllowance: VirtualSelfieAllowance,
) {
    val pricedItems = remember(wardrobe) { wardrobe.filter { (it.priceAmount ?: 0.0) > 0.0 } }
    val totalInvested = remember(pricedItems) { pricedItems.sumOf { it.priceAmount ?: 0.0 } }
    val underusedItems = remember(pricedItems) { pricedItems.filter { it.wearCount <= 1 } }
    val underusedCapital = remember(underusedItems) { underusedItems.sumOf { it.priceAmount ?: 0.0 } }
    val avgCpw = remember(pricedItems) {
        val cpws = pricedItems.mapNotNull { it.costPerWear }
        if (cpws.isEmpty()) 0.0 else cpws.average()
    }
    val categorySpend = remember(wardrobe) {
        ClothingCategory.entries.mapNotNull { cat ->
            val itemsInCat = wardrobe.filter { it.category == cat }
            if (itemsInCat.isEmpty()) return@mapNotNull null
            val spend = itemsInCat.sumOf { it.priceAmount ?: 0.0 }
            val wornRatio = itemsInCat.count { it.wearCount > 0 }.toFloat() / itemsInCat.size.toFloat()
            Triple(cat, spend, wornRatio)
        }
    }
    val maxSpend = remember(categorySpend) {
        categorySpend.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    }
    val mirrorSelfies = remember(wearHistory) {
        wearHistory.filter { !it.mirrorSelfiePath.isNullOrBlank() && File(it.mirrorSelfiePath).exists() }
    }
    val virtualSelfies = remember(savedLooks) {
        savedLooks.filter { !it.tryOnImagePath.isNullOrBlank() && File(it.tryOnImagePath).exists() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Wardrobe Investment Summary
        Surface(
            color = EspressoInk,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.dashboard_investment_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = ChampagneGold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DashboardMetricTile(
                        label = stringResource(R.string.dashboard_total_invested),
                        value = String.format(Locale.US, "$%.0f", totalInvested),
                        accent = WarmAlabaster,
                        modifier = Modifier.weight(1f),
                    )
                    DashboardMetricTile(
                        label = stringResource(R.string.dashboard_underused_value),
                        value = String.format(Locale.US, "$%.0f", underusedCapital),
                        accent = TerracottaPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    DashboardMetricTile(
                        label = stringResource(R.string.dashboard_avg_cpw),
                        value = if (avgCpw > 0.0) String.format(Locale.US, "$%.1f", avgCpw) else "—",
                        accent = ChampagneGold,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (categorySpend.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.dashboard_category_breakdown),
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmAlabaster.copy(alpha = 0.8f),
                        )
                        categorySpend.forEach { (category, spend, wornRatio) ->
                            val fillFraction = if (totalInvested > 0.0) {
                                (spend / maxSpend).toFloat().coerceIn(0.08f, 1f)
                            } else {
                                wornRatio.coerceIn(0.08f, 1f)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(category.labelResId),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarmAlabaster,
                                    )
                                    Text(
                                        text = if (spend > 0.0) {
                                            String.format(Locale.US, "$%.0f · %d%% used", spend, (wornRatio * 100).toInt())
                                        } else {
                                            "${(wornRatio * 100).toInt()}% used"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fillFraction },
                                    color = if (wornRatio < 0.4f) TerracottaPrimary else ChampagneGold,
                                    trackColor = WarmAlabaster.copy(alpha = 0.16f),
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mirror & Virtual Selfies Studio Strip
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            imageVector = Icons.Default.CameraFront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.selfies_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.selfies_studio_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (mirrorSelfies.isEmpty() && virtualSelfies.isEmpty()) {
                    Text(
                        text = stringResource(R.string.selfies_empty_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(mirrorSelfies, key = { "m_${it.id}" }) { entry ->
                            SelfiePreviewTile(
                                path = entry.mirrorSelfiePath.orEmpty(),
                                badge = stringResource(R.string.selfies_mirror_tag),
                                title = entry.outfitTitle,
                            )
                        }
                        items(virtualSelfies, key = { "v_${it.id}" }) { look ->
                            SelfiePreviewTile(
                                path = look.tryOnImagePath.orEmpty(),
                                badge = stringResource(R.string.selfies_virtual_tag),
                                title = look.title,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = WarmAlabaster.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = WarmAlabaster.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SelfiePreviewTile(
    path: String,
    badge: String,
    title: String,
) {
    Box(
        modifier = Modifier
            .width(116.dp)
            .height(148.dp)
            .clip(RoundedCornerShape(14.dp)),
    ) {
        AsyncImage(
            model = File(path),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            color = EspressoInk.copy(alpha = 0.85f),
            contentColor = ChampagneGold,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp),
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
        Surface(
            color = EspressoInk.copy(alpha = 0.78f),
            contentColor = WarmAlabaster,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
