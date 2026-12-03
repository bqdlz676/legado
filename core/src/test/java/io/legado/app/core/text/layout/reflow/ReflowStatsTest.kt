package io.legado.app.core.text.layout.reflow

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ReflowStats] 记账口径单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：切换数逐次累加；fellBack / chapterOnly 分别计数；
 * 页码差 = 新页序 − 旧页序，带符号累加，绝对值另记峰值。
 */
class ReflowStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        // 红点：回落/章首计数串台、页码差符号或峰值口径错位，快照断言会红。
        val stats = ReflowStats()
        val anchor = TextAnchor.of(0, 0, 0)
        val normal = ReflowResult(Locator(pageOrdinal = 2, lineInPage = 1, anchor = anchor), anchor, false, false, 1)
        val back = ReflowResult(Locator(pageOrdinal = 5, lineInPage = 0, anchor = anchor), anchor, true, false, 3)
        val chapter = ReflowResult(Locator(pageOrdinal = 0, lineInPage = 0, anchor = anchor), anchor, false, true, 0)

        stats.record(normal, oldPage = 1)  // 页码差 +1
        stats.record(back, oldPage = 2)    // 页码差 +3
        stats.record(chapter, oldPage = 4) // 页码差 -4

        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.switches)
        assertEquals(1, snapshot.fellBack)
        assertEquals(1, snapshot.chapterOnly)
        assertEquals(0, snapshot.pageDeltaSum)
        assertEquals(4, snapshot.maxPageDelta)
    }
}
