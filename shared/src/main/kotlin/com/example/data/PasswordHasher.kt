package com.example.data

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Armazena senhas locais apenas como hash PBKDF2-HMAC-SHA256 com salt aleatório.
 *
 * Formato: `pbkdf2_sha256$<iterações>$<saltHex>$<hashHex>`.
 *
 * PBKDF2 é implementado sobre `HmacSHA256` porque `PBKDF2WithHmacSHA256` só existe no
 * Android a partir da API 26, e o app suporta a API 24.
 */
object PasswordHasher {
    const val PREFIX = "pbkdf2_sha256"
    const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 32
    private const val HMAC = "HmacSHA256"
    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val digest = pbkdf2(password, salt, ITERATIONS, KEY_BYTES)
        return "$PREFIX\$$ITERATIONS\$${salt.toHex()}\$${digest.toHex()}"
    }

    /** Retorna true somente se [password] corresponder ao hash armazenado. Texto puro retorna false. */
    fun verify(password: String, stored: String?): Boolean {
        if (!isHashed(stored)) return false
        // Senha vazia nunca confere. Sem esta checagem, a chave HMAC vazia lança exceção e derruba o login.
        if (password.isEmpty()) return false
        val parts = stored!!.split('$')
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 1) return false
        val salt = parts[2].fromHex() ?: return false
        val expected = parts[3].fromHex() ?: return false
        if (expected.isEmpty()) return false
        val actual = pbkdf2(password, salt, iterations, expected.size)
        return MessageDigest.isEqual(expected, actual)
    }

    fun isHashed(value: String?): Boolean = value != null && value.startsWith("$PREFIX\$")

    /**
     * Usado pela migração do banco: converte senha em texto puro para hash.
     * Valores vazios ou já hasheados são devolvidos sem alteração.
     */
    fun migrateStoredValue(value: String?): String? {
        if (value.isNullOrBlank() || isHashed(value)) return value
        return hash(value)
    }

    /** PBKDF2 (RFC 8018) com HMAC-SHA256 como PRF. */
    internal fun pbkdf2(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
        val mac = Mac.getInstance(HMAC)
        mac.init(SecretKeySpec(password.toByteArray(Charsets.UTF_8), HMAC))
        val hLen = mac.macLength
        val blocks = (keyBytes + hLen - 1) / hLen
        val out = ByteArray(keyBytes)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(byteArrayOf(
                (block ushr 24).toByte(), (block ushr 16).toByte(),
                (block ushr 8).toByte(), block.toByte(),
            ))
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 2..iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
            val offset = (block - 1) * hLen
            System.arraycopy(t, 0, out, offset, minOf(hLen, keyBytes - offset))
        }
        return out
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching { ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() } }.getOrNull()
    }
}
