package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * A única pasta que outros apps podem ler, e só o arquivo que a pessoa compartilhou. O banco e as fotos
 * de leitores ficam fora do alcance do FileProvider.
 */
object SharedFiles {
    private const val KEEP_MS = 60 * 60 * 1000L

    fun file(context: Context, name: String): File =
        File(File(context.cacheDir, "compartilhar").apply { mkdirs() }, name)

    fun update(context: Context): File = File(File(context.cacheDir, "atualizacao").apply { mkdirs() }, "EducLib.apk")

    /**
     * Apaga cópias com dados de leitores que já cumpriram o papel. Uma hora dá tempo de o app de
     * destino terminar de ler; os nomes antigos são das versões até a 16.9.
     */
    fun cleanUp(context: Context, now: Long = System.currentTimeMillis()) {
        File(context.cacheDir, "compartilhar").listFiles().orEmpty()
            .filter { now - it.lastModified() > KEEP_MS }.forEach { it.delete() }
        context.cacheDir.listFiles().orEmpty().filter {
            it.name == "EducLib_backup_v2.json" || it.name == "acervo_livros.csv" || it.name.startsWith("comprovante_emprestimo_") ||
                it.name.startsWith("educLib-update") || (it.name.startsWith("restore_") && now - it.lastModified() > KEEP_MS)
        }.forEach { it.deleteRecursively() }
        // Até a 17.4.0, cada alteração deixava aqui os dados dos leitores em texto, ao lado do banco cifrado.
        listOf("library_backup_auto.json", "library_backup_auto.tmp").forEach { File(context.filesDir, it).delete() }
    }
}

/**
 * Regrava uma imagem antes de guardar: confere que é imagem mesmo, limita o tamanho e descarta os
 * metadados. Fotos de celular levam a localização de onde foram tiradas, e aqui há fotos de alunos.
 */
object SafeImage {
    private const val MAX_BYTES = 25 * 1024 * 1024
    private const val MAX_SIDE = 1600

    fun reencode(input: InputStream): ByteArray? {
        val raw = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (raw.size() + n > MAX_BYTES) return null
            raw.write(buffer, 0, n)
        }
        val bytes = raw.toByteArray()
        val bounds = size(bytes) ?: return null
        var sample = 1
        while (maxOf(bounds.first, bounds.second) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            when (runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            }
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        return ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    fun size(bytes: ByteArray): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    fun looksLikeCover(width: Int, height: Int): Boolean = com.example.network.looksLikeCover(width, height)
}
