package com.example.data

import android.content.Context
import com.example.security.PhotoKey
import java.io.File
import java.io.IOException

/**
 * As fotos dos leitores, cifradas com uma chave deste aparelho ([PhotoKey]). São fotos de alunos: quem conseguisse
 * copiar a pasta do app não as veria. As capas de livros não passam por aqui.
 *
 * O arquivo cifrado fica no mesmo caminho do aberto, e quem lê reconhece os dois. Se o Android não conseguir guardar a
 * chave, a foto é gravada aberta, como até a 17.4, e [sealOld] tenta de novo na próxima abertura, como é com o banco.
 */
class PhotoVault(private val keySource: () -> ByteArray) {
    @Volatile private var known: ByteArray? = null

    @Synchronized private fun key(): ByteArray = known ?: keySource().also { known = it }

    /** Grava a foto. O caminho [file] tem de ser novo: ninguém pode estar lendo. */
    fun save(file: File, bytes: ByteArray) = file.writeBytes(sealed(bytes) ?: bytes)

    private fun sealed(bytes: ByteArray): ByteArray? = runCatching { LocalCrypto.seal(key(), bytes) }
        .onFailure { android.util.Log.w("PhotoVault", "Could not encrypt a photo; keeping it as it is for now.", it) }.getOrNull()

    /** O conteúdo da foto, cifrada ou não. Lança se ela está danificada ou se a chave não abre. */
    fun open(bytes: ByteArray): ByteArray = if (LocalCrypto.isSealed(bytes)) LocalCrypto.open(key(), bytes) else bytes

    /** null se a foto não existe ou não pode ser lida. */
    fun read(file: File): ByteArray? = runCatching { file.takeIf { it.isFile && it.length() > 0 }?.let { open(it.readBytes()) } }
        .onFailure { android.util.Log.w("PhotoVault", "Could not read a photo.", it) }.getOrNull()

    /**
     * Cifra as fotos que as versões até a 17.4 deixaram abertas em [filesDir]. Cada uma é cifrada ao lado, aberta de novo
     * e comparada; só então toma o lugar da original. Uma que falhar fica como está. Devolve quantas cifrou.
     */
    fun sealOld(filesDir: File): Int {
        val photos = File(filesDir, "reader_photos").listFiles().orEmpty().toList() +
            File(filesDir, "restored_media").listFiles().orEmpty().filter { it.name.startsWith("reader_") }
        // Restos de uma vez interrompida.
        val (leftovers, files) = photos.filter { it.isFile }.partition { it.name.endsWith(SEALING) }
        leftovers.forEach { it.delete() }
        return files.count { file -> runCatching { sealInPlace(file) }.onFailure { android.util.Log.w("PhotoVault", "Could not encrypt an old photo.", it) }.getOrDefault(false) }
    }

    private fun sealInPlace(file: File): Boolean {
        val start = ByteArray(4)
        if (file.inputStream().use { it.read(start) } == start.size && LocalCrypto.isSealed(start)) return false
        val plain = file.readBytes()
        if (plain.isEmpty()) return false
        val staging = File(file.parentFile, file.name + SEALING)
        try {
            staging.outputStream().use { it.write(LocalCrypto.seal(key(), plain)); it.fd.sync() }
            if (!LocalCrypto.open(key(), staging.readBytes()).contentEquals(plain)) throw IOException("A foto cifrada não confere com a original.")
            // Apagada enquanto isso: não pode voltar.
            if (!file.exists()) return false
            if (!staging.renameTo(file)) throw IOException("Não foi possível trocar a foto pela cifrada.")
            return true
        } finally {
            staging.delete()
        }
    }

    companion object {
        private const val SEALING = ".cifrando"

        @Volatile private var instance: PhotoVault? = null

        fun of(context: Context): PhotoVault = instance ?: synchronized(this) {
            val app = context.applicationContext
            // Uma chave que existe e não abre nunca é trocada: as fotos cifradas com ela se perderiam.
            instance ?: PhotoVault { PhotoKey.existing(app) ?: PhotoKey.create(app) }.also { instance = it }
        }

        /** Só para testes: na JVM não há Android Keystore. */
        @androidx.annotation.VisibleForTesting internal fun use(vault: PhotoVault?) { instance = vault }
    }
}
