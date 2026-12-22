package com.wind.ggbond.classtime.service.shiguang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ShiguangAutoSyncBackupRulesTest {
    private val main = listOf(File("src/main"), File("app/src/main"))
        .first { it.resolve("AndroidManifest.xml").isFile }

    @Test
    fun `清单使用的旧版备份规则排除设备绑定设置`() {
        val root = manifestRule("fullBackupContent", "backup_rules")
        assertEquals("full-backup-content", root.tagName)
        assertBackupScope(root)
    }

    @Test
    fun `清单使用的云备份与设备迁移规则分别排除设备绑定设置`() {
        val root = manifestRule("dataExtractionRules", "data_extraction_rules")
        assertEquals("data-extraction-rules", root.tagName)
        assertBackupScope(root.child("cloud-backup"))
        assertBackupScope(root.child("device-transfer"))
    }

    private fun manifestRule(attribute: String, name: String): Element {
        val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        val app = parser.parse(main.resolve("AndroidManifest.xml")).documentElement.child("application")
        val reference = app.getAttributeNS("http://schemas.android.com/apk/res/android", attribute)
        assertEquals("@xml/$name", reference)
        return parser.parse(main.resolve("res/xml/$name.xml")).documentElement
    }

    private fun Element.child(name: String) = children(name).single()

    private fun Element.children(name: String): List<Element> = (0 until childNodes.length)
        .mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == name }

    private fun assertBackupScope(scope: Element) {
        val includes = scope.children("include")
        if (scope.tagName == "device-transfer") {
            assertTrue("设备迁移应保留原有的默认包含范围", includes.isEmpty())
        } else {
            listOf("sharedpref", "database", "file").forEach { domain ->
                assertTrue("${scope.tagName} 遗漏 $domain", includes.any { it.matches(domain, ".") })
            }
        }
        val excludes = scope.children("exclude")
        listOf(
            "$SHIGUANG_AUTO_SYNC_PREFERENCES.xml", "secure_credentials.xml", "secure_cookies.xml",
            "auto_login_prefs.xml", "auto_login_secure.xml"
        ).forEach { file ->
            assertTrue("${scope.tagName} 未排除 $file", excludes.any { it.matches("sharedpref", file) })
        }
        assertTrue("不应排除所有共享偏好", excludes.none { it.matches("sharedpref", ".") })
    }

    private fun Element.matches(domain: String, path: String) =
        getAttribute("domain") == domain && getAttribute("path") == path

}
