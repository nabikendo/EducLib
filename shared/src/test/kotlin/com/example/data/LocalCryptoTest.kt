package com.example.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCryptoTest {
    private val key = LocalCrypto.newKey()
    private val mb = 1024 * 1024

    @Test
    fun roundTripsSmallEmptyAndMultiChunkData() {
        for (size in listOf(0, 1, 1000, mb - 1, mb, mb + 1, 3 * mb + 17)) {
            val data = ByteArray(size) { (it * 31 + 7).toByte() }
            val sealed = LocalCrypto.seal(key, data)
            assertTrue(LocalCrypto.isSealed(sealed))
            assertArrayEquals("tamanho $size", data, LocalCrypto.open(key, sealed))
        }
    }

    @Test
    fun namesDoNotAppearInTheSealedBytes() {
        val sealed = LocalCrypto.seal(key, """{"borrowers":[{"name":"Ana Sigilosa"}]}""".toByteArray())
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Ana Sigilosa"))
        assertFalse(LocalCrypto.isSealed("{\"books\":[]}".toByteArray()))
    }

    @Test
    fun wrongKeyTamperingOrTruncationAreRefused() {
        val data = ByteArray(2 * mb + 5) { it.toByte() }
        val sealed = LocalCrypto.seal(key, data)
        assertThrows(LocalKeyException::class.java) { LocalCrypto.open(LocalCrypto.newKey(), sealed) }
        assertThrows(LocalKeyException::class.java) { LocalCrypto.open(key, sealed.copyOf(sealed.size - 1)) }
        assertThrows(LocalKeyException::class.java) { LocalCrypto.open(key, sealed.copyOf(12 + mb + 16)) }
        val flipped = sealed.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() }
        assertThrows(LocalKeyException::class.java) { LocalCrypto.open(key, flipped) }
        val header = sealed.copyOf().also { it[6] = (it[6].toInt() xor 1).toByte() }
        assertThrows(LocalKeyException::class.java) { LocalCrypto.open(key, header) }
    }

    @Test
    fun sameDataSealsDifferentlyEachTime() {
        val data = "mesmo conteúdo".toByteArray()
        assertFalse(LocalCrypto.seal(key, data).contentEquals(LocalCrypto.seal(key, data)))
    }
}
