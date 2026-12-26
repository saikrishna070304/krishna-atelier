package com.example

import android.app.job.*
import android.content.*
import android.net.Uri
import android.util.Base64
import android.security.keystore.*
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.camera.ClothingPhotoStorage
import com.example.lookbook.LookbookStorage
import com.example.packing.PackingStorage
import kotlinx.coroutines.*
import java.io.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

/** A separate scheduled snapshot, independent of the manually linked document. */
internal object Weekly {
    private const val ALIAS = "atelier.weekly.1"
    private const val JOB = 712
    private const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    private fun deviceKey(): SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS,null) as? SecretKey)?.let { return it }
        val spec=KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
            .apply { init(spec) }.generateKey()
    }

    suspend fun snapshot(ctx: Context, uri: Uri, pwd: CharArray, expected: String?): String {
        val resolver=ctx.contentResolver
        val plain=File.createTempFile("weekly-",".tmp",ctx.cacheDir)
        val encrypted=File.createTempFile("weekly-",".enc",ctx.cacheDir)
        try {
            val store=ClothingPhotoStorage(ctx)
            val photos=store.loadSavedPhotos()
            require(photos.isNotEmpty()) { "Add clothes before scheduling." }
            plain.outputStream().use { ClosetBackup.write(it,photos,store.exportMetadataJson(),
                LookbookStorage(ctx).exportJson(),PackingStorage(ctx).exportPlansJson()) }
            encrypted.outputStream().buffered().use { out -> plain.inputStream().use { Vault.seal(it,out,pwd) } }
            val hash=encrypted.inputStream().use { it.digest() }
            if (expected!=null) check(resolver.openInputStream(uri)?.use { it.digest() }==expected)
            currentCoroutineContext().ensureActive()
            checkNotNull(resolver.openOutputStream(uri,"wt")).use { out -> encrypted.inputStream().use { it.copyTo(out) } }
            check(resolver.openInputStream(uri)?.use { it.digest() }==hash)
            ctx.privatePrefs.edit().putLong("lastBackup",System.currentTimeMillis()).apply()
            return hash
        } finally { plain.delete(); encrypted.delete(); pwd.fill(' ') }
    }

    suspend fun start(ctx: Context, uri: Uri, pwd: CharArray) {
        require(uri.toString()!=ctx.privatePrefs.getString("linked",null))
        ctx.contentResolver.takePersistableUriPermission(uri,FLAGS)
        try {
            val enc=Cipher.getInstance("AES/GCM/NoPadding")
            enc.init(Cipher.ENCRYPT_MODE,deviceKey())
            val sealed=Base64.encodeToString(enc.iv+enc.doFinal(String(pwd).toByteArray()),Base64.NO_WRAP)
            val digest=snapshot(ctx,uri,pwd,null)
            val jobs=ctx.getSystemService(JobScheduler::class.java)
            check(jobs.schedule(JobInfo.Builder(JOB,ComponentName(ctx,WeeklyVault::class.java))
                .setPersisted(true).setPeriodic(DAY).setRequiresCharging(true)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build())==JobScheduler.RESULT_SUCCESS)
            check(ctx.privatePrefs.edit().putString("autoUri",uri.toString()).putString("autoPass",sealed)
                .putString("autoDigest",digest).putLong("autoTime",System.currentTimeMillis()).remove("autoError").commit())
        } catch (e: Exception) {
            runCatching { ctx.contentResolver.releasePersistableUriPermission(uri,FLAGS) }
            throw e
        } finally { pwd.fill(' ') }
    }

    suspend fun run(ctx: Context) {
        val prefs=ctx.privatePrefs
        val uri=prefs.getString("autoUri",null) ?: return
        if (System.currentTimeMillis()-prefs.getLong("autoTime",0)<7*DAY) return
        val blob=Base64.decode(prefs.getString("autoPass",""),Base64.NO_WRAP)
        val dec=Cipher.getInstance("AES/GCM/NoPadding")
        dec.init(Cipher.DECRYPT_MODE,deviceKey(),GCMParameterSpec(128,blob,0,12))
        val pass=String(dec.doFinal(blob,12,blob.size-12)).toCharArray()
        val next=snapshot(ctx,Uri.parse(uri),pass,requireNotNull(prefs.getString("autoDigest",null)))
        if (uri==prefs.getString("autoUri",null)) prefs.edit().putString("autoDigest",next)
            .putLong("autoTime",System.currentTimeMillis()).remove("autoError").apply()
    }

    fun stop(ctx: Context) {
        ctx.getSystemService(JobScheduler::class.java).cancel(JOB)
        val prefs=ctx.privatePrefs
        val uri=prefs.getString("autoUri",null)
        prefs.edit().remove("autoTime").remove("autoPass").remove("autoDigest").remove("autoUri").remove("autoError").apply()
        if (uri!=null) runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(uri),FLAGS) }
    }
}

class WeeklyVault : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        task=CoroutineScope(Dispatchers.IO).launch {
            try { Weekly.run(applicationContext) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { privatePrefs.edit().putBoolean("autoError",true).apply() }
            withContext(Dispatchers.Main) { jobFinished(params,false) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        return true
    }
}

@Composable
internal fun WeeklyPanel(scope: CoroutineScope, busy: Boolean, report:(String)->Unit, changeBusy: (Boolean)->Unit) {
    val ctx=LocalContext.current
    var enabled by remember { mutableStateOf(ctx.privatePrefs.contains("autoUri")) }
    var destination by rememberSaveable { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val create=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { destination=it }
    Text("Automatic backup",style=MaterialTheme.typography.titleLarge)
    if (enabled) {
        Text(if(ctx.privatePrefs.getBoolean("autoError",false)) "Backup paused or failed. Check the file and set up a fresh copy."
            else "Weekly when charging on an unmetered connection. Last verified " +
                java.text.DateFormat.getDateInstance().format(java.util.Date(ctx.privatePrefs.getLong("autoTime",0))))
        TextButton({ Weekly.stop(ctx); enabled=false; message="Schedule off. The saved file remains." },enabled=!busy) { Text("Stop automatic backup") }
    } else {
        Text("Choose a new, dedicated file. Each week Android replaces that copy when charging on an unmetered connection. The password is stored using Android Keystore. Keep an independent copy.",style=MaterialTheme.typography.bodySmall)
        if (destination==null) OutlinedButton({create.launch("Atelier-weekly.atelier")}) { Text("Choose weekly file") }
        else {
            OutlinedTextField(password,{password=it},label={Text("10+ character password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
            OutlinedTextField(repeat,{repeat=it},label={Text("Repeat password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
            Button({
                val uri=destination ?: return@Button
                val pwd=password.toCharArray()
                password=""; repeat=""; changeBusy(true)
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { Weekly.start(ctx,uri,pwd) }
                        enabled=true
                        report("Weekly backup verified.")
                    } catch (_: Exception) {
                        report("Setup failed. Check your closet, phone lock and file permissions.")
                    } finally { changeBusy(false); destination=null; pwd.fill(' ') }
                }
            },enabled=password.length>=10 && password==repeat && !busy) { Text("Back up and schedule") }
        }
    }
    if(message.isNotBlank()) Text(message)
}
