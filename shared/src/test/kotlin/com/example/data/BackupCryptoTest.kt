package com.example.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    private val password = "biblioteca-2026 ção"
    private val mb = 1024 * 1024

    private fun seal(data: ByteArray) = ByteArrayOutputStream()
        .also { BackupCrypto.encrypt(password, ByteArrayInputStream(data), it, iterations = 1000) }.toByteArray()

    private fun open(data: ByteArray, pass: String = password) = ByteArrayOutputStream()
        .also { BackupCrypto.decrypt(pass, ByteArrayInputStream(data), it) }.toByteArray()

    private fun sample(size: Int) = ByteArray(size) { (it * 31 + it / 251).toByte() }

    @Test fun roundTrip_inEverySizeAroundTheChunk() {
        for (size in listOf(0, 1, 5000, mb - 1, mb, mb + 1, 2 * mb, 2 * mb + 17)) {
            assertArrayEquals("tamanho $size", sample(size), open(seal(sample(size))))
        }
    }

    @Test fun opensACopyMadeByAnotherProgram() {
        // Gerado à parte, em Python, a partir da descrição do formato: se isto falhar, cópias antigas deixam de abrir.
        val sealed = java.util.Base64.getDecoder().decode("RURMQgEAAAPoAAECAwQFBgcICQoLDA0OD2RlZmdoaWqIo3VoCqihGa814uHc72Jjfnmm26G+BXAbmCh+")
        assertEquals("Dom Casmurro", String(open(sealed)))
    }

    @Test fun writingInPieces_isTheSameAsWritingAtOnce() {
        val data = sample(2 * mb + 17)
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypt(password, out, iterations = 1000) { sink ->
            var at = 0
            for (step in generateSequence(1) { it * 3 }) {
                if (at >= data.size) break
                val n = minOf(step, data.size - at)
                sink.write(data, at, n); at += n
            }
        }
        assertArrayEquals(data, open(out.toByteArray()))
        // Lendo de um em um no começo e em pedaços depois.
        val input = BackupCrypto.open(password, ByteArrayInputStream(out.toByteArray()))
        val first = ByteArray(300) { input.read().toByte() }
        assertArrayEquals(data, first + input.readBytes())
        assertEquals(-1, input.read())
    }

    @Test fun interruptedWriting_leavesNothingThatOpens() {
        val out = ByteArrayOutputStream()
        assertThrows(IllegalStateException::class.java) {
            BackupCrypto.encrypt(password, out, iterations = 1000) { it.write(sample(mb + 5)); error("faltou espaço") }
        }
        assertThrows(BackupPasswordException::class.java) { open(out.toByteArray()) }
    }

    @Test fun wrongPassword_fails() {
        assertThrows(BackupPasswordException::class.java) { open(seal(sample(100)), "outra-senha") }
    }

    @Test fun changedByte_failsAnywhere() {
        val sealed = seal(sample(100))
        for (at in listOf(12, 30, 40, sealed.size - 1)) {
            val bad = sealed.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
            assertThrows("byte $at", BackupPasswordException::class.java) { open(bad) }
        }
    }

    @Test fun cutAtChunkBoundary_fails() {
        val sealed = seal(sample(2 * mb + 17))
        assertThrows(BackupPasswordException::class.java) { open(sealed.copyOf(32 + mb + 16)) }
    }

    @Test fun swappedChunks_fail() {
        val s = seal(sample(3 * mb))
        val c = mb + 16
        val swapped = s.copyOfRange(0, 32) + s.copyOfRange(32 + c, 32 + 2 * c) + s.copyOfRange(32, 32 + c) + s.copyOfRange(32 + 2 * c, s.size)
        assertThrows(BackupPasswordException::class.java) { open(swapped) }
    }

    @Test fun sameContent_neverLooksTheSame() = assertFalse(seal(sample(50)).contentEquals(seal(sample(50))))

    @Test fun absurdIterations_areRefusedBeforeWorking() {
        val bad = seal(sample(10)).also { it[5] = 0x7f }
        assertThrows(IllegalArgumentException::class.java) { open(bad) }
    }

    @Test fun shortPassword_isRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.encrypt("1234567", ByteArrayInputStream(sample(1)), ByteArrayOutputStream())
        }
    }

    @Test fun recognisesItsOwnFiles() {
        assertTrue(BackupCrypto.isEncrypted(seal(sample(1))))
        assertFalse(BackupCrypto.isEncrypted("{\"a\":1}".toByteArray()))
    }

    @Test fun csvFormulasBecomeText() {
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\")\"", csvCell("=HYPERLINK(\"http://x\")"))
        assertEquals("\"'+55\"", csvCell("+55"))
        assertEquals("\"Dom Casmurro, 2ª ed.\"", csvCell("Dom Casmurro, 2ª ed."))
    }
}
