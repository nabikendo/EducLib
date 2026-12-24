package com.example.sync

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement

/**
 * A identidade de um aparelho na sincronização: um par de chaves P-256 criado uma vez e guardado junto com os
 * dados cifrados (no Android, no banco cifrado; no computador, num arquivo cifrado com a chave dele).
 *
 * Depois do pareamento, cada lado guarda só a chave pública do outro. Numa sincronização, quem não tem a chave
 * privada correspondente não consegue calcular a chave da conversa, e a conexão é recusada.
 */
class SyncIdentity(val keys: KeyPair) {
    val publicKey: ByteArray get() = keys.public.encoded
    val fingerprint: String get() = fingerprintOf(publicKey)

    /** Para guardar: duas partes em hexadecimal separadas por ponto. */
    fun encode(): String = hex(keys.private.encoded) + "." + hex(keys.public.encoded)

    companion object {
        fun create(): SyncIdentity = SyncIdentity(newKeyPair())

        fun decode(text: String): SyncIdentity {
            val parts = text.trim().split('.')
            require(parts.size == 2) { "Identidade de sincronização inválida." }
            val factory = KeyFactory.getInstance("EC")
            val private = factory.generatePrivate(PKCS8EncodedKeySpec(unhex(parts[0])))
            val public = readPublicKey(unhex(parts[1]))
            return SyncIdentity(KeyPair(public, private))
        }

        /** Oito bytes do SHA-256 da chave pública, em hexadecimal: o "nome técnico" de um aparelho pareado. */
        fun fingerprintOf(publicKey: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(publicKey).copyOf(8).let(::hex)
    }
}

internal fun newKeyPair(): KeyPair =
    KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

/** Só aceita chaves públicas P-256; qualquer outra coisa é recusada antes de ser usada. */
internal fun readPublicKey(encoded: ByteArray): PublicKey {
    require(encoded.size in 60..200) { "Chave pública inválida." }
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))
    require(key is ECPublicKey && key.params.curve.field.fieldSize == 256 && key.params.order.bitLength() == 256) { "Chave pública inválida." }
    return key
}

internal fun ecdh(mine: PrivateKey, theirs: PublicKey): ByteArray =
    KeyAgreement.getInstance("ECDH").run { init(mine); doPhase(theirs, true); generateSecret() }

// Hexadecimal em vez de Base64: java.util.Base64 só existe no Android 8 em diante, e o app roda no 7.
internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

internal fun unhex(text: String): ByteArray {
    require(text.length % 2 == 0 && text.all { it in '0'..'9' || it in 'a'..'f' }) { "Texto hexadecimal inválido." }
    return ByteArray(text.length / 2) { i -> text.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
}
