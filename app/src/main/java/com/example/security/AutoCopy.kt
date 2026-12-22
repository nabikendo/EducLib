package com.example.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.BackupCrypto
import com.example.data.LibraryRepository
import com.example.data.PortableMediaBackup
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cópia com senha, toda semana, numa pasta escolhida pela pessoa. A senha fica guardada cifrada por uma
 * chave do Android que não sai deste aparelho; sem isso o app não teria como trancar a cópia sozinho.
 */
object AutoCopy {
    const val KEEP = 4
    private const val PREFS = "educlib_copia_semanal"
    private const val WORK = "educlib_copia_semanal"
    private const val KEY = "educlib_copia_semanal"
    private val pattern = Regex("EducLib_semanal_\\d{4}-\\d{2}-\\d{2}\\.educlib")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isEnabled(context: Context) = prefs(context).getString("pasta", null) != null
    fun lastSuccess(context: Context): Long? = prefs(context).getLong("ultima", 0).takeIf { it > 0 }
    fun lastProblem(context: Context): String? = prefs(context).getString("problema", null)

    /** Fotos que não puderam ser lidas na última cópia, que saiu sem elas. */
    fun lastMissingPhotos(context: Context): Int = prefs(context).getInt("fotos_faltando", 0)

    fun fileName(now: Long): String = "EducLib_semanal_${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(now))}.educlib"

    /** Só entram arquivos com exatamente o nome que o app usa: nada mais da pasta é tocado. */
    fun toDelete(names: List<String>): List<String> = names.filter { pattern.matches(it) }.sortedDescending().drop(KEEP)

    /** Liga e já faz a primeira cópia. Devolve o problema, ou null se deu certo. */
    suspend fun enable(context: Context, folder: Uri, password: String): String? {
        return runCatching {
            context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            prefs(context).edit().putString("pasta", folder.toString()).putString("senha", seal(password)).remove("problema").apply()
            run(context)?.let { error(it) }
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<AutoCopyWorker>(7, TimeUnit.DAYS).setInitialDelay(7, TimeUnit.DAYS).build()
            )
            null
        }.getOrElse { e -> disable(context); e.message ?: "Não foi possível gravar nesta pasta." }
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        prefs(context).getString("pasta", null)?.let { p -> runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(p), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        prefs(context).edit().clear().apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY) }
    }

    /** Faz uma cópia agora. Devolve o problema, ou null. As antigas só saem depois que a nova está gravada. */
    internal suspend fun run(context: Context, now: Long = System.currentTimeMillis()): String? = withContext(Dispatchers.IO) {
        val tree = prefs(context).getString("pasta", null)?.let(Uri::parse) ?: return@withContext "A pasta não está mais escolhida."
        val open = File.createTempFile("restore_", ".zip", context.cacheDir)
        var missing = 0
        val problem = runCatching {
            val password = unseal(prefs(context).getString("senha", null) ?: error("Escolha a senha de novo."))
            // Uma foto perdida não pode deixar a biblioteca sem cópia: sai sem ela, e Ajustes avisa.
            missing = open.outputStream().use { PortableMediaBackup.write(context, LibraryRepository(AppDatabase.getDatabase(context)).createBackupSnapshot(), it, allowMissing = true) }.size
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = fileName(now)
            children(context, tree).filter { it.second == name }.forEach { DocumentsContract.deleteDocument(context.contentResolver, it.first) }
            val target = DocumentsContract.createDocument(context.contentResolver, parent, "application/octet-stream", name) ?: error("A pasta escolhida não aceitou o arquivo.")
            try {
                (context.contentResolver.openOutputStream(target) ?: error("A pasta escolhida não aceitou o arquivo.")).buffered().use { out -> open.inputStream().use { BackupCrypto.encrypt(password, it, out) } }
            } catch (e: Exception) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }; throw e }
            val all = children(context, tree)
            val old = toDelete(all.map { it.second })
            all.filter { it.second in old }.forEach { runCatching { DocumentsContract.deleteDocument(context.contentResolver, it.first) } }
        }.exceptionOrNull()
        open.delete()
        val text = problem?.let { if (it is SecurityException) "O EducLib perdeu o acesso à pasta. Escolha de novo." else it.message ?: "Não foi possível gravar a cópia." }
        prefs(context).edit().apply { if (text == null) putLong("ultima", now).putInt("fotos_faltando", missing).remove("problema") else putString("problema", text) }.apply()
        text
    }

    private fun children(context: Context, tree: Uri): List<Pair<Uri, String>> {
        val list = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return context.contentResolver.query(list, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            buildList { while (c.moveToNext()) add(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)) to c.getString(1)) }
        }.orEmpty()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private fun seal(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun unseal(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12)) }
        return runCatching { String(cipher.doFinal(bytes, 12, bytes.size - 12)) }.getOrElse { error("Escolha a senha de novo.") }
    }
}

class AutoCopyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when {
        !AutoCopy.isEnabled(applicationContext) -> Result.success()
        AutoCopy.run(applicationContext) == null -> Result.success()
        // Pasta num cartão ou drive fora do ar: tenta de novo mais tarde; o problema aparece em Ajustes.
        runAttemptCount < 5 -> Result.retry()
        else -> Result.success()
    }
}
