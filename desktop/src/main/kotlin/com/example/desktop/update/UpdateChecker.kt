package com.example.desktop.update

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.PublicKey
import java.time.Duration

/** Acesso HTTP mínimo, trocável em testes. Só aceita endereços confiáveis (ver [UpdatePolicy.isTrustedUrl]). */
interface UpdateHttp {
    /** Corpo da resposta, byte a byte: a assinatura vale para os bytes exatos do arquivo. */
    fun getBytes(url: String, maxBytes: Long): ByteArray

    fun getText(url: String, maxBytes: Long): String = String(getBytes(url, maxBytes), Charsets.UTF_8)

    /** Baixa para [target] e devolve o caminho. Apaga o arquivo parcial se der erro. */
    fun download(url: String, target: Path, maxBytes: Long): Path
}

/**
 * Cliente real. Envia só um User-Agent genérico: nenhum dado do leitor, da escola ou do
 * computador sai daqui. A única coisa consultada é a API pública de releases do GitHub.
 */
class JdkUpdateHttp(private val client: HttpClient = defaultClient()) : UpdateHttp {
    override fun getBytes(url: String, maxBytes: Long): ByteArray {
        val response = send(url, HttpResponse.BodyHandlers.ofByteArray())
        if (response.body().size > maxBytes) throw IOException("Resposta maior que o limite permitido.")
        return response.body()
    }

    override fun download(url: String, target: Path, maxBytes: Long): Path {
        target.parent?.let { Files.createDirectories(it) }
        try {
            val response = send(url, HttpResponse.BodyHandlers.ofInputStream())
            response.body().use { copyWithLimit(it, target, maxBytes) }
            return target
        } catch (e: Exception) {
            Files.deleteIfExists(target)
            throw e
        }
    }

    private fun <T> send(url: String, handler: HttpResponse.BodyHandler<T>): HttpResponse<T> {
        require(UpdatePolicy.isTrustedUrl(url)) { "Endereço de atualização não confiável." }
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(60))
            .header("Accept", "application/vnd.github+json, application/octet-stream, text/plain")
            .header("User-Agent", "EducLib-Desktop-Updater")
            .GET()
            .build()
        val response = client.send(request, handler)
        if (response.statusCode() !in 200..299) {
            (response.body() as? java.io.Closeable)?.close()
            throw IOException("Servidor respondeu ${response.statusCode()}.")
        }
        return response
    }

    companion object {
        fun defaultClient(): HttpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build()
    }
}

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val update: AvailableUpdate) : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

class DesktopUpdateChecker(
    private val http: UpdateHttp,
    private val current: SemVer,
    private val platform: InstallerPlatform?,
    /** Chave que assina o SHA256SUMS.txt das releases. Sem ela, nenhum instalador é aceito. */
    private val signingKey: PublicKey? = runCatching { UpdateSignature.embeddedPublicKey() }.getOrNull(),
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val releasesAdapter = moshi.adapter<List<GithubRelease>>(
        com.squareup.moshi.Types.newParameterizedType(List::class.java, GithubRelease::class.java)
    )

    /** Consulta a lista de releases (não só /latest, porque releases de desktop não são marcadas como latest). */
    fun check(): UpdateCheck {
        val target = platform ?: return UpdateCheck.Failed("Sistema não suportado pelo atualizador.")
        return try {
            val releases = parseReleases(http.getText(RELEASES_URL, maxBytes = 1_000_000))
            UpdatePolicy.newestNewerRelease(releases, current, target)?.let { UpdateCheck.Available(it) }
                ?: UpdateCheck.UpToDate
        } catch (e: Exception) {
            UpdateCheck.Failed("Não foi possível verificar atualizações agora.")
        }
    }

    /**
     * Confere a assinatura do SHA256SUMS.txt, baixa o instalador, confere o SHA-256 dele contra essa
     * lista e só então devolve o caminho. Não executa nada: quem instala é o usuário.
     */
    fun download(update: AvailableUpdate, dir: Path): Path {
        val name = update.installer.name
        require(SAFE_FILE_NAME.matches(name)) { "Nome de arquivo inesperado na release." }
        val key = signingKey ?: throw IOException("Esta versão do EducLib não tem a chave para conferir a assinatura. Baixe a atualização pela página do projeto no GitHub.")
        val sumsBytes = http.getBytes(update.checksums.downloadUrl, maxBytes = 64 * 1024)
        val signature = http.getBytes(update.checksumsSignature.downloadUrl, maxBytes = 1024)
        if (!UpdateSignature.verify(sumsBytes, signature, key)) {
            throw IOException("A assinatura da lista de instaladores não confere. A atualização foi recusada.")
        }
        val sums = parseChecksums(String(sumsBytes, Charsets.UTF_8))
        val expected = sums[name] ?: throw IOException("Hash do instalador não está publicado.")
        val file = http.download(update.installer.downloadUrl, dir.resolve(name), maxBytes = 300L * 1024 * 1024)
        if (!verifyDownload(file.toFile(), expected)) throw IOException("O arquivo baixado não confere com o hash publicado. Ele foi removido.")
        // Sem isso o AppImage baixado não abre: o arquivo chega sem permissão de execução.
        if (name.endsWith(".AppImage")) file.toFile().setExecutable(true, false)
        return file
    }

    fun parseReleases(json: String): List<ReleaseInfo> =
        releasesAdapter.fromJson(json).orEmpty().map { r ->
            ReleaseInfo(
                tag = r.tagName.orEmpty(),
                draft = r.draft ?: false,
                prerelease = r.prerelease ?: false,
                assets = r.assets.orEmpty().map { ReleaseAsset(it.name.orEmpty(), it.downloadUrl.orEmpty(), it.size ?: 0L) },
            )
        }

    internal data class GithubRelease(
        @Json(name = "tag_name") val tagName: String?,
        val draft: Boolean?,
        val prerelease: Boolean?,
        val assets: List<GithubAsset>?,
    )

    internal data class GithubAsset(
        val name: String?,
        @Json(name = "browser_download_url") val downloadUrl: String?,
        val size: Long?,
    )

    companion object {
        const val RELEASES_URL = "https://api.github.com/repos/nabikendo/EducLib/releases?per_page=30"
        private val SAFE_FILE_NAME = Regex("[A-Za-z0-9._-]+")
    }
}

/**
 * Copia [input] para [target] parando assim que passar de [maxBytes]. O limite vale durante a
 * transferência, então um arquivo grande não chega a ocupar o disco antes da recusa.
 */
internal fun copyWithLimit(input: java.io.InputStream, target: Path, maxBytes: Long) {
    Files.newOutputStream(target).use { out ->
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) throw IOException("Arquivo maior que o limite permitido.")
            out.write(buffer, 0, read)
        }
    }
}
