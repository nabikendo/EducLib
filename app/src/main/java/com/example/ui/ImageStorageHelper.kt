package com.example.ui

import android.content.Context
import android.net.Uri
import java.io.File

object ImageStorageHelper {
    /**
     * Copies a selected image into persistent private app storage and returns its absolute path.
     * With a [vault] (reader photos), the file is stored encrypted.
     */
    fun saveImageToInternalStorage(
        context: Context,
        uri: Uri,
        directoryName: String = "book_photos",
        filePrefix: String = "book",
        vault: com.example.data.PhotoVault? = null
    ): String? = runCatching {
        val directory = File(context.filesDir, directoryName).apply {
            check(isDirectory || mkdirs()) { "Não foi possível preparar o armazenamento de fotos." }
        }
        val targetFile = File(directory, "${filePrefix}_${System.nanoTime()}.jpg")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Não foi possível abrir a imagem selecionada.")
            input.use { source ->
                val image = com.example.data.SafeImage.reencode(source) ?: error("O arquivo escolhido não é uma imagem que o app consiga ler.")
                if (vault != null) vault.save(targetFile, image) else targetFile.writeBytes(image)
            }
            targetFile.absolutePath
        } catch (exception: Exception) {
            targetFile.delete()
            throw exception
        }
    }.getOrElse { exception ->
        android.util.Log.w("ImageStorageHelper", "Could not persist selected image.", exception)
        null
    }
}
