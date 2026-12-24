package com.example.sync

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Qualquer falha da sincronização, com uma frase que pode ser mostrada a quem usa o app. */
class SyncException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Mensagens com tamanho na frente. Nada maior que [max] é aceito, para um aparelho estranho não esgotar a memória. */
internal class Frames(input: InputStream, output: OutputStream) {
    private val input = DataInputStream(BufferedInputStream(input))
    private val output = DataOutputStream(BufferedOutputStream(output))

    fun send(bytes: ByteArray) {
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    fun receive(max: Int): ByteArray = try {
        val size = input.readInt()
        if (size < 0 || size > max) throw SyncException("O outro aparelho mandou uma mensagem grande demais.")
        ByteArray(size).also { input.readFully(it) }
    } catch (_: EOFException) {
        throw SyncException("A conexão foi interrompida pelo outro aparelho.")
    } catch (_: SocketTimeoutException) {
        throw SyncException("O outro aparelho parou de responder.")
    }
}

/**
 * A conversa depois do aperto de mão: cada mensagem é cifrada com AES-256-GCM, com uma chave para cada sentido
 * e um contador no nonce. Uma mensagem trocada de ordem, repetida, cortada ou alterada faz a leitura falhar.
 */
internal class SecureChannel(private val frames: Frames, sendKey: ByteArray, receiveKey: ByteArray) {
    private val sendKey = SecretKeySpec(sendKey, "AES")
    private val receiveKey = SecretKeySpec(receiveKey, "AES")
    private var sent = 0L
    private var received = 0L

    fun send(type: Int, payload: ByteArray = ByteArray(0)) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sendKey, GCMParameterSpec(128, nonce(sent++)))
        frames.send(cipher.doFinal(byteArrayOf(type.toByte()) + payload))
    }

    fun send(type: Int, text: String) = send(type, text.toByteArray(Charsets.UTF_8))

    /** Lê a próxima mensagem, que tem de ser do tipo [expected]. Um aviso de erro do outro lado vira [SyncException]. */
    fun receive(expected: Int, max: Int = SMALL): ByteArray {
        val sealed = frames.receive(max + 1 + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, receiveKey, GCMParameterSpec(128, nonce(received++)))
        val plain = try {
            cipher.doFinal(sealed)
        } catch (e: AEADBadTagException) {
            throw SyncException("A conexão não é segura: o outro aparelho não é o que foi pareado, ou alguém mexeu na mensagem.", e)
        }
        if (plain.isEmpty()) throw SyncException("O outro aparelho mandou uma mensagem vazia.")
        val type = plain[0].toInt()
        val payload = plain.copyOfRange(1, plain.size)
        if (type == ERROR) throw SyncException(payload.toString(Charsets.UTF_8).take(400))
        if (type != expected) throw SyncException("O outro aparelho respondeu fora de ordem.")
        return payload
    }

    private fun nonce(counter: Long) = ByteBuffer.allocate(12).putInt(0).putLong(counter).array()

    companion object {
        const val TRUST = 1
        const val PAIR = 2
        const val DATA = 3
        const val RESULT = 4
        const val PHOTOS = 5
        const val PHOTO = 6
        const val ERROR = 9
        const val SMALL = 4096
    }
}

/** O que sai do aperto de mão: com quem se está falando, o código de pareamento e o canal cifrado. */
internal class Handshake(val peerName: String, val peerKey: ByteArray, val code: String, val channel: SecureChannel)

/**
 * Aperto de mão da sincronização (versão 1).
 *
 * 1. Celular → computador: nome, chave de identidade e uma chave descartável.
 * 2. Computador → celular: o mesmo, mais um compromisso com um número aleatório dele (o hash do número).
 * 3. Celular → computador: um número aleatório.
 * 4. Computador → celular: o número dele; o celular confere o compromisso.
 *
 * A chave da conversa sai de três trocas ECDH (descartável com descartável, identidade de cada um com a descartável do
 * outro): só quem tem a chave privada da identidade calcula a mesma chave. No primeiro encontro, as duas telas mostram
 * um código de seis dígitos tirado de tudo o que foi trocado; se alguém estiver no meio da conexão, os códigos saem
 * diferentes. O compromisso do passo 2 impede que esse alguém escolha números para fazer os códigos coincidirem.
 */
internal object SyncHandshake {
    private val MAGIC = "EDLS".toByteArray(Charsets.US_ASCII)
    const val VERSION = 1
    private const val NONCE = 32
    private val random = SecureRandom()

    fun asClient(frames: Frames, identity: SyncIdentity, name: String): Handshake {
        val ephemeral = newKeyPair()
        val hello = message { writeHello(this, name, identity.publicKey, ephemeral.public.encoded) }
        frames.send(hello)
        val reply = frames.receive(SecureChannel.SMALL)
        val (peerName, peerId, peerEphemeral, rest) = readHello(reply)
        if (rest.size != 32) throw SyncException("Resposta inválida do outro aparelho.")
        checkPeer(identity, peerId)
        val mine = ByteArray(NONCE).also(random::nextBytes)
        frames.send(mine)
        val theirs = frames.receive(NONCE)
        if (theirs.size != NONCE) throw SyncException("Resposta inválida do outro aparelho.")
        val expected = commitment(peerId, peerEphemeral, identity.publicKey, ephemeral.public.encoded, theirs)
        if (!MessageDigest.isEqual(expected, rest)) throw SyncException("A conexão não é segura: o outro aparelho mudou o que tinha combinado.")
        val transcript = sha256(MAGIC, hello, reply, mine, theirs)
        val secret = ecdh(ephemeral.private, readPublicKey(peerEphemeral)) +
            ecdh(identity.keys.private, readPublicKey(peerEphemeral)) +
            ecdh(ephemeral.private, readPublicKey(peerId))
        val keys = hkdf(transcript, secret, "EDLS-1 chaves".toByteArray(), 64)
        return Handshake(peerName, peerId, code(transcript), SecureChannel(frames, keys.copyOfRange(0, 32), keys.copyOfRange(32, 64)))
    }

