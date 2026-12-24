package com.example.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec

/** A chave não é a deste computador, ou o arquivo foi alterado ou está incompleto. */
class LocalKeyException : Exception("Os dados não abrem com a chave deste computador, ou o arquivo foi alterado.")

/**
 * Cifra os arquivos de dados guardados no próprio computador com uma chave aleatória de 32 bytes, que não é
 * senha: ela fica protegida pelo sistema (veja LocalKeyStore no app de computador). Mesmo AES-256-GCM em
 * blocos da cópia protegida ([BackupCrypto]), sem a derivação de senha.
 *
 * Cabeçalho: "EDLK" · versão (1) · prefixo do nonce (7).
 */
object LocalCrypto {
    private val MAGIC = "EDLK".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val PREFIX = 7
    private const val HEADER = 4 + 1 + PREFIX
    const val KEY_BYTES = 32

    fun isSealed(firstBytes: ByteArray): Boolean = firstBytes.size >= 4 && firstBytes.copyOf(4).contentEquals(MAGIC)

    fun newKey(): ByteArray = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)

    fun seal(key: ByteArray, plain: ByteArray): ByteArray {
        val prefix = ByteArray(PREFIX).also(SecureRandom()::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).put(VERSION).put(prefix).array()
        val out = ByteArrayOutputStream(plain.size + HEADER + ChunkCipher.TAG * (1 + plain.size / (1024 * 1024)))
        out.write(header)
        ChunkCipher.seal(spec(key), prefix, header, ByteArrayInputStream(plain), out)
        return out.toByteArray()
    }

    fun open(key: ByteArray, sealed: ByteArray): ByteArray {
        if (sealed.size < HEADER + ChunkCipher.TAG || !isSealed(sealed)) throw LocalKeyException()
        if (sealed[4] != VERSION) throw IllegalArgumentException("Estes dados foram gravados por uma versão mais nova do EducLib.")
        val header = sealed.copyOf(HEADER)
        val prefix = header.copyOfRange(5, HEADER)
        val out = ByteArrayOutputStream(sealed.size)
        ChunkCipher.Opening(spec(key), prefix, header, ByteArrayInputStream(sealed, HEADER, sealed.size - HEADER)) { LocalKeyException() }.copyTo(out)
        return out.toByteArray()
    }

    private fun spec(key: ByteArray): SecretKeySpec {
        require(key.size == KEY_BYTES) { "A chave deve ter $KEY_BYTES bytes." }
        return SecretKeySpec(key, "AES")
    }
}
