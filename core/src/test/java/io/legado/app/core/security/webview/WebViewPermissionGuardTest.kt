package io.legado.app.core.security.webview

import io.legado.app.core.security.webview.WebViewPermissionGuard.WebViewCapability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SEC-WEBVIEW-01 敏感权限守卫单测（纯 JVM，JUnit4；执行留云端 CI）。
 *
 * 锁定口径：相机 / 麦克风 / 定位 / 文件系统任意访问在 WebView 沙箱内恒拒绝；
 * 拒绝诊断非空；denyAll 覆盖全部能力。
 */
class WebViewPermissionGuardTest {

    /** 全部敏感能力在沙箱内不可得：isGranted 恒 false。 */
    @Test
    fun `all sensitive capabilities denied`() {
        WebViewCapability.values().forEach { capability ->
            assertFalse("${capability} 不应可得", WebViewPermissionGuard.isGranted(capability))
        }
    }

    /** 受理请求恒拒绝，原因码固定，诊断文案非空且点名能力。 */
    @Test
    fun `request denied with non empty diagnosis`() {
        WebViewCapability.values().forEach { capability ->
            val decision = WebViewPermissionGuard.request(capability)
            assertFalse(decision.granted)
            assertTrue(decision.denied)
            assertEquals("permission_denied_webview_sandbox", decision.reason)
            assertTrue(decision.diagnosis.isNotEmpty())
        }
    }

    /** 相机拒绝诊断落到原生授权入口口径。 */
    @Test
    fun `camera diagnosis routes to native entry`() {
        val diagnosis = WebViewPermissionGuard.diagnose(WebViewCapability.CAMERA)
        assertTrue(diagnosis.contains("相机"))
        assertTrue(diagnosis.contains("原生"))
    }

    /** denyAll 覆盖枚举全部能力，且每条均为拒绝。 */
    @Test
    fun `denyAll covers every capability and denies`() {
        val decisions = WebViewPermissionGuard.denyAll()
        assertEquals(WebViewCapability.values().size, decisions.size)
        assertTrue(decisions.all { it.denied })
    }
}
