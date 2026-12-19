package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun hashDoesNotContainPlaintextAndUsesVersionedFormat() {
        val stored = PasswordHasher.hash("segredo-forte")

        assertTrue(stored.startsWith("${PasswordHasher.PREFIX}\$${PasswordHasher.ITERATIONS}\$"))
        assertFalse(stored.contains("segredo-forte"))
        assertEquals(4, stored.split('$').size)
    }

    @Test
    fun verifyAcceptsCorrectPasswordAndRejectsOthers() {
        val stored = PasswordHasher.hash("admin123")

        assertTrue(PasswordHasher.verify("admin123", stored))
        assertFalse(PasswordHasher.verify("admin124", stored))
        assertFalse(PasswordHasher.verify("", stored))
        assertFalse(PasswordHasher.verify("admin123 ", stored))
    }

    @Test
    fun saltMakesEqualPasswordsStoreDifferently() {
        val first = PasswordHasher.hash("mesma-senha")
        val second = PasswordHasher.hash("mesma-senha")

        assertNotEquals(first, second)
        assertTrue(PasswordHasher.verify("mesma-senha", first))
        assertTrue(PasswordHasher.verify("mesma-senha", second))
    }

    @Test
    fun plaintextOrMalformedValuesNeverVerify() {
        assertFalse(PasswordHasher.verify("admin123", "admin123"))
        assertFalse(PasswordHasher.verify("admin123", null))
        assertFalse(PasswordHasher.verify("admin123", ""))
        assertFalse(PasswordHasher.verify("admin123", "pbkdf2_sha256\$abc\$00\$00"))
        assertFalse(PasswordHasher.verify("admin123", "pbkdf2_sha256\$0\$00\$00"))
        assertFalse(PasswordHasher.verify("admin123", "pbkdf2_sha256\$10\$zz\$00"))
        assertFalse(PasswordHasher.verify("admin123", "pbkdf2_sha256\$10\$00\$"))
    }

    @Test
    fun tamperedHashFails() {
        val stored = PasswordHasher.hash("abc")
        val parts = stored.split('$').toMutableList()
        parts[3] = parts[3].replaceRange(0, 2, if (parts[3].startsWith("00")) "11" else "00")

        assertFalse(PasswordHasher.verify("abc", parts.joinToString("$")))
    }

    @Test
    fun migrateStoredValueHashesPlaintextOnly() {
        val migrated = PasswordHasher.migrateStoredValue("legado")

        assertTrue(PasswordHasher.isHashed(migrated))
        assertTrue(PasswordHasher.verify("legado", migrated))

        val alreadyHashed = PasswordHasher.hash("novo")
        assertEquals(alreadyHashed, PasswordHasher.migrateStoredValue(alreadyHashed))
        assertEquals("", PasswordHasher.migrateStoredValue(""))
        assertNull(PasswordHasher.migrateStoredValue(null))
    }
}
