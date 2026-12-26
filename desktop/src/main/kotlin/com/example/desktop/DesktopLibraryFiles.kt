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
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * Fotos guardadas pelo número do cadastro: `capas/12.jpg`, `leitores/5.jpg`. O arquivo de dados não muda.
 * Com [sealed], cada arquivo fica cifrado com a chave deste computador; é assim a pasta das fotos de leitores.
 */
class PhotoFolder(private val folder: Path, private val sealed: SealedFiles? = null) {
    fun file(id: Int): Path = folder.resolve("$id.jpg")
    fun find(id: Int): Path? = file(id).takeIf { Files.isRegularFile(it) }
    /** A foto, já aberta. null se não existe ou não pode ser lida: vale como uma foto que se perdeu. */
    fun read(id: Int): ByteArray? = find(id)?.let { file ->
        runCatching { Files.readAllBytes(file).let { if (sealed == null) it else sealed.openPhoto(it) } }.getOrNull()
    }
    /** Cifra a foto [id] se ela ainda estiver aberta. Devolve true se cifrou agora. */
    fun sealOld(id: Int): Boolean = sealed != null && sealed.sealInPlace(file(id))
    /** Restos de gravações interrompidas: até a 1.9, eram fotos abertas. */
    fun removeLeftovers() {
        if (!Files.isDirectory(folder)) return
        val names = Files.list(folder).use { it.toList() }.filter { it.fileName.toString().run { endsWith(".cifrando") || startsWith("foto") && endsWith(".tmp") } }
        names.forEach { Files.deleteIfExists(it) }
    }
    fun save(id: Int, bytes: ByteArray) {
        Files.createDirectories(folder)
        val staging = Files.createTempFile(folder, "foto", ".tmp")
        Files.write(staging, sealed?.sealPhoto(bytes) ?: bytes)
        Files.move(staging, file(id), StandardCopyOption.REPLACE_EXISTING)
    }
    fun remove(id: Int) { Files.deleteIfExists(file(id)) }
    fun ids(): List<Int> = if (!Files.isDirectory(folder)) emptyList() else Files.list(folder).use { f -> f.toList().mapNotNull { it.fileName.toString().removeSuffix(".jpg").toIntOrNull() } }
    /** Traz a foto já gravada em [from] para o cadastro [id]. As duas pastas têm de ser do mesmo tipo: o arquivo vai como está. */
    fun take(id: Int, from: Path) {
        Files.createDirectories(folder)
        Files.move(from, file(id), StandardCopyOption.REPLACE_EXISTING)
    }
    /** Troca o conjunto inteiro pelo de [other], na restauração de uma cópia. Só mexe em arquivos com nome de número. */
    fun replaceAll(other: PhotoFolder) {
        val new = other.ids()
        (ids() - new.toSet()).forEach(::remove)
        new.forEach { take(it, other.file(it)) }
    }
}

/**
 * Uma cópia já conferida do começo ao fim: os dados e quais fotos ela tem. As fotos continuam no arquivo até a
 * importação ser confirmada, quando [extract] as grava uma por vez: uma cópia com milhares de capas não cabe na memória.
 */
class OpenedCopy(
    val payload: BackupPayload, val coverIds: Set<Int> = emptySet(), val readerIds: Set<Int> = emptySet(),
    private val reopen: (() -> InputStream)? = null
) {
    /** Grava em [covers] e [readers] as fotos dos cadastros da cópia. Falha se o arquivo mudou ou sumiu depois de aberto. */
    fun extract(covers: PhotoFolder, readers: PhotoFolder) {
        if (coverIds.isEmpty() && readerIds.isEmpty()) return
        val missingCovers = coverIds.toMutableSet(); val missingReaders = readerIds.toMutableSet()
        PortableCopy.scan(reopen!!()) { cover, id, bytes ->
            if ((if (cover) missingCovers else missingReaders).remove(id)) (if (cover) covers else readers).save(id, bytes)
        }
        if (missingCovers.isNotEmpty() || missingReaders.isNotEmpty()) throw StoreException("O arquivo da cópia mudou depois de aberto. Abra de novo.")
    }
}

/** O mesmo formato do app Android: ZIP com dados e fotos, ou esse ZIP trancado com senha (`.educlib`). */
object PortableCopy {
    private val media = Regex("media/(books|borrowers)/([0-9]{1,9})")

    fun writeZip(snapshot: BackupSnapshot, covers: PhotoFolder, readers: PhotoFolder, output: OutputStream) {
        val withCover = snapshot.books.map { it.id }.filter { covers.find(it) != null }
        val withPhoto = snapshot.borrowers.map { it.id }.filter { readers.find(it) != null }
        if (withCover.size + withPhoto.size > BackupFormat.MAX_COPY_PHOTOS) throw StoreException(BackupFormat.TOO_MANY_PHOTOS)
        val manifest = BackupFormat.toFile(snapshot)
        var total = 0L
        ZipOutputStream(output).run {
            fun add(name: String, bytes: ByteArray) {
                total += bytes.size
                if (total > BackupFormat.MAX_COPY_BYTES) throw StoreException(BackupFormat.COPY_TOO_BIG)
                putNextEntry(ZipEntry(name)); write(bytes); closeEntry()
            }
            /** Fica de fora a que não abre: uma foto danificada não pode deixar a biblioteca sem cópia. */
            fun addPhoto(name: String, bytes: ByteArray?): Boolean {
                if (bytes == null) return false
                if (bytes.size > BackupFormat.MAX_PHOTO_BYTES) throw StoreException(BackupFormat.PHOTO_TOO_BIG)
                add(name, bytes)
                return true
            }
            add("manifest.json", manifest)
            // JPEG já é comprimido: tentar de novo só demoraria.
            setLevel(Deflater.NO_COMPRESSION)
            val books = withCover.filter { addPhoto("media/books/$it", covers.read(it)) }
            val people = withPhoto.filter { addPhoto("media/borrowers/$it", readers.read(it)) }
            setLevel(Deflater.DEFAULT_COMPRESSION)
            add("media-index.json", """{"bookPhotoIds":[${books.joinToString(",")}],"borrowerPhotoIds":[${people.joinToString(",")}]}""".toByteArray())
            finish()
        }
    }

