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
 * O conteúdo vai em blocos de 1 MB, cada um autenticado. Assim uma cópia com milhares de fotos não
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
    private const val COPY_BUFFER = 64 * 1024

    fun isEncrypted(firstBytes: ByteArray): Boolean =
        firstBytes.size >= 4 && firstBytes.copyOf(4).contentEquals(MAGIC)

    fun encrypt(password: String, input: InputStream, output: OutputStream, iterations: Int = ITERATIONS) =
        encrypt(password, output, iterations) { input.copyTo(it, COPY_BUFFER) }

    /**
     * Cifra o que [write] escrever, à medida que escreve. O fim do arquivo só é marcado se [write] terminar:
     * uma gravação que falhou no meio não abre como se estivesse inteira.
     */
    fun encrypt(password: String, output: OutputStream, iterations: Int = ITERATIONS, write: (OutputStream) -> Unit) {
        require(password.length >= MIN_PASSWORD) { "Use uma senha com pelo menos $MIN_PASSWORD caracteres." }
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val prefix = ByteArray(PREFIX).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(prefix).array()
        output.write(header)
        val sealing = ChunkCipher.Sealing(deriveKey(password, salt, iterations), prefix, header, output)
        write(sealing)
        sealing.finish()
    }

    /** Quem chama deve descartar [output] se isto lançar exceção: os blocos já escritos não valem sozinhos. */
    fun decrypt(password: String, input: InputStream, output: OutputStream) {
        open(password, input).copyTo(output, COPY_BUFFER)
        output.flush()
    }

    /**
     * O conteúdo aberto, lido aos poucos. A leitura lança [BackupPasswordException] num bloco que não confere,
     * e um arquivo cortado só aparece no fim: quem lê deve ir até o fim antes de confiar no que leu.
     */
    fun open(password: String, input: InputStream): InputStream {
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
        return ChunkCipher.Opening(deriveKey(password, salt, iterations), prefix, header, input) { BackupPasswordException() }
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

    fun seal(key: SecretKeySpec, prefix: ByteArray, header: ByteArray, input: InputStream, output: OutputStream) =
        Sealing(key, prefix, header, output).run { input.copyTo(this); finish() }

    /** Cifra o que for escrito aqui. Sem [finish], o arquivo fica sem o bloco final e não abre. */
    class Sealing(private val key: SecretKeySpec, private val prefix: ByteArray, private val header: ByteArray, private val output: OutputStream) : OutputStream() {
        private val chunk = ByteArray(CHUNK)
        private var filled = 0
        private var index = 0

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            var from = off
            while (from < off + len) {
                // Um bloco cheio espera: só se sabe se ele é o último quando chega mais conteúdo.
                if (filled == CHUNK) { emit(last = false); index = Math.addExact(index, 1) }
                val n = minOf(CHUNK - filled, off + len - from)
                b.copyInto(chunk, filled, from, from + n)
                filled += n
                from += n
            }
        }

        fun finish() {
            emit(last = true)
            output.flush()
        }

        private fun emit(last: Boolean) {
            output.write(cipher(Cipher.ENCRYPT_MODE, key, prefix, index, last, header).doFinal(chunk, 0, filled))
            filled = 0
        }
    }

    /** Abre bloco por bloco. Lança [tampered] se a chave não é a certa ou se o conteúdo foi alterado ou cortado. */
    class Opening(
        private val key: SecretKeySpec, private val prefix: ByteArray, private val header: ByteArray, private val input: InputStream,
        private val tampered: () -> Exception
    ) : InputStream() {
        private var plain = ByteArray(0)
        private var position = 0
        private var index = 0
        private var sealed: ByteArray? = readChunk(input, CHUNK + TAG)

        override fun read(): Int = if (fill()) plain[position++].toInt() and 0xFF else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, plain.size - position)
            plain.copyInto(b, off, position, position + n)
            position += n
            return n
        }

        override fun available(): Int = plain.size - position

        override fun close() = input.close()

        /** Garante que há o que ler; false no fim do arquivo. */
        private fun fill(): Boolean {
            while (position == plain.size) {
                val current = sealed ?: return false
                val next = if (current.size == CHUNK + TAG) readChunk(input, CHUNK + TAG) else ByteArray(0)
                val last = next.isEmpty()
                if (current.size < TAG) throw tampered()
                plain = try {
                    cipher(Cipher.DECRYPT_MODE, key, prefix, index, last, header).doFinal(current)
                } catch (_: AEADBadTagException) {
                    throw tampered()
                }
                position = 0
                sealed = if (last) null else next
                index = Math.addExact(index, 1)
            }
            return true
        }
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
