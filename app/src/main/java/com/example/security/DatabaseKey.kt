package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A chave do banco existe, mas o Android não a devolve: o banco fica como está, nada é apagado. */
class DatabaseKeyException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Chave que cifra o banco do app (SQLCipher). São 32 bytes aleatórios, guardados num arquivo só depois de
 * cifrados por uma chave do Android Keystore, que não sai do aparelho e não pede digital nem PIN: o lembrete
 * de atrasos e o widget também abrem o banco, sem ninguém na tela.
 *
 * O arquivo fica em `noBackupFilesDir`, e o app já não entra no backup do Android (`allowBackup="false"`):
 * num aparelho novo a chave do Keystore não existiria, então de nada serviria levar o arquivo.
 */
object DatabaseKey {
    private const val ALIAS = "educlib_banco"
    private const val FILE = "banco.chave"
    private const val VERSION: Byte = 1
    private const val IV = 12
    const val KEY_BYTES = 32

    fun file(context: Context): File = File(context.noBackupFilesDir, FILE)

    /** A chave guardada, ou null se ainda não há chave. Lança [DatabaseKeyException] se ela existe mas não abre. */
    fun existing(context: Context): ByteArray? {
        val file = file(context)
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (bytes.size != 2 + IV + KEY_BYTES + 16 || bytes[0] != VERSION || bytes[1].toInt() != IV) {
            throw DatabaseKeyException("O arquivo da chave do banco está danificado.")
        }
        val keystoreKey = keystoreKey(create = false)
            ?: throw DatabaseKeyException("A chave do banco não está mais no Android deste aparelho.")
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, keystoreKey, GCMParameterSpec(128, bytes, 2, IV))
                doFinal(bytes, 2 + IV, bytes.size - 2 - IV)
            }
        } catch (e: Exception) {
            throw DatabaseKeyException("O Android não conseguiu abrir a chave do banco.", e)
        }
    }

    /**
     * Cria uma chave nova e a grava. Só pode ser chamada quando não há banco cifrado, porque a chave antiga
     * se perde. Grava num arquivo temporário e troca de nome, para nunca deixar meio arquivo.
     */
    fun create(context: Context): ByteArray {
        val key = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey(create = true)) }
        val iv = cipher.iv
        check(iv.size == IV) { "IV inesperado do Keystore." }
        val sealed = byteArrayOf(VERSION, IV.toByte()) + iv + cipher.doFinal(key)
        val file = file(context)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "$FILE.tmp")
        tmp.outputStream().use { it.write(sealed); it.fd.sync() }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw DatabaseKeyException("Não foi possível gravar a chave do banco.")
        }
        // Confere antes de usar: uma chave que não abre depois tornaria o banco ilegível.
        check(existing(context)?.contentEquals(key) == true) { "A chave do banco não foi gravada direito." }
        return key
    }

    /** O formato que o SQLCipher entende como chave pronta, sem passar pela derivação de senha (mais rápido). */
    fun passphrase(key: ByteArray): ByteArray {
        require(key.size == KEY_BYTES)
        return ("x'" + key.joinToString("") { "%02x".format(it) } + "'").toByteArray(Charsets.US_ASCII)
    }

    private fun keystoreKey(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }
}
