package com.example.network

import android.content.Context
import com.example.data.SafeImage
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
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
        val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        val target = File(previews(context), "$name.jpg")
        if (target.length() > 0) return@runInterruptible target
        val clean = download(url) ?: return@runInterruptible null
        runCatching {
            val staging = File.createTempFile("capa", ".tmp", previews(context))
            staging.writeBytes(clean)
            if (staging.renameTo(target)) target else null
        }.getOrNull()
    }

    private fun download(url: String): ByteArray? = runCatching {
        val address = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return null
        BookSearch.images.newCall(Request.Builder().url(address).header("User-Agent", "EducLib-Android").build()).execute().use { r ->
            val source = r.body?.source()
            if (!r.isSuccessful || source == null || source.request(MAX_BYTES + 1)) return@use null
            val bytes = source.buffer.readByteArray()
            val (w, h) = SafeImage.size(bytes) ?: return@use null
            if (SafeImage.looksLikeCover(w, h)) SafeImage.reencode(ByteArrayInputStream(bytes)) else null
        }
    }.getOrNull()

    /** Procura a capa de [book] na internet e a guarda. [use] recebe o caminho e diz se o livro ficou com ela. */
    suspend fun fill(context: Context, book: com.example.data.BookEntity, use: suspend (String) -> Boolean): CoverResult {
        // São muitas de uma vez: nada fica na pasta das prévias, que ocuparia o dobro do espaço.
        val answer = findCover(book) { url -> runInterruptible(Dispatchers.IO) { download(url) } }
        val bytes = answer.cover ?: return CoverResult.NotFound(answer.bases)
        val file = permanent(context)
        var used = false
        try {
            withContext(Dispatchers.IO) { file.writeBytes(bytes) }
            used = use(file.absolutePath)
        } finally { if (!used) file.delete() }
        return if (used) CoverResult.Saved else CoverResult.NotFound(answer.bases)
    }

    /** Baixar muitas capas por conta própria só fora dos dados móveis. */
    fun freeOfCharge(context: Context): Boolean =
        context.getSystemService(android.net.ConnectivityManager::class.java)?.let { it.activeNetwork != null && !it.isActiveNetworkMetered } == true

    /** Leva a capa escolhida para a pasta permanente. Devolve o próprio caminho se já estava guardada. */
    suspend fun keep(context: Context, path: String?): String? {
        if (path.isNullOrBlank()) return path
        val file = if (path.startsWith("http")) fetch(context, path) ?: return path else File(path)
        if (file.parentFile != previews(context) || !file.isFile) return path
        return runInterruptible(Dispatchers.IO) {
            permanent(context).also { file.copyTo(it) }.absolutePath
        }
    }

    private fun permanent(context: Context) = File(File(context.filesDir, "book_photos").apply { mkdirs() }, "book_${System.nanoTime()}.jpg")
}
