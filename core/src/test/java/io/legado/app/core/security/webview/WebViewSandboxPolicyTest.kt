package io.legado.app.core.security.webview

import io.legado.app.core.security.webview.WebViewSandboxPolicy.WebViewScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SEC-WEBVIEW-01 沙箱策略单测（纯 JVM，JUnit4，不依赖 Android 运行时；执行留云端 CI）。
 *
 * 锁定口径：场景仅书源 / 帮助豁免；URL 仅 https 且命中宿主白名单；JS bridge 恒拒；
 * 空 / 畸形输入不崩。每条用例标注「改坏哪条规则会让它红」。
 */
class WebViewSandboxPolicyTest {

    private val hosts = setOf("example.com", "reader.legado.cn")

    // —— 场景豁免 ——

    /** 仅 BOOK_SOURCE / HELP 为豁免场景；OTHER 不豁免。 */
    @Test
    fun `only book source and help scenes exempt`() {
        assertTrue(WebViewSandboxPolicy.isExemptScene(WebViewScene.BOOK_SOURCE))
        assertTrue(WebViewSandboxPolicy.isExemptScene(WebViewScene.HELP))
        assertFalse(WebViewSandboxPolicy.isExemptScene(WebViewScene.OTHER))
    }

    /** 非豁免场景：即便 URL 合法也拒绝，原因码 scene_not_exempt。 */
    @Test
    fun `non exempt scene rejected even with valid url`() {
        val verdict = WebViewSandboxPolicy.allowUrl(
            url = "https://reader.legado.cn/anything",
            scene = WebViewScene.OTHER,
            allowedHosts = hosts
        )
        assertFalse(verdict.allowed)
        assertEquals("scene_not_exempt", verdict.reason)
        assertTrue(verdict.diagnosis.isNotEmpty())
    }

    /** 豁免场景 + 白名单 URL：放行。 */
    @Test
    fun `exempt scene with whitelisted url allowed`() {
        val verdict = WebViewSandboxPolicy.allowUrl(
            url = "https://reader.legado.cn/help",
            scene = WebViewScene.HELP,
            allowedHosts = hosts
        )
        assertTrue(verdict.allowed)
        assertEquals("allowed", verdict.reason)
    }

    // —— URL 白名单 ——

    /** https 且严格命中白名单宿主：放行。 */
    @Test
    fun `allowed https exact host passes`() {
        assertTrue(WebViewSandboxPolicy.isUrlAllowed("https://reader.legado.cn/book/1", hosts))
    }

    /** https 且为白名单宿主的点边界子域：放行。 */
    @Test
    fun `allowed https subdomain passes`() {
        assertTrue(WebViewSandboxPolicy.isUrlAllowed("https://api.example.com/x", hosts))
    }

    /** 明文 http 一律拒绝：红线禁明文。 */
    @Test
    fun `plain http rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("http://example.com/x", hosts))
    }

    /** javascript: 方案拒绝：阻断脚本伪协议直达。 */
    @Test
    fun `javascript scheme rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("javascript:alert(1)", hosts))
    }

    /** file: / data: / intent: 方案拒绝：阻断本地文件与外部唤起通道。 */
    @Test
    fun `file data intent schemes rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("file:///etc/passwd", hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("data:text/html,<script>x</script>", hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("intent://example.com/#Intent;end", hosts))
    }

    /** 非白名单宿主拒绝。 */
    @Test
    fun `non whitelist host rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("https://evil.example.cn/", hosts))
    }

    /** 后缀仿冒：notexample.com 不得命中 example.com 白名单（点边界匹配）。 */
    @Test
    fun `lookalike suffix host rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("https://notexample.com/", hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("https://example.com.evil.cn/", hosts))
    }

    /** 带 userinfo（user:pass@host）的畸形宿主拒绝。 */
    @Test
    fun `url with userinfo rejected`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("https://user:pass@example.com/", hosts))
    }

    /** null / 空白 URL 不抛异常，按拒绝处理。 */
    @Test
    fun `null blank and malformed url rejected without throwing`() {
        assertFalse(WebViewSandboxPolicy.isUrlAllowed(null, hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("", hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("   ", hosts))
        assertFalse(WebViewSandboxPolicy.isUrlAllowed("https://", hosts))
    }

    // —— JS bridge ——

    /** JS bridge 全局恒关：常量与查询口径一致。 */
    @Test
    fun `js bridge always denied`() {
        assertFalse(WebViewSandboxPolicy.JS_BRIDGE_ENABLED)
        assertFalse(WebViewSandboxPolicy.isJsBridgeAllowed())
    }

    /** 受理开启 bridge 的请求：恒拒绝，原因码 js_bridge_forbidden，诊断非空。 */
    @Test
    fun `request js bridge rejected with diagnosis`() {
        val named = WebViewSandboxPolicy.requestJsBridge("BridgeHost")
        assertFalse(named.allowed)
        assertEquals("js_bridge_forbidden", named.reason)
        assertTrue(named.diagnosis.contains("BridgeHost"))

        val unnamed = WebViewSandboxPolicy.requestJsBridge(null)
        assertFalse(unnamed.allowed)
        assertTrue(unnamed.diagnosis.isNotEmpty())
    }
}
