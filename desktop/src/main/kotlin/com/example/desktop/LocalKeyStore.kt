package com.example.desktop

import com.example.data.LocalCrypto
import com.sun.jna.platform.win32.Crypt32Util
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * Onde fica a chave que cifra os dados deste computador ([LocalCrypto]). Ela nunca é gravada como está:
 *
 * - **Windows:** protegida pelo DPAPI do próprio Windows, presa à conta de quem usa o computador. O arquivo
 *   `chave-local.dpapi` fica na pasta de dados, mas só abre nessa conta, neste computador.
 * - **Linux:** num arquivo que só o dono pode ler, em `~/.config/educlib`, fora da pasta de dados. Copiar
 *   a pasta de dados (para um pendrive ou uma pasta sincronizada) não leva a chave junto.
 */
interface LocalKeyStore {
    /** A chave guardada, ou null se ainda não há. Lança [StoreException] se ela existe mas não abre. */
    fun read(): ByteArray?

    /** Cria, grava e devolve uma chave nova. Só deve ser chamada quando não há dados cifrados. */
    fun create(): ByteArray

    /** Onde a chave fica, para as mensagens de erro. */
    val location: Path

    companion object {
        /** Só para os testes: põe a chave numa pasta própria, sem tocar na do usuário. */
        const val TEST_DIR_PROPERTY = "educlib.teste.pastaDaChave"

        fun forThisComputer(dataDir: Path): LocalKeyStore {
            System.getProperty(TEST_DIR_PROPERTY)?.let { return OwnerOnlyKeyFile(Path.of(it).resolve("chave-local")) }
            val os = System.getProperty("os.name").lowercase()
            if (os.contains("win")) return DpapiKeyFile(dataDir.resolve("chave-local.dpapi"))
            val home = System.getProperty("user.home")
            val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.config"
            return OwnerOnlyKeyFile(Path.of(config, "educlib", "chave-local"))
        }
    }
}

/** Base comum: grava num arquivo temporário, troca de nome e confere lendo de volta. */
abstract class KeyFile(final override val location: Path) : LocalKeyStore {
    protected abstract fun protect(key: ByteArray): ByteArray
    protected abstract fun unprotect(stored: ByteArray): ByteArray

    override fun read(): ByteArray? {
        if (!Files.exists(location)) return null
        val key = try {
            unprotect(Files.readAllBytes(location))
        } catch (e: Exception) {
            throw StoreException("A chave dos dados em $location não abre com este usuário neste computador. Nada foi apagado.")
        }
        if (key.size != LocalCrypto.KEY_BYTES) throw StoreException("A chave dos dados em $location está danificada. Nada foi apagado.")
        return key
    }

    override fun create(): ByteArray {
        val key = LocalCrypto.newKey()
        prepareFolder(location.toAbsolutePath().parent)
        val tmp = location.resolveSibling(location.fileName.toString() + ".tmp")
        Files.deleteIfExists(tmp)
        createPrivateFile(tmp)
        Files.write(tmp, protect(key))
        try {
            Files.move(tmp, location, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp, location)
        }
        check(read()?.contentEquals(key) == true) { "A chave dos dados não foi gravada direito." }
        return key
    }

    protected open fun prepareFolder(folder: Path) { Files.createDirectories(folder) }
    protected open fun createPrivateFile(file: Path) { Files.createFile(file) }
}

/** Windows: DPAPI (CryptProtectData), na conta do usuário. */
class DpapiKeyFile(location: Path) : KeyFile(location) {
    override fun protect(key: ByteArray): ByteArray = Crypt32Util.cryptProtectData(key)
    override fun unprotect(stored: ByteArray): ByteArray = Crypt32Util.cryptUnprotectData(stored)
}

/** Linux: arquivo com permissão só do dono (600), numa pasta só do dono (700). */
class OwnerOnlyKeyFile(location: Path) : KeyFile(location) {
    private val posix = runCatching { location.fileSystem.supportedFileAttributeViews().contains("posix") }.getOrDefault(false)

    override fun protect(key: ByteArray): ByteArray = key
    override fun unprotect(stored: ByteArray): ByteArray = stored

    override fun prepareFolder(folder: Path) {
        if (!posix) return super.prepareFolder(folder)
        if (!Files.exists(folder)) Files.createDirectories(folder, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
    }

    override fun createPrivateFile(file: Path) {
        if (!posix) return super.createPrivateFile(file)
        Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    }
}
