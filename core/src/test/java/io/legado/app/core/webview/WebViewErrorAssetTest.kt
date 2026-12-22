package io.legado.app.core.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-WEBVIEW-01 WebView 错误页与紧凑菜单内核测试。
 * 断言：SSL/离线/404/超时分类正确；SSL 错误不 proceed；四件内置错误页资产登记；紧凑菜单五项。
 * 纯 JVM。
 */
class WebViewErrorAssetTest {

    @Test
    fun `ssl error maps to ssl page and must not proceed`() {
        val model = WebViewErrorAsset.modelFor("certificate error", sslError = true)
        assertEquals(WebViewErrorKind.SSL, model.kind)
        assertTrue(model.retryable)
        assertEquals(WebViewErrorAsset.ASSET_SSL, model.assetKey)
        assertFalse(WebViewErrorAsset.shouldProceedOnSslError())
    }

    @Test
    fun `offline timeout not found classified`() {
        assertTrue(WebViewErrorAsset.modelFor("network unavailable", false).kind == WebViewErrorKind.OFFLINE)
        assertTrue(WebViewErrorAsset.modelFor("timeout", false).kind == WebViewErrorKind.TIMEOUT)
        assertTrue(WebViewErrorAsset.modelFor("404 not found", false).kind == WebViewErrorKind.NOT_FOUND)
        assertFalse(WebViewErrorAsset.modelFor("404 not found", false).retryable)
    }

    @Test
    fun `built in error assets all registered`() {
        assertEquals(4, WebViewErrorAsset.builtInAssets().size)
        assertTrue(WebViewErrorAsset.builtInAssets().contains(WebViewErrorAsset.ASSET_OFFLINE))
    }

    @Test
    fun `compact menu has five spec items`() {
        val menu = WebViewErrorAsset.compactMenu()
        assertEquals(5, menu.size)
        val ids = menu.map { it.id }.toSet()
        assertTrue(ids.contains("reader_mode"))
        assertTrue(ids.contains("saveflow"))
        assertTrue(ids.contains("fitscreen"))
        assertTrue(ids.contains("favorite"))
        assertTrue(ids.contains("copy_link"))
    }
}
