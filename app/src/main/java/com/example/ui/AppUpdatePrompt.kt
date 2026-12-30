package com.example.ui

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val UPDATE_PREFERENCES = "app_update_preferences"
private const val KEY_LAST_CHECKED_AT = "last_checked_at"
private const val KEY_DISMISSED_TAG = "dismissed_release_tag"
private const val KEY_DISMISSED_AT = "dismissed_release_at"
private const val KEY_CACHED_TAG = "cached_release_tag"
private const val KEY_CACHED_VERSION = "cached_release_version"
private const val KEY_CACHED_APK_URL = "cached_release_apk_url"
private const val KEY_CACHED_PAGE_URL = "cached_release_page_url"
private val RELEASE_CHECK_INTERVAL_MS = TimeUnit.HOURS.toMillis(12)
private const val LATEST_RELEASE_URL = "https://api.github.com/repos/nabikendo/EducLib/releases/latest"

/**
 * Resultado de uma procura por atualização. Uma consulta que falhou não é a mesma coisa que estar
 * em dia: sem essa diferença, uma rede fora do ar ou um limite do GitHub apareciam como
 * "você está na versão mais recente", e a pessoa ficava numa versão antiga sem saber.
 */
internal sealed interface UpdateCheck {
    data class Found(val release: AvailableRelease) : UpdateCheck
    object UpToDate : UpdateCheck
    data class Failed(val message: String) : UpdateCheck
}

/** O que dizer quando o GitHub recusa a consulta, em palavras do dia a dia. */
internal fun updateCheckFailureMessage(httpCode: Int): String = when (httpCode) {
    403, 429 -> "O GitHub recusou a consulta agora porque esta rede fez pedidos demais. Tente de novo mais tarde."
    in 500..599 -> "O GitHub está fora do ar agora. Tente de novo mais tarde."
    else -> "Não foi possível consultar as atualizações (erro $httpCode)."
}

internal const val UPDATE_CHECK_OFFLINE_MESSAGE =
    "Não foi possível consultar as atualizações. Confira a internet e tente de novo."

internal data class AvailableRelease(
    val tagName: String,
    val versionName: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String
)

