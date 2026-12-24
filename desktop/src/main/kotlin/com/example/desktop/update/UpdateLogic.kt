package com.example.desktop.update

import java.io.File
import java.nio.file.Path
import java.security.MessageDigest

/** Versão no formato X.Y.Z. Versões com sufixo (ex.: 1.2.0-beta) não são aceitas. */
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""(\d+)\.(\d+)\.(\d+)""")

        fun parse(text: String): SemVer? = PATTERN.matchEntire(text.trim())?.let {
            val (a, b, c) = it.destructured
            SemVer(a.toIntOrNull() ?: return null, b.toIntOrNull() ?: return null, c.toIntOrNull() ?: return null)
        }
    }
}

/** Arquivo publicado numa release do GitHub. */
data class ReleaseAsset(val name: String, val downloadUrl: String, val size: Long)

/** Release como vem da API do GitHub, já reduzida aos campos usados. */
data class ReleaseInfo(val tag: String, val draft: Boolean, val prerelease: Boolean, val assets: List<ReleaseAsset>)

/** Plataforma do instalador que o app deve oferecer. */
enum class InstallerPlatform(val assetSuffix: String) {
    WINDOWS(".msi"),
    LINUX_APPIMAGE(".AppImage");

    companion object {
        /** Windows usa o .msi; Linux usa o AppImage, que roda sem instalação. */
        fun current(osName: String = System.getProperty("os.name") ?: ""): InstallerPlatform? = when {
            osName.startsWith("Windows", ignoreCase = true) -> WINDOWS
            osName.startsWith("Linux", ignoreCase = true) -> LINUX_APPIMAGE
            else -> null
        }
    }
}

/** Atualização validada: instalador, arquivo de checksums e a assinatura dele, todos da mesma release. */
data class AvailableUpdate(
    val version: SemVer,
    val installer: ReleaseAsset,
    val checksums: ReleaseAsset,
    val checksumsSignature: ReleaseAsset,
)

object UpdatePolicy {
    const val TAG_PREFIX = "desktop-v"
    const val CHECKSUMS_NAME = "SHA256SUMS.txt"
    const val CHECKSUMS_SIGNATURE_NAME = CHECKSUMS_NAME + UpdateSignature.SIGNATURE_SUFFIX

    /** Nome do instalador: `EducLib-Desktop-<versão>-...`. A versão do computador sai daqui. */
    private val INSTALLER_NAME = Regex("""^EducLib-Desktop-(\d+\.\d+\.\d+)-""")

    /**
     * Escolhe a release com o instalador de desktop mais novo que a versão atual. Ignora rascunhos,
     * pré-lançamentos e releases sem o instalador, o SHA256SUMS.txt ou a assinatura dele
     * (SHA256SUMS.txt.sig). Releases antigas, de antes da assinatura, ficam de fora; como são de versões
     * menores que a atual, isso não esconde nenhuma atualização.
     *
     * A versão vem do nome do instalador, então serve tanto para releases `desktop-vX.Y.Z` quanto para
     * uma release do Android (`v16.6.0`) que tenha os instaladores anexados. Em tags `desktop-v…`,
     * a versão da tag precisa continuar igual à do instalador.
     */
    fun newestNewerRelease(releases: List<ReleaseInfo>, current: SemVer, platform: InstallerPlatform): AvailableUpdate? =
        releases.asSequence()
            .filter { !it.draft && !it.prerelease }
            .mapNotNull { release ->
                val installer = release.assets.firstOrNull {
                    it.name.endsWith(platform.assetSuffix) && INSTALLER_NAME.containsMatchIn(it.name)
                } ?: return@mapNotNull null
                val version = SemVer.parse(INSTALLER_NAME.find(installer.name)!!.groupValues[1])
                    ?: return@mapNotNull null
                if (release.tag.startsWith(TAG_PREFIX)) {
                    val tagVersion = SemVer.parse(release.tag.removePrefix(TAG_PREFIX)) ?: return@mapNotNull null
                    if (tagVersion.compareTo(version) != 0) return@mapNotNull null
                }
                if (version <= current) return@mapNotNull null
                val checksums = release.assets.firstOrNull { it.name == CHECKSUMS_NAME } ?: return@mapNotNull null
                val signature = release.assets.firstOrNull { it.name == CHECKSUMS_SIGNATURE_NAME } ?: return@mapNotNull null
                AvailableUpdate(version, installer, checksums, signature)
            }
            .maxByOrNull { it.version }

    /** Só baixamos de endereços do próprio repositório, para o app não seguir URLs arbitrárias. */
    fun isTrustedUrl(url: String): Boolean =
        url.startsWith("https://github.com/nabikendo/EducLib/releases/download/") ||
            url.startsWith("https://api.github.com/repos/nabikendo/EducLib/")
}

/** Lê o SHA256SUMS.txt no formato que `sha256sum` escreve: "<hex>  <nome>" ou "<hex> *<nome>". */
fun parseChecksums(text: String): Map<String, String> =
    text.lineSequence()
        .mapNotNull { line ->
            Regex("""^([0-9a-fA-F]{64}) [ *](.+)$""").matchEntire(line.trimEnd())?.destructured
                ?.let { (hash, name) -> name.trim() to hash.lowercase() }
        }
        .toMap()

fun sha256Of(file: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.toFile().inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Confere o arquivo baixado com o hash publicado. Em caso de divergência, o arquivo é apagado. */
fun verifyDownload(file: File, expectedSha256: String): Boolean {
    val ok = sha256Of(file.toPath()).equals(expectedSha256, ignoreCase = true)
    if (!ok) file.delete()
    return ok
}
