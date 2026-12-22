package io.legado.app.help.webView

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WebView 基线剖面授权 / 主机口径 / scheme 分类纯 JVM 单测（不触 WebView / Uri 实例）。
 *
 * 覆盖：
 * - 桥只能在登记剖面绑定：RemoteSource 四桥、LocalAsset 陀螺仪、LocalEditor 草稿桥；跨剖面拒绑、未知桥拒绑；
 * - 主机口径：本地剖面只认空主机 / 回环，远程主机拒；RemoteSource 书源豁免，非空主机放行；
 * - scheme：http/https 放行，legado/yuedu 内部导入，其余拦截待确认。
 */
class WebViewSecurityBaselineContractTest {

    @Test
    fun `remote source bridges allowed only in remote profile`() {
        listOf("nameBasic", "nameJava", "nameSource", "nameCache").forEach { bridge ->
            assertTrue(
                "书源桥 $bridge 必须在 RemoteSource 剖面放行",
                WebViewSecurityBaseline.bridgePermission(WebProfile.RemoteSource, bridge)
                    is WebViewSecurityBaseline.BridgePermission.Allowed,
            )
            assertFalse(
                "书源桥 $bridge 不得越界到 LocalAsset 剖面",
                WebViewSecurityBaseline.bridgePermission(WebProfile.LocalAsset, bridge)
                    is WebViewSecurityBaseline.BridgePermission.Allowed,
            )
            assertFalse(
                "书源桥 $bridge 不得越界到 LocalEditor 剖面",
                WebViewSecurityBaseline.bridgePermission(WebProfile.LocalEditor, bridge)
                    is WebViewSecurityBaseline.BridgePermission.Allowed,
            )
        }
    }

    @Test
    fun `local bridges scoped to their own profile only`() {
        assertTrue(
            "陀螺仪桥仅 LocalAsset 放行",
            WebViewSecurityBaseline.bridgePermission(WebProfile.LocalAsset, "GyroBridge")
                is WebViewSecurityBaseline.BridgePermission.Allowed,
        )
        assertFalse(
            "陀螺仪桥不得进 RemoteSource",
            WebViewSecurityBaseline.bridgePermission(WebProfile.RemoteSource, "GyroBridge")
                is WebViewSecurityBaseline.BridgePermission.Allowed,
        )
        assertTrue(
            "草稿桥仅 LocalEditor 放行",
            WebViewSecurityBaseline.bridgePermission(WebProfile.LocalEditor, "EditorDraft")
                is WebViewSecurityBaseline.BridgePermission.Allowed,
        )
        assertFalse(
            "草稿桥不得进 LocalAsset",
            WebViewSecurityBaseline.bridgePermission(WebProfile.LocalAsset, "EditorDraft")
                is WebViewSecurityBaseline.BridgePermission.Allowed,
        )
    }

    @Test
    fun `unknown bridge denied in every profile`() {
        WebProfile.entries.forEach { profile ->
            val permission = WebViewSecurityBaseline.bridgePermission(profile, "EvilBridge")
            assertTrue("未知桥 $profile 必须拒绑", permission is WebViewSecurityBaseline.BridgePermission.Denied)
        }
    }

    @Test
    fun `local profiles lock host to loopback or same-origin`() {
        assertTrue(WebViewSecurityBaseline.isHostAllowed(WebProfile.LocalAsset, null))
        assertTrue(WebViewSecurityBaseline.isHostAllowed(WebProfile.LocalAsset, "localhost"))
        assertTrue(WebViewSecurityBaseline.isHostAllowed(WebProfile.LocalEditor, "127.0.0.1"))
        assertFalse(WebViewSecurityBaseline.isHostAllowed(WebProfile.LocalAsset, "evil.com"))
        assertFalse(WebViewSecurityBaseline.isHostAllowed(WebProfile.LocalEditor, "evil.cn"))
    }

    @Test
    fun `remote source keeps book source host exemption`() {
        // 书源解析豁免：RemoteSource 不做固定主机白名单，非空 http/https 主机交由源校验与网络层。
        assertTrue(WebViewSecurityBaseline.isHostAllowed(WebProfile.RemoteSource, "example.com"))
        assertFalse(WebViewSecurityBaseline.isHostAllowed(WebProfile.RemoteSource, ""))
    }

    @Test
    fun `scheme classification matches route`() {
        assertTrue(WebViewSecurityBaseline.schemeDecision("http") is WebViewSecurityBaseline.SchemeDecision.Load)
        assertTrue(WebViewSecurityBaseline.schemeDecision("HTTPS") is WebViewSecurityBaseline.SchemeDecision.Load)
        assertTrue(WebViewSecurityBaseline.schemeDecision("legado") is WebViewSecurityBaseline.SchemeDecision.InternalImport)
        assertTrue(WebViewSecurityBaseline.schemeDecision("yuedu") is WebViewSecurityBaseline.SchemeDecision.InternalImport)
        assertTrue(WebViewSecurityBaseline.schemeDecision("javascript") is WebViewSecurityBaseline.SchemeDecision.ExternalConfirm)
        assertTrue(WebViewSecurityBaseline.schemeDecision("file") is WebViewSecurityBaseline.SchemeDecision.ExternalConfirm)
        assertTrue(WebViewSecurityBaseline.schemeDecision(null) is WebViewSecurityBaseline.SchemeDecision.ExternalConfirm)
    }
}
