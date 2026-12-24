package com.example.desktop

import com.example.data.BackupCrypto
import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.network.BookSearch
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** Fotos guardadas pelo número do cadastro: `capas/12.jpg`, `leitores/5.jpg`. O arquivo de dados não muda. */
class PhotoFolder(private val folder: Path) {
    fun file(id: Int): Path = folder.resolve("$id.jpg")
    fun find(id: Int): Path? = file(id).takeIf { Files.isRegularFile(it) }
    fun save(id: Int, bytes: ByteArray) {
        Files.createDirectories(folder)
        val staging = Files.createTempFile(folder, "foto", ".tmp")
        Files.write(staging, bytes)
        Files.move(staging, file(id), StandardCopyOption.REPLACE_EXISTING)
    }
    fun remove(id: Int) { Files.deleteIfExists(file(id)) }
    fun ids(): List<Int> = if (!Files.isDirectory(folder)) emptyList() else Files.list(folder).use { f -> f.toList().mapNotNull { it.fileName.toString().removeSuffix(".jpg").toIntOrNull() } }
    /** Troca o conjunto inteiro, na restauração de uma cópia. Só mexe em arquivos com nome de número. */
    fun replaceAll(photos: Map<Int, ByteArray>) { ids().filter { it !in photos }.forEach(::remove); photos.forEach { (id, b) -> save(id, b) } }
}

/** Uma cópia aberta: os dados e as fotos. */
class OpenedCopy(val payload: BackupPayload, val covers: Map<Int, ByteArray>, val readers: Map<Int, ByteArray>)

/** O mesmo formato do app Android: ZIP com dados e fotos, ou esse ZIP trancado com senha (`.educlib`). */
object PortableCopy {
    private const val MAX_ENTRY = 12 * 1024 * 1024
    private const val MAX_TOTAL = 200L * 1024 * 1024
    private const val MAX_ENTRIES = 1000
    private val media = Regex("media/(books|borrowers)/([0-9]{1,9})")

    fun writeZip(snapshot: BackupSnapshot, covers: PhotoFolder, readers: PhotoFolder, output: OutputStream) {
        val books = snapshot.books.map { it.id }.filter { covers.find(it) != null }
        val people = snapshot.borrowers.map { it.id }.filter { readers.find(it) != null }
        if (books.size + people.size + 2 > MAX_ENTRIES) throw StoreException("Há fotos demais para uma cópia só (o limite é ${MAX_ENTRIES - 2}).")
        ZipOutputStream(output).run {
            fun add(name: String, bytes: ByteArray) { if (bytes.size > MAX_ENTRY) throw StoreException("Um arquivo da cópia passa de 12 MB."); putNextEntry(ZipEntry(name)); write(bytes); closeEntry() }
            add("manifest.json", BackupFormat.toJson(snapshot).toByteArray())
            books.forEach { add("media/books/$it", Files.readAllBytes(covers.file(it))) }
            people.forEach { add("media/borrowers/$it", Files.readAllBytes(readers.file(it))) }
            add("media-index.json", """{"bookPhotoIds":[${books.joinToString(",")}],"borrowerPhotoIds":[${people.joinToString(",")}]}""".toByteArray())
            finish()
        }
    }

    fun writeProtected(password: String, snapshot: BackupSnapshot, covers: PhotoFolder, readers: PhotoFolder, output: OutputStream) {
        val zip = ByteArrayOutputStream().also { writeZip(snapshot, covers, readers, it) }.toByteArray()
        BackupCrypto.encrypt(password, ByteArrayInputStream(zip), output)
    }

    fun needsPassword(file: Path): Boolean = Files.newInputStream(file).use { BackupCrypto.isEncrypted(it.readNBytes(4)) }

