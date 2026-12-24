package com.example.data

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Senha errada ou arquivo alterado: as duas coisas são indistinguíveis de propósito. */
class BackupPasswordException :
    Exception("Senha incorreta, ou o arquivo foi alterado ou está incompleto.")

/**
 * Protege uma cópia de segurança com senha: AES-256-GCM, chave derivada por PBKDF2-HMAC-SHA256.
 *
 * O conteúdo vai em blocos de 1 MB, cada um autenticado. Assim um backup de 200 MB com fotos não
 * precisa caber na memória, e o nonce de cada bloco leva o número dele e a marca de "último":
 * trocar a ordem, cortar ou emendar blocos faz a leitura falhar.
 *
 * Cabeçalho: "EDLB" · versão (1) · iterações (4) · salt (16) · prefixo do nonce (7).
 */
object BackupCrypto {
    private val MAGIC = "EDLB".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val ITERATIONS = 210_000
    const val MIN_PASSWORD = 8
    private const val MAX_ITERATIONS = 2_000_000
    private const val SALT = 16
    private const val PREFIX = 7
    private const val HEADER = 4 + 1 + 4 + SALT + PREFIX

    fun isEncrypted(firstBytes: ByteArray): Boolean =
        firstBytes.size >= 4 && firstBytes.copyOf(4).contentEquals(MAGIC)

    fun encrypt(password: String, input: InputStream, output: OutputStream, iterations: Int = ITERATIONS) {
        require(password.length >= MIN_PASSWORD) { "Use uma senha com pelo menos $MIN_PASSWORD caracteres." }
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val prefix = ByteArray(PREFIX).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(prefix).array()
        output.write(header)
        ChunkCipher.seal(deriveKey(password, salt, iterations), prefix, header, input, output)
    }

    /** Quem chama deve descartar [output] se isto lançar exceção: os blocos já escritos não valem sozinhos. */
    fun decrypt(password: String, input: InputStream, output: OutputStream) {
        val header = ByteArray(HEADER)
        try {
            DataInputStream(input).readFully(header)
        } catch (_: EOFException) {
            throw BackupPasswordException()
        }
        val buffer = ByteBuffer.wrap(header)
        val magic = ByteArray(4).also { buffer.get(it) }
        require(magic.contentEquals(MAGIC)) { "Este arquivo não é uma cópia protegida do EducLib." }
        require(buffer.get() == VERSION) { "Esta cópia foi feita por uma versão mais nova do EducLib." }
        val iterations = buffer.int
        // Sem limite, um arquivo malicioso poderia travar o aparelho só pedindo iterações demais.
        require(iterations in 1..MAX_ITERATIONS) { "O cabeçalho da cópia é inválido." }
        val salt = ByteArray(SALT).also { buffer.get(it) }
        val prefix = ByteArray(PREFIX).also { buffer.get(it) }
        if (!ChunkCipher.open(deriveKey(password, salt, iterations), prefix, header, input, output)) throw BackupPasswordException()
    }

    /** Um bloco de PBKDF2 basta: a saída do SHA-256 tem os 32 bytes da chave. */
    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        mac.update(salt)
        mac.update(byteArrayOf(0, 0, 0, 1))
        var u = mac.doFinal()
        val out = u.copyOf()
        for (i in 2..iterations) {
            u = mac.doFinal(u)
            for (j in out.indices) out[j] = (out[j].toInt() xor u[j].toInt()).toByte()
        }
        return SecretKeySpec(out, "AES")
    }
}

/**
 * O miolo das duas proteções ([BackupCrypto] com senha, [LocalCrypto] com a chave do computador): AES-256-GCM
 * em blocos de 1 MB, cada um autenticado. O nonce de cada bloco leva o número dele e a marca de "último", e o
 * cabeçalho do arquivo entra como dado autenticado: trocar a ordem, cortar, emendar ou mudar o cabeçalho faz
 * a leitura falhar.
 */
internal object ChunkCipher {
    const val TAG = 16
    private const val CHUNK = 1024 * 1024

    fun seal(key: SecretKeySpec, prefix: ByteArray, header: ByteArray, input: InputStream, output: OutputStream) {
        var index = 0
        var current = readChunk(input, CHUNK)
        while (true) {
            val next = if (current.size == CHUNK) readChunk(input, CHUNK) else ByteArray(0)
            val last = next.isEmpty()
            output.write(cipher(Cipher.ENCRYPT_MODE, key, prefix, index, last, header).doFinal(current))
            if (last) break
            current = next
            index = Math.addExact(index, 1)
        }
        output.flush()
    }

    /** false se a chave não é a certa ou o conteúdo foi alterado; aí [output] deve ser descartado. */
    fun open(key: SecretKeySpec, prefix: ByteArray, header: ByteArray, input: InputStream, output: OutputStream): Boolean {
        var index = 0
        var current = readChunk(input, CHUNK + TAG)
        while (true) {
            val next = if (current.size == CHUNK + TAG) readChunk(input, CHUNK + TAG) else ByteArray(0)
            val last = next.isEmpty()
            if (current.size < TAG) return false
            val plain = try {
                cipher(Cipher.DECRYPT_MODE, key, prefix, index, last, header).doFinal(current)
            } catch (_: AEADBadTagException) {
                return false
            }
            output.write(plain)
            if (last) break
            current = next
            index = Math.addExact(index, 1)
        }
        output.flush()
        return true
    }

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, index: Int, last: Boolean, header: ByteArray): Cipher {
        val nonce = ByteBuffer.allocate(12).put(prefix).putInt(index).put(if (last) 1 else 0).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG * 8, nonce))
            updateAAD(header)
        }
    }

    private fun readChunk(input: InputStream, size: Int): ByteArray {
        val chunk = ByteArray(size)
        var filled = 0
        while (filled < size) {
            val n = input.read(chunk, filled, size - filled)
            if (n < 0) break
            filled += n
        }
        return if (filled == size) chunk else chunk.copyOf(filled)
    }
}