    fun asServer(frames: Frames, identity: SyncIdentity, name: String): Handshake {
        val hello = frames.receive(SecureChannel.SMALL)
        val (peerName, peerId, peerEphemeral, rest) = readHello(hello)
        if (rest.isNotEmpty()) throw SyncException("Mensagem inválida do outro aparelho.")
        checkPeer(identity, peerId)
        val ephemeral = newKeyPair()
        val mine = ByteArray(NONCE).also(random::nextBytes)
        val commit = commitment(identity.publicKey, ephemeral.public.encoded, peerId, peerEphemeral, mine)
        val reply = message { writeHello(this, name, identity.publicKey, ephemeral.public.encoded); write(commit) }
        frames.send(reply)
        val theirs = frames.receive(NONCE)
        if (theirs.size != NONCE) throw SyncException("Mensagem inválida do outro aparelho.")
        frames.send(mine)
        val transcript = sha256(MAGIC, hello, reply, theirs, mine)
        val secret = ecdh(ephemeral.private, readPublicKey(peerEphemeral)) +
            ecdh(ephemeral.private, readPublicKey(peerId)) +
            ecdh(identity.keys.private, readPublicKey(peerEphemeral))
        val keys = hkdf(transcript, secret, "EDLS-1 chaves".toByteArray(), 64)
        return Handshake(peerName, peerId, code(transcript), SecureChannel(frames, keys.copyOfRange(32, 64), keys.copyOfRange(0, 32)))
    }

    private fun checkPeer(identity: SyncIdentity, peerId: ByteArray) {
        if (peerId.contentEquals(identity.publicKey)) throw SyncException("O aparelho tentou sincronizar consigo mesmo.")
    }

    private fun writeHello(out: DataOutputStream, name: String, id: ByteArray, ephemeral: ByteArray) {
        out.write(MAGIC)
        out.writeByte(VERSION)
        writeBytes(out, SyncState.cleanName(name).toByteArray(Charsets.UTF_8))
        writeBytes(out, id)
        writeBytes(out, ephemeral)
    }

    private data class Hello(val name: String, val id: ByteArray, val ephemeral: ByteArray, val rest: ByteArray)

    private fun readHello(bytes: ByteArray): Hello {
        try {
            val input = DataInputStream(bytes.inputStream())
            val magic = ByteArray(4).also { input.readFully(it) }
            if (!magic.contentEquals(MAGIC)) throw SyncException("O outro lado não é o EducLib.")
            val version = input.readUnsignedByte()
            if (version != VERSION) throw SyncException("O outro aparelho tem uma versão do EducLib com outra sincronização. Atualize os dois.")
            val name = SyncState.cleanName(readBytes(input, 4 * SyncState.MAX_NAME).toString(Charsets.UTF_8))
            val id = readBytes(input, 200)
            val ephemeral = readBytes(input, 200)
            try {
                readPublicKey(id)
                readPublicKey(ephemeral)
            } catch (e: Exception) {
                throw SyncException("O outro aparelho mandou uma chave inválida.", e)
            }
            return Hello(name, id, ephemeral, input.readBytes())
        } catch (_: EOFException) {
            throw SyncException("Mensagem incompleta do outro aparelho.")
        }
    }

    private fun writeBytes(out: DataOutputStream, bytes: ByteArray) {
        out.writeShort(bytes.size)
        out.write(bytes)
    }

    private fun readBytes(input: DataInputStream, max: Int): ByteArray {
        val size = input.readUnsignedShort()
        if (size > max) throw SyncException("Mensagem inválida do outro aparelho.")
        return ByteArray(size).also { input.readFully(it) }
    }

    private fun message(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { it.write() } }.toByteArray()

    private fun commitment(serverId: ByteArray, serverEphemeral: ByteArray, clientId: ByteArray, clientEphemeral: ByteArray, nonce: ByteArray) =
        sha256("EDLS-1 compromisso".toByteArray(), serverId, serverEphemeral, clientId, clientEphemeral, nonce)

    /** Seis dígitos, mostrados como "123 456". */
    fun code(transcript: ByteArray): String {
        val n = (ByteBuffer.wrap(sha256("EDLS-1 codigo".toByteArray(), transcript)).int.toLong() and 0xffffffffL) % 1_000_000
        val digits = "%06d".format(n)
        return digits.substring(0, 3) + " " + digits.substring(3)
    }
}

internal fun sha256(vararg parts: ByteArray): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    // Cada parte vai com o tamanho na frente, para que partes diferentes nunca deem o mesmo hash.
    parts.forEach { digest.update(ByteBuffer.allocate(4).putInt(it.size).array()); digest.update(it) }
    return digest.digest()
}

/** HKDF com HMAC-SHA256 (RFC 5869). */
internal fun hkdf(salt: ByteArray, secret: ByteArray, info: ByteArray, length: Int): ByteArray {
    fun hmac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
    val prk = hmac(salt, secret)
    val out = ByteArrayOutputStream()
    var block = ByteArray(0)
    var i = 1
    while (out.size() < length) {
        block = hmac(prk, block + info + byteArrayOf(i++.toByte()))
        out.write(block)
    }
    return out.toByteArray().copyOf(length)
}

