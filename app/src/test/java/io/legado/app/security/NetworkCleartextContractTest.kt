package io.legado.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * SEC-CLEARTEXT-01 禁明文 HTTP 契约：
 * - application 必须 usesCleartextTraffic=false 并引用 networkSecurityConfig；
 * - base-config cleartextTrafficPermitted=false，默认拦截所有 http 明文；
 * - 明文例外只允许集中在可枚举白名单 domain-config 内，白名单外无双栈明文；
 * - debug-overrides 仅 debug 构建生效（平台行为），release 不继承其明文放行。
 */
class NetworkCleartextContractTest {

    private val manifest = File("src/main/AndroidManifest.xml")
    private val networkConfig = File("src/main/res/xml/network_security_config.xml")

    private fun parse(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
    }.newDocumentBuilder().parse(file)

    @Test
    fun `manifest application disallows cleartext and references network config`() {
        val doc = parse(manifest)
        val app = doc.getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals("application 必须 usesCleartextTraffic=false", "false", app.getAttribute("android:usesCleartextTraffic"))
        assertEquals("application 必须引用 @xml/network_security_config", "@xml/network_security_config", app.getAttribute("android:networkSecurityConfig"))
    }

    @Test
    fun `base config denies cleartext traffic`() {
        val doc = parse(networkConfig)
        val base = doc.getElementsByTagName("base-config").item(0) as org.w3c.dom.Element
        assertEquals("base-config 默认必须拒绝明文 HTTP", "false", base.getAttribute("cleartextTrafficPermitted"))
    }

    @Test
    fun `cleartext exceptions are limited to enumerated whitelist domains`() {
        val doc = parse(networkConfig)
        val whitelist = mutableListOf<String>()
        val permittedConfigs = doc.getElementsByTagName("domain-config")
        for (i in 0 until permittedConfigs.length) {
            val cfg = permittedConfigs.item(i) as org.w3c.dom.Element
            if (cfg.getAttribute("cleartextTrafficPermitted") == "true") {
                val domains = cfg.getElementsByTagName("domain")
                for (j in 0 until domains.length) {
                    val host = (domains.item(j) as org.w3c.dom.Element).textContent.trim()
                    assertTrue("白名单 domain-config 的 <domain> 不能为空", host.isNotEmpty())
                    whitelist.add(host)
                }
            }
        }
        assertTrue("明文例外白名单必须集中可枚举，且至少登记一个域名", whitelist.isNotEmpty())
        // base-config 已判 false：未列入白名单的域一律回落默认拒绝，白名单外无双栈明文。
    }
}
