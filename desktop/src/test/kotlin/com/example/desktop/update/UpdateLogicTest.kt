package com.example.desktop.update

import com.example.desktop.AppVersion
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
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
        draft = draft,
    )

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
            release("v16.5.0", asset("EducLib-16.5.0.apk"), asset("SHA256SUMS.txt")), // APK, outra tag
        )

        val update = UpdatePolicy.newestNewerRelease(releases, SemVer(1, 0, 0), InstallerPlatform.WINDOWS)

        assertNotNull(update)
        assertEquals(SemVer(1, 1, 0), update.version)
        assertEquals("EducLib-Desktop-1.1.0-Windows.msi", update.installer.name)
        assertEquals("SHA256SUMS.txt", update.checksums.name)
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

        override fun getText(url: String, maxBytes: Long): String {
            requested += url
            if (fail) throw IOException("sem rede")
            return texts[url] ?: throw IOException("404 $url")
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
            {"name":"SHA256SUMS.txt","browser_download_url":"${baseUrl}desktop-v1.1.0/SHA256SUMS.txt","size":200}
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

    @Test
    fun downloadVerifiesHashBeforeReturningTheInstaller() {
        val payload = "instalador".toByteArray()
        val installerUrl = baseUrl + "desktop-v1.1.0/EducLib-Desktop-1.1.0-Windows.msi"
        val sumsUrl = baseUrl + "desktop-v1.1.0/SHA256SUMS.txt"
        val http = FakeHttp(
            texts = mapOf(sumsUrl to "${hex(payload)}  EducLib-Desktop-1.1.0-Windows.msi\n"),
            files = mapOf(installerUrl to payload),
        )
        val update = AvailableUpdate(
            SemVer(1, 1, 0),
            ReleaseAsset("EducLib-Desktop-1.1.0-Windows.msi", installerUrl, payload.size.toLong()),
            ReleaseAsset("SHA256SUMS.txt", sumsUrl, 100),
        )

        val file = DesktopUpdateChecker(http, SemVer(1, 0, 0), InstallerPlatform.WINDOWS).download(update, tmp)

        assertTrue(Files.exists(file))
        assertEquals("instalador", Files.readString(file))
    }

    @Test
    fun downloadWithWrongHashRemovesTheFileAndFails() {
        val installerUrl = baseUrl + "desktop-v1.1.0/EducLib-Desktop-1.1.0-Windows.msi"
        val sumsUrl = baseUrl + "desktop-v1.1.0/SHA256SUMS.txt"
        val http = FakeHttp(
            texts = mapOf(sumsUrl to "${"0".repeat(64)}  EducLib-Desktop-1.1.0-Windows.msi\n"),
            files = mapOf(installerUrl to "adulterado".toByteArray()),
        )
        val update = AvailableUpdate(
            SemVer(1, 1, 0),
            ReleaseAsset("EducLib-Desktop-1.1.0-Windows.msi", installerUrl, 10),
            ReleaseAsset("SHA256SUMS.txt", sumsUrl, 100),
        )

        assertFailsWith<IOException> {
            DesktopUpdateChecker(http, SemVer(1, 0, 0), InstallerPlatform.WINDOWS).download(update, tmp)
        }
        assertFalse(Files.exists(tmp.resolve("EducLib-Desktop-1.1.0-Windows.msi")))
    }

    @Test
    fun downloadRejectsUnexpectedFileNames() {
        val update = AvailableUpdate(
            SemVer(1, 1, 0),
            ReleaseAsset("../../evil.msi", baseUrl + "x", 10),
            ReleaseAsset("SHA256SUMS.txt", baseUrl + "y", 100),
        )

        assertFailsWith<IllegalArgumentException> {
            DesktopUpdateChecker(FakeHttp(), SemVer(1, 0, 0), InstallerPlatform.WINDOWS).download(update, tmp)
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
        val payload = "appimage".toByteArray()
        val url = baseUrl + "desktop-v1.1.0/EducLib-Desktop-1.1.0-Linux-x86_64.AppImage"
        val sumsUrl = baseUrl + "desktop-v1.1.0/SHA256SUMS.txt"
        val name = "EducLib-Desktop-1.1.0-Linux-x86_64.AppImage"
        val http = FakeHttp(
            texts = mapOf(sumsUrl to "${hex(payload)}  $name\n"),
            files = mapOf(url to payload),
        )
        val update = AvailableUpdate(SemVer(1, 1, 0), ReleaseAsset(name, url, 10), ReleaseAsset("SHA256SUMS.txt", sumsUrl, 100))

        val file = DesktopUpdateChecker(http, SemVer(1, 0, 0), InstallerPlatform.LINUX_APPIMAGE).download(update, tmp)

        assertTrue(file.toFile().canExecute())
    }
}
