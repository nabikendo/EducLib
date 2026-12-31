package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/** Parte Android do backup (arquivos, compartilhamento). O formato e a validação ficam em [BackupFormat]. */
object BackupManager {
    const val CURRENT_FORMAT_VERSION = BackupFormat.CURRENT_FORMAT_VERSION
    const val MAX_BACKUP_BYTES = BackupFormat.MAX_BACKUP_BYTES

    fun toJson(snapshot: BackupSnapshot): String = BackupFormat.toJson(snapshot)

    fun fromJson(json: String): BackupPayload? = BackupFormat.fromJson(json)

    fun preview(json: String): BackupPreview = BackupFormat.preview(json)

    fun validate(payload: BackupPayload): String? = BackupFormat.validate(payload)

    /** Apaga [file] só se for um temporário criado pelo app; qualquer outro arquivo é da pessoa. */
    fun forgetTemporary(context: Context, file: File) {
        if (file.canonicalFile.parentFile == context.cacheDir.canonicalFile && file.name.startsWith("restore_")) file.delete()
    }

    fun readText(context: Context, uri: Uri): String? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_BACKUP_BYTES) { BackupFormat.TOO_BIG }
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }

    /** Lança [BackupTooBigException] se os dados passam do limite que o próprio EducLib abre. */
    fun getShareIntent(context: Context, snapshot: BackupSnapshot): Intent {
        val file = SharedFiles.file(context, "EducLib_backup_v2.json")
        file.writeBytes(BackupFormat.toFile(snapshot))
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Backup do EducLib")
            putExtra(Intent.EXTRA_TEXT, "Cópia dos dados da biblioteca. Este arquivo contém dados de leitores; compartilhe apenas em local privado.")
            // Android 18 removeu a permissão implícita de arquivos compartilhados: o ClipData concede a leitura explicitamente.
            clipData = android.content.ClipData.newRawUri("Backup do EducLib", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun getShareBooksCsvIntent(context: Context, books: List<BookEntity>): Intent? = runCatching {
        val sb = StringBuilder()
        sb.append("ID,Titulo,Autor,Genero,Ano,Quantidade Total,Quantidade Disponivel,Localizacao,ISBN\n")
        books.forEach { book ->
            sb.append("${book.id},${csvCell(book.title)},${csvCell(book.author)},${csvCell(book.genre)},")
            sb.append("${book.year.takeIf { it > 0 } ?: ""},${book.totalQuantity},${book.availableQuantity},${csvCell(book.location)},${csvCell(book.isbn)}\n")
        }
        val file = SharedFiles.file(context, "acervo_livros.csv")
        file.writeText(sb.toString())
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Relatório do Acervo - EducLib")
            putExtra(Intent.EXTRA_TEXT, "Arquivo CSV do acervo de livros.")
            clipData = android.content.ClipData.newRawUri("Acervo CSV", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }.getOrNull()
}
