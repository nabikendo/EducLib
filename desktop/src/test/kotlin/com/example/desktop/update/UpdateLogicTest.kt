package com.example.desktop.update

import com.example.desktop.AppVersion
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateLogicTest {
    private val tmp: Path = Files.createTempDirectory("educlib-update")

    @AfterTest
    fun cleanUp() {
        tmp.toFile().deleteRecursively()
    }

    private fun hex(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val baseUrl = "https://github.com/nabikendo/EducLib/releases/download/"
    private fun asset(name: String, size: Long = 10) = ReleaseAsset(name, baseUrl + "x/$name", size)
    private fun release(tag: String, vararg assets: ReleaseAsset, draft: Boolean = false, prerelease: Boolean = false) =
        ReleaseInfo(tag, draft, prerelease, assets.toList())

    private fun desktopRelease(version: String, draft: Boolean = false) = release(
        "desktop-v$version",
        asset("EducLib-Desktop-$version-Windows.msi"),
        asset("EducLib-Desktop-$version-Linux-x86_64.AppImage"),
        asset("SHA256SUMS.txt"),
        asset("SHA256SUMS.txt.sig"),
        draft = draft,
    )

    // Chave só destes testes. A chave real das releases fica no secret do GitHub e nunca no repositório.
    private val keys: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val otherKeys: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

    private fun sign(data: ByteArray, pair: KeyPair = keys): ByteArray =
        Signature.getInstance("Ed25519").run {
            initSign(pair.private)
            update(data)
            sign()
        }

    // ------------------------------------------------------------- versões

    @Test
    fun versionsCompareNumerically() {
        assertTrue(SemVer.parse("1.10.0")!! > SemVer.parse("1.9.9")!!)
        assertEquals(SemVer(2, 0, 1), SemVer.parse(" 2.0.1 "))
        assertNull(SemVer.parse("1.0.0-beta"))
        assertNull(SemVer.parse("1.0"))
    }

    @Test
    fun appVersionIsGeneratedFromTheBuildVersion() {
        // Não fixa o número: ele muda a cada release. Garante só que o Gradle gerou uma versão válida.
        assertNotNull(SemVer.parse(AppVersion.NAME))
    }

    // ------------------------------------------------------------- seleção de release

    @Test
    fun picksNewestUsableDesktopReleaseForThePlatform() {
        val releases = listOf(
            desktopRelease("1.0.0"),                       // igual à atual: ignorada
            desktopRelease("1.1.0"),
            desktopRelease("1.3.0", draft = true),         // rascunho
            desktopRelease("1.4.0", draft = true),
            release("desktop-v1.2.0", asset("EducLib-Desktop-1.2.0-Windows.msi")), // sem SHA256SUMS
            release("desktop-v1.5.0", asset("EducLib-Desktop-1.5.0-Windows.msi"), asset("SHA256SUMS.txt")), // sem assinatura
            release("v16.5.0", asset("EducLib-16.5.0.apk"), asset("SHA256SUMS.txt")), // APK, outra tag
        )

        val update = UpdatePolicy.newestNewerRelease(releases, SemVer(1, 0, 0), InstallerPlatform.WINDOWS)

        assertNotNull(update)
        assertEquals(SemVer(1, 1, 0), update.version)
        assertEquals("EducLib-Desktop-1.1.0-Windows.msi", update.installer.name)
        assertEquals("SHA256SUMS.txt", update.checksums.name)
        assertEquals("SHA256SUMS.txt.sig", update.checksumsSignature.name)
    }

    @Test
    fun findsInstallersAttachedToAnAndroidReleaseTag() {
        // A release do Android (`v16.6.0`) pode trazer os instaladores de desktop; a versão vem do nome do arquivo.
        val androidRelease = release(
            "v16.6.0",
            asset("EducLib-16.6.0.apk"),
            asset("EducLib-Desktop-1.2.0-Windows.msi"),
            asset("EducLib-Desktop-1.2.0-Linux-x86_64.AppImage"),
            asset("SHA256SUMS.txt"),
            asset("SHA256SUMS.txt.sig"),
        )
        val releases = listOf(desktopRelease("1.1.0"), androidRelease, release("v16.5.0", asset("EducLib-16.5.0.apk")))

        val update = UpdatePolicy.newestNewerRelease(releases, SemVer(1, 1, 0), InstallerPlatform.LINUX_APPIMAGE)

        assertNotNull(update)
        assertEquals(SemVer(1, 2, 0), update.version)
        assertEquals("EducLib-Desktop-1.2.0-Linux-x86_64.AppImage", update.installer.name)
    }

    @Test
    fun androidReleaseWithoutDesktopInstallerIsIgnoredAndDesktopTagMustMatchInstaller() {
        val onlyApk = release("v16.6.0", asset("EducLib-16.6.0.apk"), asset("SHA256SUMS.txt"))
        val mismatchedTag = release(
            "desktop-v1.5.0",
            asset("EducLib-Desktop-1.9.0-Windows.msi"),
            asset("SHA256SUMS.txt"),
            asset("SHA256SUMS.txt.sig"),
        )

        assertNull(UpdatePolicy.newestNewerRelease(listOf(onlyApk, mismatchedTag), SemVer(1, 0, 0), InstallerPlatform.WINDOWS))
    }

    @Test
    fun linuxGetsTheAppImageAndWindowsGetsTheMsi() {
        val releases = listOf(desktopRelease("1.1.0"))
        assertEquals(
            "EducLib-Desktop-1.1.0-Linux-x86_64.AppImage",
            UpdatePolicy.newestNewerRelease(releases, SemVer(1, 0, 0), InstallerPlatform.LINUX_APPIMAGE)?.installer?.name,
        )
    }

    @Test
    fun noUpdateWhenNothingIsNewer() {
        assertNull(UpdatePolicy.newestNewerRelease(listOf(desktopRelease("1.0.0")), SemVer(1, 0, 0), InstallerPlatform.WINDOWS))
        assertNull(UpdatePolicy.newestNewerRelease(emptyList(), SemVer(1, 0, 0), InstallerPlatform.WINDOWS))
    }

    @Test
    fun trustsOnlyTheProjectsOwnGithubEndpoints() {
        assertTrue(UpdatePolicy.isTrustedUrl(baseUrl + "desktop-v1.1.0/SHA256SUMS.txt"))
        assertTrue(UpdatePolicy.isTrustedUrl("https://api.github.com/repos/nabikendo/EducLib/releases?per_page=30"))
        assertFalse(UpdatePolicy.isTrustedUrl("https://evil.example/EducLib-Desktop.msi"))
        assertFalse(UpdatePolicy.isTrustedUrl("http://github.com/nabikendo/EducLib/releases/download/x"))
        assertFalse(UpdatePolicy.isTrustedUrl("https://github.com/outro/repo/releases/download/x"))
    }

    // ------------------------------------------------------------- checksums

    @Test
    fun parsesSha256sumLinesInBothFormats() {
        val h = "a".repeat(64)
        val parsed = parseChecksums("$h  EducLib-Desktop-1.1.0-Windows.msi\n${"b".repeat(64)} *EducLib-Desktop-1.1.0-Linux-x86_64.AppImage\nlixo\n")

        assertEquals(h, parsed["EducLib-Desktop-1.1.0-Windows.msi"])
        assertEquals("b".repeat(64), parsed["EducLib-Desktop-1.1.0-Linux-x86_64.AppImage"])
        assertEquals(2, parsed.size)
    }

    @Test
    fun verifyAcceptsMatchingHashAndDeletesMismatches() {
        val file = Files.write(tmp.resolve("pacote.msi"), "conteudo".toByteArray()).toFile()

        assertTrue(verifyDownload(file, hex("conteudo".toByteArray())))
        assertTrue(file.exists())

        assertFalse(verifyDownload(file, "0".repeat(64)))
        assertFalse(file.exists())
    }

    // ------------------------------------------------------------- checador com HTTP falso

    private class FakeHttp(
        private val texts: Map<String, String> = emptyMap(),
        private val files: Map<String, ByteArray> = emptyMap(),
        private val fail: Boolean = false,
    ) : UpdateHttp {
        val requested = mutableListOf<String>()

        override fun getBytes(url: String, maxBytes: Long): ByteArray {
            requested += url
            if (fail) throw IOException("sem rede")
            return files[url] ?: texts[url]?.toByteArray() ?: throw IOException("404 $url")
        }

        override fun download(url: String, target: Path, maxBytes: Long): Path {
            requested += url
            val bytes = files[url] ?: throw IOException("404 $url")
            return Files.write(target, bytes)
        }
    }

    private val releasesJson = """
        [
          {"tag_name":"desktop-v1.1.0","draft":false,"prerelease":false,"assets":[
            {"name":"EducLib-Desktop-1.1.0-Windows.msi","browser_download_url":"${baseUrl}desktop-v1.1.0/EducLib-Desktop-1.1.0-Windows.msi","size":123},
            {"name":"SHA256SUMS.txt","browser_download_url":"${baseUrl}desktop-v1.1.0/SHA256SUMS.txt","size":200},
            {"name":"SHA256SUMS.txt.sig","browser_download_url":"${baseUrl}desktop-v1.1.0/SHA256SUMS.txt.sig","size":64}
          ]},
          {"tag_name":"v16.5.0","draft":false,"prerelease":false,"assets":[]}
        ]
    """.trimIndent()

    private val releasesUrl = DesktopUpdateChecker.RELEASES_URL

    @Test
    fun checkReportsAvailableUpdateFromTheReleaseList() {
        val http = FakeHttp(texts = mapOf(releasesUrl to releasesJson))

        val result = DesktopUpdateChecker(http, SemVer(1, 0, 0), InstallerPlatform.WINDOWS).check()

        val available = assertIs<UpdateCheck.Available>(result)
        assertEquals(SemVer(1, 1, 0), available.update.version)
        assertEquals(listOf(releasesUrl), http.requested)
    }

    @Test
    fun checkReportsUpToDateAndHidesNetworkErrorDetails() {
        val upToDate = DesktopUpdateChecker(FakeHttp(texts = mapOf(releasesUrl to releasesJson)), SemVer(2, 0, 0), InstallerPlatform.WINDOWS).check()
        assertEquals(UpdateCheck.UpToDate, upToDate)

        val failed = DesktopUpdateChecker(FakeHttp(fail = true), SemVer(1, 0, 0), InstallerPlatform.WINDOWS).check()
        val reason = assertIs<UpdateCheck.Failed>(failed).reason
        assertFalse(reason.contains("sem rede"))
    }

    private val sumsUrl = baseUrl + "desktop-v1.1.0/SHA256SUMS.txt"
    private val sigUrl = baseUrl + "desktop-v1.1.0/SHA256SUMS.txt.sig"
    private val msiName = "EducLib-Desktop-1.1.0-Windows.msi"
    private val msiUrl = baseUrl + "desktop-v1.1.0/$msiName"

    private fun update(name: String = msiName, url: String = msiUrl) = AvailableUpdate(
        SemVer(1, 1, 0),
        ReleaseAsset(name, url, 10),
        ReleaseAsset("SHA256SUMS.txt", sumsUrl, 100),
        ReleaseAsset("SHA256SUMS.txt.sig", sigUrl, 64),
    )

    /** Release falsa com o instalador, a lista de hashes e a assinatura da lista. */
    private fun signedHttp(
        name: String = msiName,
        url: String = msiUrl,
        payload: ByteArray,
        sums: String = "${hex(payload)}  $name\n",
        signature: ByteArray = sign(sums.toByteArray()),
    ) = FakeHttp(files = mapOf(url to payload, sumsUrl to sums.toByteArray(), sigUrl to signature))

    private fun checker(http: UpdateHttp, platform: InstallerPlatform = InstallerPlatform.WINDOWS, key: java.security.PublicKey? = keys.public) =
        DesktopUpdateChecker(http, SemVer(1, 0, 0), platform, key)

    @Test
    fun downloadVerifiesSignatureAndHashBeforeReturningTheInstaller() {
        val http = signedHttp(payload = "instalador".toByteArray())

        val file = checker(http).download(update(), tmp)

        assertTrue(Files.exists(file))
        assertEquals("instalador", Files.readString(file))
        assertTrue(sigUrl in http.requested)
    }

    @Test
    fun downloadWithWrongHashRemovesTheFileAndFails() {
        val http = signedHttp(payload = "adulterado".toByteArray(), sums = "${"0".repeat(64)}  $msiName\n")

        assertFailsWith<IOException> { checker(http).download(update(), tmp) }
        assertFalse(Files.exists(tmp.resolve(msiName)))
    }

    @Test
    fun forgedChecksumListIsRejectedBeforeDownloadingTheInstaller() {
        // Quem troca o instalador e recalcula o SHA256SUMS.txt não tem a chave privada.
        val payload = "instalador trocado".toByteArray()
        val forgedSums = "${hex(payload)}  $msiName\n"
        val http = signedHttp(payload = payload, sums = forgedSums, signature = sign(forgedSums.toByteArray(), otherKeys))

        val error = assertFailsWith<IOException> { checker(http).download(update(), tmp) }
        assertTrue(error.message!!.contains("assinatura"))
        assertFalse(msiUrl in http.requested)
        assertFalse(Files.exists(tmp.resolve(msiName)))
    }

    @Test
    fun checksumListChangedAfterSigningIsRejected() {
        val payload = "instalador".toByteArray()
        val original = "${hex(payload)}  $msiName\n"
        val http = signedHttp(payload = payload, sums = original + "${"1".repeat(64)}  extra.msi\n", signature = sign(original.toByteArray()))

        assertFailsWith<IOException> { checker(http).download(update(), tmp) }
        assertFalse(msiUrl in http.requested)
    }

    @Test
    fun truncatedOrEmptySignatureIsRejected() {
        val payload = "instalador".toByteArray()
        val sums = "${hex(payload)}  $msiName\n"
        for (bad in listOf(ByteArray(0), sign(sums.toByteArray()).copyOf(63), sign(sums.toByteArray()) + 0.toByte())) {
            val http = signedHttp(payload = payload, sums = sums, signature = bad)
            assertFailsWith<IOException> { checker(http).download(update(), tmp) }
        }
    }

    @Test
    fun withoutAnEmbeddedKeyNothingIsDownloaded() {
        val http = signedHttp(payload = "instalador".toByteArray())

        assertFailsWith<IOException> { checker(http, key = null).download(update(), tmp) }
        assertTrue(http.requested.isEmpty())
    }

    @Test
    fun downloadRejectsUnexpectedFileNames() {
        assertFailsWith<IllegalArgumentException> {
            checker(FakeHttp()).download(update(name = "../../evil.msi", url = baseUrl + "x"), tmp)
        }
    }

    @Test
    fun copyWithLimitStopsAsSoonAsTheLimitIsExceeded() {
        val target = tmp.resolve("grande.bin")
        assertFailsWith<IOException> {
            copyWithLimit(java.io.ByteArrayInputStream(ByteArray(100)), target, maxBytes = 10)
        }
        assertFalse(Files.size(target) > 10)
    }

    @Test
    fun copyWithLimitKeepsTheExactBytesWhenUnderTheLimit() {
        val target = tmp.resolve("pequeno.bin")
        copyWithLimit(java.io.ByteArrayInputStream("abc".toByteArray()), target, maxBytes = 3)
        assertEquals("abc", Files.readString(target))
    }

    @Test
    fun appImageIsExecutableAfterVerifiedDownload() {
        val name = "EducLib-Desktop-1.1.0-Linux-x86_64.AppImage"
        val url = baseUrl + "desktop-v1.1.0/$name"
        val http = signedHttp(name = name, url = url, payload = "appimage".toByteArray())

        val file = checker(http, InstallerPlatform.LINUX_APPIMAGE).download(update(name, url), tmp)

        assertTrue(file.toFile().canExecute())
    }

    // ------------------------------------------------------------- assinatura

    @Test
    fun signatureFromOpenSslFormatIsAccepted() {
        // Mesmo formato que o workflow usa: PEM do `openssl pkey -pubout` e assinatura crua de 64 bytes.
        val pem = "-----BEGIN PUBLIC KEY-----\n" +
            java.util.Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(keys.public.encoded) +
            "\n-----END PUBLIC KEY-----\n"
        val key = UpdateSignature.parsePublicKey(pem)
        val data = "abc  EducLib-Desktop-1.1.0-Windows.msi\n".toByteArray()

        assertTrue(UpdateSignature.verify(data, sign(data), key))
        assertFalse(UpdateSignature.verify(data, sign(data, otherKeys), key))
        assertFalse(UpdateSignature.verify(data + 1.toByte(), sign(data), key))
    }

    @Test
    fun nonEd25519KeysAreRefused() {
        val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val pem = "-----BEGIN PUBLIC KEY-----\n" + java.util.Base64.getEncoder().encodeToString(rsa.public.encoded) + "\n-----END PUBLIC KEY-----\n"
        assertFailsWith<Exception> { UpdateSignature.parsePublicKey(pem) }
        assertFailsWith<Exception> { UpdateSignature.parsePublicKey("lixo") }
    }

    @Test
    fun embeddedKeyIsValidWhenPresent() {
        // O arquivo entra no repositório quando a chave das releases for criada. Se existir, precisa ser lido.
        val resource = UpdateSignature::class.java.getResource(UpdateSignature.PUBLIC_KEY_RESOURCE)
        if (resource != null) assertNotNull(UpdateSignature.embeddedPublicKey())
    }
}
