package com.example.desktop

import com.example.data.LocalCrypto
import com.example.data.LocalKeyException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Lê e grava os arquivos de dados cifrados com a chave deste computador.
 *
 * Na primeira abertura depois da atualização, [unlock] cifra os arquivos que as versões até a 1.6 deixaram
 * em texto: `biblioteca.json`, `biblioteca.json.bak` e as cópias diárias. Cada um é cifrado numa cópia ao
 * lado, aberto de novo e comparado byte a byte com o original; só então a cópia toma o lugar dele. Se algo
 * falhar, o original continua como estava, e a próxima abertura tenta de novo.
 */
class SealedFiles private constructor(private val key: ByteArray) {

    fun seal(text: String): ByteArray = LocalCrypto.seal(key, text.toByteArray(Charsets.UTF_8))

    fun sealPhoto(bytes: ByteArray): ByteArray = LocalCrypto.seal(key, bytes)

    /** Uma foto ainda aberta, de uma versão antiga, é devolvida como está. */
    fun openPhoto(bytes: ByteArray): ByteArray = if (LocalCrypto.isSealed(bytes)) LocalCrypto.open(key, bytes) else bytes

    fun open(bytes: ByteArray): String = try {
        LocalCrypto.open(key, bytes).toString(Charsets.UTF_8)
    } catch (_: LocalKeyException) {
        throw StoreException("Este arquivo não abre aqui: ele está danificado ou foi cifrado em outro computador ou por outro usuário. Se veio de outro lugar, use uma cópia protegida (.educlib).")
    }

    /** Lê um arquivo cifrado; um arquivo ainda em texto (de versões antigas) é lido como está. */
    fun read(file: Path): String {
        val bytes = Files.readAllBytes(file)
        return if (LocalCrypto.isSealed(bytes)) open(bytes) else bytes.toString(Charsets.UTF_8)
    }

    /** Cifra [file] no lugar, se ainda estiver em texto. Devolve true se cifrou. */
    fun sealInPlace(file: Path): Boolean {
        if (!Files.isRegularFile(file)) return false
        if (LocalCrypto.isSealed(Files.newInputStream(file).use { it.readNBytes(4) })) return false
        val plain = Files.readAllBytes(file)
        val sealedBytes = LocalCrypto.seal(key, plain)
        val tmp = file.resolveSibling(file.fileName.toString() + ".cifrando")
        Files.write(tmp, sealedBytes)
        try {
            if (!LocalCrypto.open(key, Files.readAllBytes(tmp)).contentEquals(plain)) throw StoreException("A versão cifrada de ${file.fileName} não confere.")
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(tmp)
        }
        return true
    }

    companion object {
        /** Os arquivos com dados de leitores que ficam na pasta de dados. */
        fun dataFiles(dataFile: Path): List<Path> {
            val bak = dataFile.resolveSibling(dataFile.fileName.toString() + ".bak")
            return listOf(dataFile, bak) + DailyCopies.existing(DailyCopies.folder(dataFile.toAbsolutePath().parent))
        }

        /**
         * Pega a chave (ou cria uma, se ainda não há nenhum dado cifrado) e cifra o que ainda estiver em texto.
         * Se há dados cifrados e a chave não existe ou não abre, nada é tocado.
         */
        fun unlock(dataFile: Path, keys: LocalKeyStore): SealedFiles {
            val files = dataFiles(dataFile)
            val anySealed = files.any { Files.isRegularFile(it) && LocalCrypto.isSealed(Files.newInputStream(it).use { s -> s.readNBytes(4) }) }
            val key = keys.read() ?: if (anySealed) {
                throw StoreException(
                    "Os dados da biblioteca estão cifrados, mas a chave deste computador não foi encontrada em ${keys.location}. " +
                        "Nada foi apagado. Se a pasta veio de outro computador ou de outro usuário, abra lá e salve uma cópia protegida (.educlib) para importar aqui."
                )
            } else keys.create()
            val sealed = SealedFiles(key)
            // Restos de gravações interrompidas: em versões antigas, em texto.
            listOf(
                dataFile.resolveSibling(dataFile.fileName.toString() + ".tmp"),
                DailyCopies.folder(dataFile.toAbsolutePath().parent).resolve("copia.tmp")
            ).forEach { Files.deleteIfExists(it) }
            files.forEach { Files.deleteIfExists(it.resolveSibling(it.fileName.toString() + ".cifrando")) }
            // O principal primeiro: se o computador desligar no meio, o mais importante já está protegido.
            files.forEach(sealed::sealInPlace)
            return sealed
        }
    }
}
