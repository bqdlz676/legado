package io.legado.app.help.http

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Q-868 跨闸嵌套收口契约（静态结构锁定）。
 *
 * 背景：[ForegroundWebViewGate] 与 [BackstageScrapeGate] 各自独立持一份 Semaphore，
 * 口径声明「两闸不互相嵌套、不重复套层」。Q-858 验收判据 3 曾判 FAIL：
 * BottomWebViewDialog 持有前台许可期间，经 AnalyzeUrl → BackstageWebView 进入后台闸。
 *
 * 本测试为 JVM 静态契约：读取生产源码，锁定两条结构事实——
 * 1. 弹窗内后台抓取调用点（getStrResponseAwait）位于前台 acquire 之前，
 *    前台许可持有段（acquire 到 release）内不再出现后台闸入口；
 * 2. 其余五处前台宿主源码不直接引用后台 WebView 抓取入口。
 *
 * 为什么不用 fake Semaphore 做行为断言：两闸许可在合法并发下本就可同时被不同协程持有，
 * 全局计数无法区分「同一调用栈嵌套」与「合法并发占用」；嵌套是调用点次序属性，
 * 只能在源码结构层锁定（运行期行为需 instrumentation 测试，本仓 JVM 单测面不可达）。
 */
class CrossGateNestingContractTest {

    private fun sourceRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }

    private fun readSource(relativePath: String): List<String> {
        val file = File(sourceRoot(), relativePath)
        assertTrue("source file must exist: $relativePath", file.isFile)
        return file.readText().lines()
    }

    private companion object {
        const val DIALOG = "io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt"

        /** Q-858 六处前台宿主；除弹窗外其余五处不得直接进后台抓取闸。 */
        val OTHER_FOREGROUND_HOSTS = listOf(
            "io/legado/app/ui/book/info/BookInfoActivity.kt",
            "io/legado/app/ui/browser/WebViewActivity.kt",
            "io/legado/app/ui/login/WebViewLoginFragment.kt",
            "io/legado/app/ui/rss/read/ReadRssActivity.kt",
            "io/legado/app/ui/video/VideoPlayerActivity.kt",
        )

        /** 后台闸入口标识：出现即表示该调用栈会进入 [BackstageScrapeGate]。 */
        val BACKSTAGE_ENTRY_MARKERS = listOf("BackstageWebView(", "getStrResponseAwait(")
    }

    @Test
    fun `dialog scrape returns before foreground permit and held region has no backstage entry`() {
        val lines = readSource(DIALOG)

        // 正向计数：源文件确实同时包含两类入口，避免空文件/删空后断言空转。
        assertTrue("dialog must reference foreground gate", lines.any { it.contains("ForegroundWebViewGate.acquire()") })
        assertTrue("dialog must reference backstage scrape entry", lines.any { it.contains("getStrResponseAwait(") })

        val acquireIndex = lines.indexOfFirst { it.contains("ForegroundWebViewGate.acquire()") }
        val releaseIndex = lines.indexOfLast { it.contains("ForegroundWebViewGate.release()") }
        val scrapeIndex = lines.indexOfFirst { it.contains("getStrResponseAwait(") }

        assertTrue("foreground acquire site must exist", acquireIndex >= 0)
        assertTrue("foreground release site must exist", releaseIndex > acquireIndex)
        assertTrue("backstage scrape site must exist", scrapeIndex >= 0)

        // 收口次序：后台抓取在前台 acquire 之前返回；许可不在抓取调用栈内被持有。
        assertTrue(
            "scrape call must precede foreground acquire (line $scrapeIndex vs $acquireIndex)",
            scrapeIndex < acquireIndex,
        )

        // 持有段（acquire 到最后一次 release）内不得出现任何后台闸入口标识。
        val heldRegion = lines.subList(acquireIndex, releaseIndex + 1).joinToString("\n")
        for (marker in BACKSTAGE_ENTRY_MARKERS) {
            assertTrue(
                "held foreground permit region must not contain backstage entry '$marker'",
                !heldRegion.contains(marker),
            )
        }

        // 配对计数：弹窗内 acquire 一处；release 两处（取消路径自归还 + 持牌补偿 helper 体内一处，teardown 经 helper 归还）。
        assertEquals(1, lines.count { it.contains("ForegroundWebViewGate.acquire()") })
        assertEquals(2, lines.count { it.contains("ForegroundWebViewGate.release()") })
    }

    @Test
    fun `other foreground hosts do not reference backstage scrape entry`() {
        for (relativePath in OTHER_FOREGROUND_HOSTS) {
            val source = readSource(relativePath).joinToString("\n")
            for (marker in BACKSTAGE_ENTRY_MARKERS) {
                assertTrue(
                    "$relativePath must not enter backstage gate via '$marker'",
                    !source.contains(marker),
                )
            }
        }
    }

    @Test
    fun `indirect bridge chain passes through foreground nesting guard`() {
        // Q-874：展示期 JS 桥间接分派链（WebJsExtensions → JsExtensions / AnalyzeRule）
        // 必须逐锚点经过跨闸嵌套守卫；未绑桥的后台规则引擎通路不受影响。
        val jsExtensions = readSource("io/legado/app/help/JsExtensions.kt").joinToString("\n")
        val analyzeRule = readSource("io/legado/app/model/analyzeRule/AnalyzeRule.kt").joinToString("\n")
        val foregroundGate = readSource("io/legado/app/help/http/ForegroundWebViewGate.kt").joinToString("\n")
        val backstageGate = readSource("io/legado/app/help/http/BackstageScrapeGate.kt").joinToString("\n")

        // 正向计数：守卫定义确实存在，避免删空后断言空转。
        assertTrue("JsExtensions must declare nesting guard", jsExtensions.contains("fun forbidBackstageNestingIfForegroundBound()"))

        // 后台闸可达委托（ajax / ajaxAll / ajaxTestAll / connect×2 / webView / webViewGetSource）入口均调守卫。
        val guardCalls = jsExtensions.lines().count { it.contains("forbidBackstageNestingIfForegroundBound()") }
        assertTrue("JsExtensions backstage delegates must pass guard (found $guardCalls)", guardCalls >= 6)

        // AnalyzeRule 的 BackstageWebView 直达点同样过守卫。
        assertTrue("AnalyzeRule webJs result must pass guard", analyzeRule.contains("forbidBackstageNestingIfForegroundBound()"))

        // 守卫锚点：前台闸暴露在飞计数；两闸 Semaphore 显式 fair = true。
        assertTrue("foreground gate must expose heldCount anchor", foregroundGate.contains("heldCount"))
        assertTrue("foreground gate semaphore must be fair", foregroundGate.contains("fair = true"))
        assertTrue("backstage gate semaphore must be fair", backstageGate.contains("fair = true"))

        // 弹窗展示期置桥绑定态、teardown 复位。
        val dialog = readSource(DIALOG).joinToString("\n")
        assertTrue("dialog must bind foreground bridge after acquire", dialog.contains("bindForegroundBridge(true)"))
        assertTrue("dialog must unbind foreground bridge on teardown", dialog.contains("bindForegroundBridge(false)"))
    }
}
