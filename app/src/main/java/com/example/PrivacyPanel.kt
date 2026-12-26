package com.example

import android.app.KeyguardManager
import android.content.*
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import androidx.core.app.NotificationManagerCompat
import coil.compose.AsyncImage
import com.example.camera.*
import com.example.lookbook.LookbookViewModel
import com.example.packing.PackingPlannerViewModel
import kotlinx.coroutines.*
import java.io.*
import java.security.MessageDigest
import java.util.Date
import java.text.DateFormat

private enum class Transfer(val title: String, val writing: Boolean = false) {
    CREATE("Save encrypted backup", true), LOAD("Restore encrypted backup"),
    SYNC("Update linked file", true), PULL("Merge linked file"), LEGACY("Restore old ZIP or JSON")
}

internal fun InputStream.digest(): String {
    val hash = MessageDigest.getInstance("SHA-256")
    val data = ByteArray(65536)
    var count = 0L
    while (true) {
        val n = read(data)
        if (n < 0) break
        count += n
        require(count < 1200L * 1024 * 1024)
        hash.update(data, 0, n)
    }
    return android.util.Base64.encodeToString(hash.digest(), android.util.Base64.NO_WRAP)
}

private class CloudChange : Exception()

/** Works with the Drive document provider or a local file. Never store the password. */
private suspend fun transfer(
    context: Context, mode: Transfer, uri: Uri, pass: CharArray, link: Boolean,
    closet: ClothingCameraViewModel, looks: LookbookViewModel, trips: PackingPlannerViewModel,
): String = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val prefs = context.privatePrefs
    if (link && uri.toString()==prefs.getString("autoUri",null)) error("Scheduled file")
    val plain = File.createTempFile("closet-", ".tmp", context.cacheDir)
    val encrypted = File.createTempFile("vault-", ".tmp", context.cacheDir)
    fun remote() = checkNotNull(resolver.openInputStream(uri)).buffered()
    try {
        if (mode.writing) {
            val photos = ClothingPhotoStorage(context).loadSavedPhotos()
            plain.outputStream().use {
                ClosetBackup.write(it, photos, closet.exportWardrobeMetadataJson(), looks.exportBackupJson(), trips.exportPlansJson())
            }
            encrypted.outputStream().buffered().use { out -> plain.inputStream().use { Vault.seal(it, out, pass) } }
            if (mode == Transfer.SYNC) {
                if (remote().use { it.digest() } != prefs.getString("digest", null)) throw CloudChange()
                // Authenticate the previous version before allowing replacement.
                remote().use { Vault.open(it, object : OutputStream() {
                    override fun write(b: Int) {}
                    override fun write(b: ByteArray, off: Int, len: Int) {}
                }, pass) }
            }
            checkNotNull(resolver.openOutputStream(uri, "wt")).use { out -> encrypted.inputStream().use { it.copyTo(out) } }
            check(remote().use { it.digest() } == encrypted.inputStream().use { it.digest() })
            prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply()
        } else {
            if (mode != Transfer.LEGACY) {
                remote().use { src ->
                    encrypted.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val n = src.read(buf)
                            if (n < 0) break
                            total += n
                            require(total < 1200L * 1024 * 1024)
                            out.write(buf, 0, n)
                        }
                    }
                }
                plain.outputStream().use { dst -> encrypted.inputStream().use { Vault.open(it, dst, pass) } }
            }
            val root = (if (mode == Transfer.LEGACY) remote() else plain.inputStream()).use {
                ClosetBackup.restore(it, context.filesDir, context.cacheDir)
            }
            closet.importWardrobeMetadataJson(root.getJSONObject("wardrobeMetadata"))
            looks.importBackupJson(root.getJSONObject("lookbookAndCalendar"))
            trips.importPlansJson(root.getJSONArray("packingPlans"))
        }
        val message = if (mode.writing) "Backup verified." else "Closet merged. Existing photos kept."
        if (link && mode != Transfer.LEGACY) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if (runCatching { resolver.takePersistableUriPermission(uri, flags) }.isFailure) {
                return@withContext "$message This provider could not keep the file linked."
            }
            val old = prefs.getString("linked", null)
            prefs.edit().putString("linked", uri.toString())
                .putString("digest", encrypted.inputStream().use { it.digest() }).apply()
            if (old != null && old != uri.toString()) runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        message
    } finally {
        pass.fill(' '.code.toChar())
        plain.delete()
        encrypted.delete()
    }
}