internal object AppUpdateChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    /**
     * Procura uma versão nova no GitHub. A verificação automática acontece no máximo a cada 12 horas;
     * com [force] (o botão "Procurar atualização" em Ajustes) ela consulta na hora.
     */
    /** Versão simples para o aviso automático, que só age quando há uma versão nova. */
    suspend fun findUpdate(context: Context, currentVersion: String, force: Boolean = false): AvailableRelease? =
        (findUpdateResult(context, currentVersion, force) as? UpdateCheck.Found)?.release

    suspend fun findUpdateResult(context: Context, currentVersion: String, force: Boolean = false): UpdateCheck = withContext(Dispatchers.IO) {
        // Cópia da Play Store: quem atualiza é a loja, o GitHub nem é consultado.
        if (AppPrefs.updatesViaPlay(context)) return@withContext UpdateCheck.UpToDate
        val preferences = context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val cachedUpdate = readCachedUpdate(preferences, currentVersion)
        val lastCheckedAt = preferences.getLong(KEY_LAST_CHECKED_AT, 0L)

        if (!force && now - lastCheckedAt < RELEASE_CHECK_INTERVAL_MS) {
            return@withContext cachedUpdate?.let { UpdateCheck.Found(it) } ?: UpdateCheck.UpToDate
        }

        // Record the attempt before networking so an outage cannot cause a request on every app launch.
        preferences.edit().putLong(KEY_LAST_CHECKED_AT, now).apply()

        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "EducLib-Android")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    clearCachedRelease(preferences)
                    return@withContext UpdateCheck.UpToDate
                }
                if (!response.isSuccessful) {
                    return@withContext cachedUpdate?.let { UpdateCheck.Found(it) }
                        ?: UpdateCheck.Failed(updateCheckFailureMessage(response.code))
                }

                val body = response.body?.string()
                    ?: return@withContext cachedUpdate?.let { UpdateCheck.Found(it) }
                        ?: UpdateCheck.Failed(UPDATE_CHECK_OFFLINE_MESSAGE)
                val release = JSONObject(body)
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) {
                    clearCachedRelease(preferences)
                    return@withContext UpdateCheck.UpToDate
                }

                val tagName = release.optString("tag_name").trim()
                val versionName = tagName.removePrefix("v").removePrefix("V")
                if (tagName.isBlank() || !isVersionNewer(versionName, currentVersion)) {
                    clearCachedRelease(preferences)
                    return@withContext UpdateCheck.UpToDate
                }

                val assets = release.optJSONArray("assets")
                if (assets == null) {
                    clearCachedRelease(preferences)
                    return@withContext UpdateCheck.UpToDate
                }

                var apkDownloadUrl: String? = null
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkDownloadUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        if (apkDownloadUrl != null) break
                    }
                }

                if (apkDownloadUrl == null) {
                    clearCachedRelease(preferences)
                    return@withContext UpdateCheck.UpToDate
                }

                val availableRelease = AvailableRelease(
                    tagName = tagName,
                    versionName = versionName,
                    apkDownloadUrl = apkDownloadUrl,
                    releasePageUrl = release.optString("html_url")
                )
                preferences.edit()
                    .putString(KEY_CACHED_TAG, availableRelease.tagName)
                    .putString(KEY_CACHED_VERSION, availableRelease.versionName)
                    .putString(KEY_CACHED_APK_URL, availableRelease.apkDownloadUrl)
                    .putString(KEY_CACHED_PAGE_URL, availableRelease.releasePageUrl)
                    .apply()
                UpdateCheck.Found(availableRelease)
            }
        } catch (exception: Exception) {
            Log.w("AppUpdateChecker", "Release check failed; continuing without blocking the app.", exception)
            cachedUpdate?.let { UpdateCheck.Found(it) } ?: UpdateCheck.Failed(UPDATE_CHECK_OFFLINE_MESSAGE)
        }
    }


    @Suppress("DEPRECATION")
    suspend fun downloadApk(context: Context, release: AvailableRelease): Uri = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(release.apkDownloadUrl)
        require(parsed.scheme == "https" && parsed.host == "github.com") {
            "A atualização deve vir do GitHub por HTTPS."
        }
        val request = Request.Builder().url(release.apkDownloadUrl).get().build()
        val destination = com.example.data.SharedFiles.update(context)
        val staging = File(destination.parentFile, "EducLib.tmp")
        try {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Falha no download: HTTP ${response.code}" }
                val length = response.body?.contentLength() ?: -1L
                check(length <= 200L * 1024 * 1024) { "O arquivo excede o limite permitido." }
                val body = response.body ?: error("O download não contém dados.")
                body.byteStream().use { input ->
                    staging.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var count = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            check(count <= 200L * 1024 * 1024) { "Arquivo APK muito grande." }
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            check(staging.length() > 0L) { "Arquivo APK vazio." }
            val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archive = context.packageManager.getPackageArchiveInfo(staging.absolutePath, signingFlags)
                ?: error("Não foi possível ler o APK baixado.")
            check(archive.packageName == context.packageName) {
                "O APK não pertence ao EducLib."
            }
            check(archive.versionName == release.versionName) {
                "A versão informada pela release não corresponde à versão do APK."
            }
            val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                archive.longVersionCode
            } else {
                archive.versionCode.toLong()
            }
            check(archiveVersionCode > BuildConfig.VERSION_CODE.toLong()) {
                "O APK não é uma versão superior à instalada."
            }
            val installed = context.packageManager.getPackageInfo(context.packageName, signingFlags)
            val archiveCertificates = certificateDigests(archive)
            check(archiveCertificates.isNotEmpty() && archiveCertificates == certificateDigests(installed)) {
                "O certificado do APK não corresponde ao aplicativo instalado."
            }
            check(staging.renameTo(destination)) { "Não foi possível finalizar o download." }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destination)
        } finally {
            staging.delete()
        }
    }

    private fun clearCachedRelease(preferences: SharedPreferences) {
        preferences.edit()
            .remove(KEY_CACHED_TAG)
            .remove(KEY_CACHED_VERSION)
            .remove(KEY_CACHED_APK_URL)
            .remove(KEY_CACHED_PAGE_URL)
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun certificateDigests(packageInfo: PackageInfo): Set<String> {
        val signatures = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        }).orEmpty()
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        }.toSet()
    }

    private fun readCachedUpdate(preferences: SharedPreferences, currentVersion: String): AvailableRelease? {
        val tagName = preferences.getString(KEY_CACHED_TAG, null) ?: return null
        val versionName = preferences.getString(KEY_CACHED_VERSION, null) ?: return null
        val apkUrl = preferences.getString(KEY_CACHED_APK_URL, null) ?: return null
        val pageUrl = preferences.getString(KEY_CACHED_PAGE_URL, null).orEmpty()
        if (!isVersionNewer(versionName, currentVersion)) return null
        return AvailableRelease(tagName, versionName, apkUrl, pageUrl)
    }

    internal fun isVersionNewer(latest: String, current: String): Boolean {
        val latestParts = numericVersionParts(latest)
        val currentParts = numericVersionParts(current)
        if (latestParts.isEmpty() || currentParts.isEmpty()) return false

        for (index in 0 until maxOf(latestParts.size, currentParts.size)) {
            val comparison = (latestParts.getOrNull(index) ?: 0).compareTo(currentParts.getOrNull(index) ?: 0)
            if (comparison != 0) return comparison > 0
        }
        return false
    }

    private fun numericVersionParts(value: String): List<Int> {
        val normalized = value.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        val pieces = normalized.split('.')
        if (pieces.isEmpty() || pieces.any { it.toIntOrNull() == null }) return emptyList()
        return pieces.map { it.toInt() }
    }
}

