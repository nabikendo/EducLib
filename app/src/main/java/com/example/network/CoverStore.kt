package com.example.network

import android.content.Context
import com.example.data.SafeImage
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * Capas ficam no aparelho, não como endereço: aparecem sem internet, entram na cópia com fotos, e
 * abrir o acervo não avisa site nenhum sobre os livros da escola.
 */
object CoverStore {
    private const val MAX_BYTES = 6L * 1024 * 1024
    private fun previews(context: Context) = File(context.cacheDir, "capas").apply { mkdirs() }

    /** Baixa e confere uma capa. null se não for HTTPS, não existir ou for só um aviso de "sem capa". */
    suspend fun fetch(context: Context, url: String): File? = runInterruptible(Dispatchers.IO) {
        val address = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return@runInterruptible null
        val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        val target = File(previews(context), "$name.jpg")
        if (target.length() > 0) return@runInterruptible target
        runCatching {
            BookSearch.images.newCall(Request.Builder().url(address).header("User-Agent", "EducLib-Android").build()).execute().use { r ->
                val source = r.body?.source()
                if (!r.isSuccessful || source == null || source.request(MAX_BYTES + 1)) return@use null
                val bytes = source.buffer.readByteArray()
                val (w, h) = SafeImage.size(bytes) ?: return@use null
                if (!SafeImage.looksLikeCover(w, h)) return@use null
                val clean = SafeImage.reencode(ByteArrayInputStream(bytes)) ?: return@use null
                val staging = File.createTempFile("capa", ".tmp", previews(context))
                staging.writeBytes(clean)
                if (staging.renameTo(target)) target else null
            }
        }.getOrNull()
    }

    /** Leva a capa escolhida para a pasta permanente. Devolve o próprio caminho se já estava guardada. */
    suspend fun keep(context: Context, path: String?): String? {
        if (path.isNullOrBlank()) return path
        val file = if (path.startsWith("http")) fetch(context, path) ?: return path else File(path)
        if (file.parentFile != previews(context) || !file.isFile) return path
        return runInterruptible(Dispatchers.IO) {
            val target = File(File(context.filesDir, "book_photos").apply { mkdirs() }, "book_${System.nanoTime()}.jpg")
            file.copyTo(target)
            target.absolutePath
        }
    }
}
