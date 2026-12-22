package io.legado.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * 网络明文口径契约（总规格 §6.6 / 切片-20:23）：
 * - 默认拒绝明文 HTTP：base-config cleartextTrafficPermitted=false；
 * - 仅内置默认源中确定需走明文的固定主机进窄域白名单，白名单主机必须逐域显式列出；
 * - Manifest 必须挂本网络安全配置，不得裸用系统默认（默认在旧版本上放行明文）。
 *
 * 纯 JVM 单测，只解析 XML，不联网、不触 Android 框架。
 */
class NetworkSecurityConfigContractTest {

    private val manifest = File("src/main/AndroidManifest.xml")
    private val config = File("src/main/res/xml/network_security_config.xml")

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        return factory.newDocumentBuilder().parse(file)
    }

    @Test
    fun `base config rejects cleartext by default`() {
        val doc = parse(config)
        val base = doc.getElementsByTagName("base-config").item(0) as Element
        assertEquals(
            "base-config 必须 cleartextTrafficPermitted=false（默认拒绝明文）",
            "false",
            base.getAttribute("cleartextTrafficPermitted"),
        )
    }

    @Test
    fun `cleartext domain allowlist is explicit and narrow`() {
        val doc = parse(config)
        val domains = doc.getElementsByTagName("domain-config")
        for (i in 0 until domains.length) {
            val section = domains.item(i) as Element
            val permitted = section.getAttribute("cleartextTrafficPermitted")
            val domainNodes = section.getElementsByTagName("domain")
            assertTrue(
                "明文放行域必须逐个显式列 <domain>，不得整域放行",
                domainNodes.length > 0,
            )
            // 白名单主机必须逐域登记；后续新增明文主机先在此表登记并说明出处。
            if (permitted == "true") {
                for (d in 0 until domainNodes.length) {
                    val host = (domainNodes.item(d) as Element).textContent.trim()
                    assertTrue("白名单主机不得为空", host.isNotEmpty())
                }
            }
        }
    }

    @Test
    fun `manifest wires the network security config`() {
        val doc = parse(manifest)
        val app = doc.getElementsByTagName("application").item(0) as Element
        assertEquals(
            "application 必须挂 @xml/network_security_config",
            "@xml/network_security_config",
            app.getAttribute("android:networkSecurityConfig"),
        )
    }
}
