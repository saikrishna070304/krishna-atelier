package com.example

import java.io.File
import java.io.FileOutputStream

/** Publish only completed writes, with the temporary file on the same filesystem. */
internal fun File.replaceSafely(write: (FileOutputStream) -> Unit) {
    val temp = File.createTempFile("atelier-", ".tmp", parentFile)
    try {
        FileOutputStream(temp).use { stream ->
            write(stream)
            stream.fd.sync()
        }
        if (!temp.renameTo(this)) {
            // Windows JVMs cannot rename over an existing file with File.renameTo.
            // Never delete the previous good copy before a successful replacement.
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                java.nio.file.Files.move(temp.toPath(),toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } else throw java.io.IOException("Could not update local storage.")
        }
    } finally {
        temp.delete()
    }
}

internal fun File.replaceText(value: String) = replaceSafely { it.write(value.toByteArray()) }