/**
 * Abre o instalador do Android para o APK baixado. Se o EducLib ainda não puder instalar apps,
 * leva para a tela de permissão e devolve uma mensagem; senão devolve null.
 */
internal fun launchInstaller(context: Context, uri: Uri): String? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Autorize o EducLib a instalar apps e toque de novo em Baixar e instalar."
    }
    context.startActivity(
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    return null
}

@Composable
fun AppUpdatePrompt() {
    val context = LocalContext.current
    if (AppPrefs.updatesViaPlay(context)) return
    val scope = rememberCoroutineScope()
    val preferences = remember(context) {
        context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
    }
    var availableRelease by remember { mutableStateOf<AvailableRelease?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val update = AppUpdateChecker.findUpdate(context, BuildConfig.VERSION_NAME)
        val postponed = update != null && preferences.getString(KEY_DISMISSED_TAG, null) == update.tagName &&
            System.currentTimeMillis() - preferences.getLong(KEY_DISMISSED_AT, 0L) < TimeUnit.DAYS.toMillis(1)
        if (update != null && !postponed) {
            availableRelease = update
        }
    }

    val update = availableRelease ?: return
    val dismissForLater = {
        if (!downloading) {
            preferences.edit().putString(KEY_DISMISSED_TAG, update.tagName)
                .putLong(KEY_DISMISSED_AT, System.currentTimeMillis()).apply()
            availableRelease = null
        }
    }

    EducDialog(
        onDismiss = dismissForLater,
        title = "Atualização disponível",
        subtitle = "Versão ${update.versionName}",
        maxWidth = 460.dp,
        actions = {
            TextButton(enabled = !downloading, onClick = dismissForLater) { Text("Mais tarde") }
            androidx.compose.material3.Button(
                enabled = !downloading,
                onClick = {
                    downloading = true
                    error = null
                    scope.launch {
                        try {
                            val uri = AppUpdateChecker.downloadApk(context, update)
                            error = launchInstaller(context, uri)
                            if (error == null) availableRelease = null
                        } catch (exception: Exception) {
                            Log.w("AppUpdatePrompt", "In-app update failed.", exception)
                            error = exception.message ?: "Erro desconhecido."
                        } finally {
                            downloading = false
                        }
                    }
                }
            ) { Text(if (downloading) "Baixando…" else "Atualizar agora") }
        }
    ) {
        Text(
            when {
                downloading -> "Baixando a nova versão. O Android pede confirmação para instalar."
                error != null -> "Não foi possível preparar a atualização: $error"
                else -> "O EducLib baixa o APK do GitHub, confere a assinatura e abre o instalador do Android. Seus dados continuam no aparelho."
            },
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
        )
        if (downloading) DownloadLine()
    }
}