    /**
     * Abre `.educlib`, `.zip`, `.json` ou uma cópia diária cifrada com a chave deste computador ([local]);
     * o começo do arquivo diz qual é.
     */
    fun open(file: Path, password: String? = null, local: ((ByteArray) -> String)? = null): OpenedCopy {
        val start = Files.newInputStream(file).use { it.readNBytes(4) }
        return when {
            com.example.data.LocalCrypto.isSealed(start) -> {
                if (Files.size(file) > BackupFormat.MAX_BACKUP_BYTES + 1024 * 1024) throw StoreException("O arquivo é maior que 10 MB.")
                val unseal = local ?: throw StoreException("Esta cópia foi cifrada por um computador e só abre no EducLib dele.")
                OpenedCopy(check(unseal(Files.readAllBytes(file))), emptyMap(), emptyMap())
            }
            BackupCrypto.isEncrypted(start) -> {
                val plain = ByteArrayOutputStream()
                Files.newInputStream(file).buffered().use { BackupCrypto.decrypt(password ?: throw StoreException("Esta cópia pede uma senha."), it, plain) }
                readZip(ByteArrayInputStream(plain.toByteArray()))
            }
            start.size >= 2 && start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte() -> Files.newInputStream(file).buffered().use(::readZip)
            else -> {
                if (Files.size(file) > BackupFormat.MAX_BACKUP_BYTES) throw StoreException("O arquivo é maior que 10 MB.")
                OpenedCopy(check(Files.readString(file)), emptyMap(), emptyMap())
            }
        }
    }

    private fun check(json: String): BackupPayload {
        val payload = BackupFormat.fromJson(json) ?: throw StoreException("O arquivo não é uma cópia do EducLib.")
        BackupFormat.validate(payload)?.let { throw StoreException(it) }
        return payload
    }

    private fun readZip(input: InputStream): OpenedCopy {
        var manifest: String? = null
        val books = mutableMapOf<Int, ByteArray>(); val people = mutableMapOf<Int, ByteArray>()
        var total = 0L; var count = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > MAX_ENTRIES) throw StoreException("A cópia tem arquivos demais.")
                val bytes = zip.readNBytes(MAX_ENTRY + 1)
                total += bytes.size
                if (bytes.size > MAX_ENTRY || total > MAX_TOTAL) throw StoreException("A cópia é grande demais.")
                val match = media.matchEntire(entry.name)
                when {
                    entry.name == "manifest.json" -> manifest = bytes.toString(Charsets.UTF_8)
                    entry.name == "media-index.json" -> Unit
                    match != null -> (if (match.groupValues[1] == "books") books else people)[match.groupValues[2].toInt()] = bytes
                    else -> throw StoreException("A cópia tem um arquivo inesperado.")
                }
            }
        }
        val payload = check(manifest ?: throw StoreException("A cópia não tem os dados da biblioteca."))
        val bookIds = payload.books.orEmpty().map { it.id }.toSet(); val readerIds = payload.borrowers.orEmpty().map { it.id }.toSet()
        return OpenedCopy(payload, books.filterKeys { it in bookIds }, people.filterKeys { it in readerIds })
    }
}

/** Baixa capas da internet e as regrava em JPEG do tamanho certo, sem metadados. */
object DesktopCovers {
    private const val MAX_BYTES = 6L * 1024 * 1024

    fun download(url: String): ByteArray? = runCatching {
        val address = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return null
        BookSearch.images.newCall(Request.Builder().url(address).header("User-Agent", "EducLib-Desktop").build()).execute().use { r ->
            val source = r.body?.source()
            if (!r.isSuccessful || source == null || source.request(MAX_BYTES + 1)) null else clean(source.buffer.readByteArray())
        }
    }.getOrNull()

    fun clean(bytes: ByteArray): ByteArray? {
        val image = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: return null
        if (!com.example.network.looksLikeCover(image.width, image.height)) return null
        val scale = minOf(1.0, 1200.0 / image.height)
        val w = (image.width * scale).toInt(); val h = (image.height * scale).toInt()
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        out.createGraphics().run {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            color = java.awt.Color.WHITE; fillRect(0, 0, w, h); drawImage(image, 0, 0, w, h, null); dispose()
        }
        return ByteArrayOutputStream().also { if (!ImageIO.write(out, "jpg", it)) return null }.toByteArray()
    }
}