    fun writeProtected(password: String, snapshot: BackupSnapshot, covers: PhotoFolder, readers: PhotoFolder, output: OutputStream) =
        BackupCrypto.encrypt(password, output) { writeZip(snapshot, covers, readers, it) }

    fun needsPassword(file: Path): Boolean = Files.newInputStream(file).use { BackupCrypto.isEncrypted(it.readNBytes(4)) }

    /**
     * Abre `.educlib`, `.zip`, `.json` ou uma cópia diária cifrada com a chave deste computador ([local]);
     * o começo do arquivo diz qual é.
     */
    fun open(file: Path, password: String? = null, local: ((ByteArray) -> String)? = null): OpenedCopy {
        val start = Files.newInputStream(file).use { it.readNBytes(4) }
        return when {
            // Sem limite de tamanho: só abre o que este computador mesmo gravou, e tem o tamanho dos dados daqui.
            com.example.data.LocalCrypto.isSealed(start) -> {
                val unseal = local ?: throw StoreException("Esta cópia foi cifrada por um computador e só abre no EducLib dele.")
                OpenedCopy(check(unseal(Files.readAllBytes(file))))
            }
            BackupCrypto.isEncrypted(start) -> {
                val key = password ?: throw StoreException("Esta cópia pede uma senha.")
                readZip { BackupCrypto.open(key, Files.newInputStream(file).buffered()) }
            }
            start.size >= 2 && start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte() -> readZip { Files.newInputStream(file).buffered() }
            else -> {
                if (Files.size(file) > BackupFormat.MAX_BACKUP_BYTES) throw StoreException(BackupFormat.TOO_BIG)
                OpenedCopy(check(Files.readString(file)))
            }
        }
    }

    private fun check(json: String): BackupPayload {
        val payload = BackupFormat.fromJson(json) ?: throw StoreException("O arquivo não é uma cópia do EducLib.")
        BackupFormat.validate(payload)?.let { throw StoreException(it) }
        return payload
    }

    private fun readZip(source: () -> InputStream): OpenedCopy {
        val books = mutableSetOf<Int>(); val people = mutableSetOf<Int>()
        val manifest = scan(source()) { cover, id, _ -> (if (cover) books else people).add(id) }
        val payload = check(manifest ?: throw StoreException("A cópia não tem os dados da biblioteca."))
        val bookIds = payload.books.orEmpty().map { it.id }.toSet(); val readerIds = payload.borrowers.orEmpty().map { it.id }.toSet()
        return OpenedCopy(payload, books intersect bookIds, people intersect readerIds, source)
    }

    /**
     * Lê a cópia inteira, entregando cada foto a [onPhoto] (capa ou leitor, número, conteúdo), e devolve os dados.
     * Vai até o fim do arquivo mesmo depois do ZIP: é no último bloco que uma cópia protegida cortada se revela.
     */
    internal fun scan(input: InputStream, onPhoto: (cover: Boolean, id: Int, bytes: ByteArray) -> Unit): String? = input.use {
        var manifest: String? = null
        var total = 0L; var count = 0
        val zip = ZipInputStream(input)
        while (true) {
            val entry = zip.nextEntry ?: break
            // As fotos, os dados e o índice.
            if (++count > BackupFormat.MAX_COPY_PHOTOS + 2) throw StoreException(BackupFormat.TOO_MANY_PHOTOS)
            val match = media.matchEntire(entry.name)
            val max = if (match != null) BackupFormat.MAX_PHOTO_BYTES else BackupFormat.MAX_BACKUP_BYTES
            val bytes = zip.readNBytes(max + 1)
            if (bytes.size > max) throw StoreException(if (match != null) BackupFormat.PHOTO_TOO_BIG else BackupFormat.TOO_BIG)
            total += bytes.size
            if (total > BackupFormat.MAX_COPY_BYTES) throw StoreException(BackupFormat.COPY_TOO_BIG)
            when {
                entry.name == "manifest.json" -> manifest = bytes.toString(Charsets.UTF_8)
                entry.name == "media-index.json" -> Unit
                match != null -> onPhoto(match.groupValues[1] == "books", match.groupValues[2].toInt(), bytes)
                else -> throw StoreException("A cópia tem um arquivo inesperado.")
            }
        }
        val rest = ByteArray(64 * 1024)
        while (input.read(rest) >= 0) { /* só confere */ }
        manifest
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
