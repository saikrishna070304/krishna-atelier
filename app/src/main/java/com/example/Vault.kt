package com.example

import android.app.*
import android.app.job.*
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*

internal val Context.privatePrefs get() = getSharedPreferences("private_v2", Context.MODE_PRIVATE)
internal const val DAY = 86400000L

/** Independently authenticated bounded frames. An authenticated empty final frame is mandatory.
 * Each file uses a newly salted key. Frame position is part of the nonce. */
internal object Vault {
    private val magic = "ATELIER2".toByteArray()
    private const val BLOCK = 256 * 1024
    private const val MAX = 1100L * 1024 * 1024
    private fun key(pass: CharArray, salt: ByteArray, version: Int): SecretKey {
        val algorithm = when (version) {
            1 -> "PBKDF2WithHmacSHA1" // Android 7
            2 -> "PBKDF2WithHmacSHA256"
            else -> error("Unsupported file version")
        }
        val spec = PBEKeySpec(pass, salt, if (version == 1) 1300000 else 600000, 256)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded, "AES")
        } finally { spec.clearPassword() }
    }
    private fun cipher(mode: Int, key: SecretKey, frame: Long) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(2).putLong(frame).array()))
            updateAAD(magic)
        }

    fun seal(input: InputStream, output: OutputStream, password: CharArray) {
        require(password.size >= 10)
        val version = if (Build.VERSION.SDK_INT >= 26) 2 else 1
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val secret = key(password, salt, version)
        val dst = DataOutputStream(output)
        dst.write(magic)
        dst.writeByte(version)
        dst.write(salt)
        val buffer = ByteArray(BLOCK)
        var i = 0L
        var total = 0L
        while (true) {
            var n = 0
            while (n < BLOCK) {
                val read = input.read(buffer, n, BLOCK - n)
                if (read < 0) break
                n += read
            }
            total += n
            require(total <= MAX)
            dst.writeInt(n)
            dst.write(cipher(Cipher.ENCRYPT_MODE, secret, i++).doFinal(buffer, 0, n))
            if (n == 0) break
        }
        dst.flush()
    }

    fun open(input: InputStream, output: OutputStream, password: CharArray) {
        val src = DataInputStream(input)
        require(ByteArray(magic.size).also { src.readFully(it) }.contentEquals(magic))
        val version = src.readUnsignedByte()
        val secret = key(password, ByteArray(24).also { src.readFully(it) }, version)
        var i = 0L
        var total = 0L
        while (true) {
            val n = src.readInt()
            require(n in 0..BLOCK)
            total += n
            require(total <= MAX && i < 10000)
            val chunk = ByteArray(n + 16)
            src.readFully(chunk)
            val bytes = cipher(Cipher.DECRYPT_MODE, secret, i++).doFinal(chunk)
            if (n == 0) {
                require(src.read() == -1)
                return
            }
            output.write(bytes)
        }
    }
}

class BackupReminder : JobService() {
    override fun onStopJob(params: JobParameters) = false
    @android.annotation.SuppressLint("MissingPermission")
    override fun onStartJob(params: JobParameters): Boolean {
        val prefs = privatePrefs
        if (prefs.getBoolean("remind", false) && System.currentTimeMillis() -
            maxOf(prefs.getLong("lastBackup", 0), prefs.getLong("lastAlert", 0)) >= 7*DAY &&
            NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            val id = "atelier_backups"
            val manager = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
                NotificationChannel(id, "Closet backups", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(this, 703, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val note = NotificationCompat.Builder(this, id).setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("Atelier").setContentText("Time to back up your closet. Open Privacy on Home.")
                .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
            runCatching { manager.notify(703, note) }.onSuccess {
                prefs.edit().putLong("lastAlert", System.currentTimeMillis()).apply()
            }
        }
        return false
    }
    companion object {
        fun schedule(context: Context, enable: Boolean): Boolean {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!enable) jobs.cancel(703)
            else if (jobs.schedule(JobInfo.Builder(703, ComponentName(context, BackupReminder::class.java))
                    .setPeriodic(DAY).setPersisted(true).build()) != JobScheduler.RESULT_SUCCESS) return false
            context.privatePrefs.edit().putBoolean("remind", enable)
                .putLong("lastAlert", System.currentTimeMillis()).apply()
            return true
        }
    }
}
