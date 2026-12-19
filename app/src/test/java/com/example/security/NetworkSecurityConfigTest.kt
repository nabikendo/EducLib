package com.example.security

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressão da auditoria B3: o app não pode aceitar tráfego em texto claro,
 * e o manifesto precisa apontar para a configuração de rede.
 */
class NetworkSecurityConfigTest {

    private val moduleDir = File(System.getProperty("user.dir") ?: ".")

    private fun parse(path: String) = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(File(moduleDir, path))

    @Test
    fun cleartextTrafficIsDisabledGlobally() {
        val doc = parse("src/main/res/xml/network_security_config.xml")
        val root = doc.documentElement
        assertEquals("network-security-config", root.tagName)

        val baseConfigs = root.getElementsByTagName("base-config")
        assertEquals(1, baseConfigs.length)
        val base = baseConfigs.item(0) as org.w3c.dom.Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))

        assertEquals(0, root.getElementsByTagName("domain-config").length)
    }

    @Test
    fun manifestReferencesTheNetworkSecurityConfig() {
        val doc = parse("src/main/AndroidManifest.xml")
        val application = doc.getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals(
            "@xml/network_security_config",
            application.getAttributeNS("http://schemas.android.com/apk/res/android", "networkSecurityConfig"),
        )
    }

    @Test
    fun crashScreenDoesNotExposeStackTraces() {
        val source = File(moduleDir, "src/main/java/com/example/MainActivity.kt").readText()
        assertFalse(
            "A tela de erro não deve exibir stack trace ao usuário",
            source.contains("getStackTraceString"),
        )
        assertTrue(source.contains("val errorCode = t.javaClass.simpleName"))
    }
}