@Composable
internal fun PrivacyPanel(
    state: ClothingCameraUiState, closet: ClothingCameraViewModel, looks: LookbookViewModel,
    trips: PackingPlannerViewModel, close: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val prefs = context.privatePrefs
    var link by remember { mutableStateOf(prefs.getString("linked", null)) }
    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
    var remind by remember { mutableStateOf(prefs.getBoolean("remind", false)) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf<Transfer?>(null) }
    var path by rememberSaveable { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var persist by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun choose(uri: Uri?, action: Transfer) {
        path = uri
        mode = action.takeIf { uri != null }
        password = ""
        confirm = ""
        message = ""
        persist = action == Transfer.SYNC || action == Transfer.PULL
    }
    fun schedule(enable: Boolean) {
        if (enable && !NotificationManagerCompat.from(context).areNotificationsEnabled())
            message = "Enable Atelier notifications in Android settings first."
        else if (BackupReminder.schedule(context, enable)) remind = enable
        else message = "Android could not schedule the reminder."
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { schedule(true) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { choose(it, Transfer.CREATE) }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { choose(it, Transfer.LOAD) }
    val legacy = rememberLauncherForActivityResult(OpenDocument()) { choose(it, Transfer.LEGACY) }

    Dialog(onDismissRequest = { if (!busy) close() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Privacy", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    TextButton(enabled = !busy, onClick = close) { Text("Done") }
                }
                if(!busy && mode==null) DeviceSettings(privacy=true)
                val lastBackup=context.privatePrefs.getLong("verified512",0)
                if(lastBackup>0)Text("Last verified manual backup · "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastBackup)),style=MaterialTheme.typography.bodySmall)
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
                val action = mode
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Keep Atelier open until the transfer finishes.")
                } else if (action != null) {
                    Text(action.title, style = MaterialTheme.typography.titleLarge)
                    if (action.writing) Text(if (action == Transfer.SYNC)
                        "This replaces the linked backup. Enter its current password. Merge changes from other devices first."
                        else "Use at least 10 characters. Keep this password safe. It cannot be recovered.")
                    else Text("Merge only a trusted backup. Matching records and the weekly plan may change. Existing photos stay. Older JSON has no photos.")
                    if (action != Transfer.LEGACY) {
                        OutlinedTextField(password, { password = it }, singleLine = true,
                            label = { Text("Backup password") }, visualTransformation = PasswordVisualTransformation())
                        if (action == Transfer.CREATE) OutlinedTextField(confirm, { confirm = it }, singleLine = true,
                            label = { Text("Repeat password") }, visualTransformation = PasswordVisualTransformation())
                        if (action == Transfer.CREATE || action == Transfer.LOAD) Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(persist, { persist = it })
                            Text("Link this file for manual sync")
                        }
                    }
                    Button(onClick = {
                        val target = path ?: return@Button
                        val secret = password.toCharArray()
                        password = ""
                        confirm = ""
                        busy = true
                        scope.launch {
                            try {
                                message = transfer(context, action, target, secret, persist, closet, looks, trips)
                                if(action.writing)context.privatePrefs.edit().putLong("verified512",System.currentTimeMillis()).apply()
                                link = prefs.getString("linked", null)
                                mode = null
                            } catch (_: CloudChange) {
                                message = "The linked file changed. Merge it first or create a separate backup."
                                mode = null
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { message = "Transfer incomplete. Check the password, file, access and free space." }
                            finally { busy = false }
                        }
                    }, enabled = action == Transfer.LEGACY || (password.length >= 10 &&
                        (action != Transfer.CREATE || password == confirm))) { Text(action.title) }
                    TextButton(onClick = { choose(null, action) }) { Text("Cancel") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Use phone lock", Modifier.weight(1f))
                        Switch(lock, {
                            if (activity != null && (!it || context.getSystemService(KeyguardManager::class.java).isDeviceSecure)) {
                                activity.enableLock(it)
                                lock = it
                            } else message = "Set up a PIN or screen lock on your phone first."
                        })
                    }
                    Text("Require device credentials or supported biometrics when reopening Atelier. Screenshots are blocked while enabled.",
                        style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("Encrypted backups", style = MaterialTheme.typography.titleLarge)
                    val last = prefs.getLong("lastBackup", 0)
                    Text(if (last == 0L) "No verified backup yet" else "Last saved · " + DateFormat.getDateInstance().format(Date(last)))
                    Text("Select a private folder in Google Drive or on your phone. Includes clothes, originals, looks, wear history, plans and packing lists. Excludes portraits, Studio images, deleted pieces, preferences and keys. Back up photos and profile separately in Portraits → Back up studio.",
                        style = MaterialTheme.typography.bodySmall)
                    Button({ create.launch("Atelier-${System.currentTimeMillis()}.atelier") }, Modifier.fillMaxWidth()) { Text("Create encrypted backup") }
                    OutlinedButton({ restore.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Restore encrypted backup") }
                    if (link != null) {
                        Text("Manual sync · " + Uri.parse(link).authority)
                        Text("Merge to read changes. Update to send this closet. Deletions stay local.", style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton({ choose(Uri.parse(link), Transfer.PULL) }) { Text("Merge") }
                            TextButton({ choose(Uri.parse(link), Transfer.SYNC) }) { Text("Update") }
                            TextButton({
                                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(link),
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                                prefs.edit().remove("linked").remove("digest").apply()
                                link = null
                            }) { Text("Unlink") }
                        }
                    }
                    TextButton({ legacy.launch(arrayOf("*/*")) }) { Text("Restore old ZIP or JSON") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Weekly backup reminder", Modifier.weight(1f))
                        Switch(remind, {
                            if (it && Build.VERSION.SDK_INT >= 33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            else schedule(it)
                        })
                    }
                    HorizontalDivider()
                    WeeklyPanel(scope,busy,{message=it}) { busy=it }
                    HorizontalDivider()
                    Text("Recently deleted", style = MaterialTheme.typography.titleLarge)
                    Text("Pieces are recoverable for 30 days.", style = MaterialTheme.typography.bodySmall)
                    for (piece in state.deletedPhotos) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(File(piece.filePath), null, Modifier.size(46.dp))
                            Text(piece.displayTitle, Modifier.weight(1f).padding(6.dp))
                            TextButton({ closet.recover(piece) }) { Text("Restore") }
                        }
                    }
                }
            }
        }
    }
}
