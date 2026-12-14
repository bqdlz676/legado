package io.legado.app.ui.rss.read

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * RSS 阅读页字号档位 + 五态接线契约。
 *
 * 前半段对纯函数档位表逐字断言（生产源 `RssReadFontZoom.kt` 字面量原样抄入）；
 * 后半段读生产源码文本，断言离线 / 邻项 / 字号 / 原文入口确实接线到宿主与壳，防止后续改皮时漏挂。
 */
class RssReadFontZoomContractTest {

    @Test
    fun `zoom steps are the five percent tiers verbatim`() {
        // 字面量逐字抄自生产源 RssReadFontZoom.kt：100 / 110 / 120 / 130 / 140。
        assertEquals(listOf(100, 110, 120, 130, 140), rssFontZoomSteps)
    }

    @Test
    fun `zoom index resolves exact tier and clamps unknown values to nearest`() {
        assertEquals(0, rssFontZoomIndexOf(100))
        assertEquals(2, rssFontZoomIndexOf(120))
        assertEquals(4, rssFontZoomIndexOf(140))
        // 越界值回落到最近合法档：低于 100 归首档，高于 140 归末档。
        assertEquals(0, rssFontZoomIndexOf(80))
        assertEquals(4, rssFontZoomIndexOf(180))
    }

    @Test
    fun `zoom steps clamp at both ends`() {
        assertEquals(0, rssFontZoomStepDown(0))
        assertEquals(1, rssFontZoomStepDown(2))
        assertEquals(4, rssFontZoomStepUp(4))
        assertEquals(3, rssFontZoomStepUp(2))
        assertEquals(100, rssFontZoomAt(0))
        assertEquals(140, rssFontZoomAt(4))
        // 索引越界钳制，不抛越界异常。
        assertEquals(100, rssFontZoomAt(-3))
        assertEquals(140, rssFontZoomAt(9))
    }

    @Test
    fun `activity wires offline detection neighbors and zoom into webview`() {
        val activity = readProjectFile("src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt")
        // 离线态首判与重试复判都走既有网络工具，不另造离线判定。
        assertTrue(activity.contains("NetworkUtils.isAvailable()"))
        // 邻项流订阅 + 邻项跳转走既有 start 入口。
        assertTrue(activity.contains("neighborArticlesLiveData"))
        assertTrue(activity.contains("openNeighbor"))
        // 字号档落到 WebView textZoom，旋钮与既有 WebView 口径一致。
        assertTrue(activity.contains("textZoom = rssFontZoomAt(index)"))
        assertTrue(activity.contains("rssFontZoomStepUp"))
        assertTrue(activity.contains("rssFontZoomStepDown"))
    }

    @Test
    fun `shell renders offline state prev next origin and zoom controls`() {
        val shell = readProjectFile("src/main/java/io/legado/app/ui/rss/read/ink/ReadRssShell.kt")
        assertTrue(shell.contains("RssOfflineState("))
        assertTrue(shell.contains("onRetry = onRetry"))
        assertTrue(shell.contains("\"上一篇\""))
        assertTrue(shell.contains("\"下一篇\""))
        assertTrue(shell.contains("\"原文\""))
        assertTrue(shell.contains("rssFontZoomAt(fontZoomIndex)"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
