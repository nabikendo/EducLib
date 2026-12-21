package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Uma consulta recusada não pode virar "você está na versão mais recente": era assim que alguém
 * ficava numa versão antiga achando que estava em dia.
 */
class UpdateCheckMessageTest {
    @Test
    fun rateLimitExplainsTheRefusal() {
        val message = updateCheckFailureMessage(403)
        assertTrue(message.contains("pedidos demais"))
        assertFalse(message.contains("mais recente"))
        assertEquals(updateCheckFailureMessage(429), message)
    }

    @Test
    fun serverErrorSaysGitHubIsDown() {
        assertTrue(updateCheckFailureMessage(503).contains("fora do ar"))
    }

    @Test
    fun otherCodesCarryTheNumber() {
        assertTrue(updateCheckFailureMessage(418).contains("418"))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(AppUpdateChecker.isVersionNewer("16.9.1", "16.8.1"))
        assertTrue(AppUpdateChecker.isVersionNewer("16.10.0", "16.9.9"))
        assertFalse(AppUpdateChecker.isVersionNewer("16.9.1", "16.9.1"))
        assertFalse(AppUpdateChecker.isVersionNewer("16.8.1", "16.9.0"))
    }
}
