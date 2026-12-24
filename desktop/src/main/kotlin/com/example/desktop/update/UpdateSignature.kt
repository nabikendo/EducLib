package com.example.desktop.update

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Confere a assinatura Ed25519 do `SHA256SUMS.txt` publicada ao lado dele como `SHA256SUMS.txt.sig`.
 *
 * O SHA-256 sozinho só prova que o arquivo chegou inteiro: quem conseguisse trocar o instalador na
 * release também trocaria a lista de hashes. A assinatura prova que a lista saiu do workflow de
 * release, que é o único lugar com a chave privada (secret `DESKTOP_UPDATE_SIGNING_KEY`). A chave
 * pública fica dentro do app, em [PUBLIC_KEY_RESOURCE].
 *
 * Formato igual ao do OpenSSL (`openssl pkeyutl -sign -rawin`): a chave pública em PEM
 * (`-----BEGIN PUBLIC KEY-----`) e a assinatura com os 64 bytes crus, sem Base64.
 */
object UpdateSignature {
    const val SIGNATURE_SUFFIX = ".sig"
    const val PUBLIC_KEY_RESOURCE = "/educlib-update-signing-key.pem"
    private const val ED25519_SIGNATURE_SIZE = 64

    /** Lê uma chave pública Ed25519 em PEM. Recusa qualquer outro tipo de chave. */
    fun parsePublicKey(pem: String): PublicKey {
        val body = pem.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("-----") }
            .joinToString("")
        require(pem.contains("-----BEGIN PUBLIC KEY-----") && body.isNotEmpty()) { "Chave pública em formato inesperado." }
        val key = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(body)))
        require(key.algorithm == "Ed25519" || key.algorithm == "EdDSA") { "A chave pública precisa ser Ed25519." }
        return key
    }

    /** Chave embutida no app, ou null se o build não trouxe o arquivo. */
    fun embeddedPublicKey(): PublicKey? =
        UpdateSignature::class.java.getResourceAsStream(PUBLIC_KEY_RESOURCE)?.use { input ->
            parsePublicKey(String(input.readBytes(), Charsets.US_ASCII))
        }

    /** true só quando [signature] tem 64 bytes e é uma assinatura válida de [data] pela [key]. */
    fun verify(data: ByteArray, signature: ByteArray, key: PublicKey): Boolean {
        if (signature.size != ED25519_SIGNATURE_SIZE) return false
        return runCatching {
            Signature.getInstance("Ed25519").run {
                initVerify(key)
                update(data)
                verify(signature)
            }
        }.getOrDefault(false)
    }
}
