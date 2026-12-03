package io.legado.app.core.text.layout.marginalia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 统计收口单测：各留痕次数、平均版心占比、最小行数、压缩页数与输入一致。纯 JVM 夹具。
 */
class MarginStatsTest {

    @Test
    fun `stats tally matches recorded inputs`() {
        val stats = MarginStats()
        val line = 20f

        // 页一：健康、无覆写、批注排外侧。
        val ratioOk = MarginRatio.default()
        val coreOk = Core.core(ratioOk, pageW = 300f, pageH = 300f)
        val overrideNone = Override.override(ratioOk, ManualMargin())
        stats.record(300f, 300f, coreOk.rect, ratioOk, coreOk, overrideNone, AnnotableFit.FITS, line)

        // 页二：超上限压缩、版心挤瘦、手动项被忽略、批注移内侧。
        val ratioSqueezed = MarginRatio.of(0.2f, 0.2f, 0.2f, 0.2f)
        val coreStarved = Core.core(
            ratioSqueezed, pageW = 80f, pageH = 80f,
            minLines = 3, lineHeightPx = line, minCols = 1, charWidthPx = 20f,
        )
        val overrideIgnored = Override.override(ratioOk, ManualMargin(top = 0.2f, bottom = -1f))
        stats.record(80f, 80f, coreStarved.rect, ratioSqueezed, coreStarved, overrideIgnored, AnnotableFit.SHIFT_INNER, line)

        // 页三：满幅无留白、批注排天头。
        val ratioEdge = MarginRatio.of(0f, 0f, 0f, 0f)
        val coreEdge = Core.core(ratioEdge, pageW = 300f, pageH = 300f)
        stats.record(300f, 300f, coreEdge.rect, ratioEdge, coreEdge, null, AnnotableFit.STACK_TOP, line)

        val snap = stats.snapshot()
        assertEquals(3, snap.pages)
        assertEquals(0, snap.invalid)
        assertEquals(1, snap.squeezed)
        assertEquals(1, snap.edgeToEdge)
        assertEquals(1, snap.starved)
        assertEquals(1, snap.shrunk)
        assertEquals(1, snap.ignored)
        assertEquals(1, snap.noOverride)
        assertEquals(1, snap.fits)
        assertEquals(1, snap.shiftInner)
        assertEquals(1, snap.stackTop)

        // 被压缩页：页二既 squeezed 又 shrunk，只计一页。
        assertEquals(1, snap.compressedPages)
        // 平均版心占比落在 0..1；最小行数为三行（页二挤瘦后刚好够三行）。
        assertTrue(snap.avgCoreRatio in 0.0..1.0)
        assertEquals(3, snap.minCoreRows)
    }

    @Test
    fun `empty stats report zeroed snapshot`() {
        val snap = MarginStats().snapshot()
        assertEquals(0, snap.pages)
        assertEquals(0, snap.minCoreRows)
        assertEquals(0.0, snap.avgCoreRatio, 1e-9)
        assertEquals(0, snap.compressedPages)
    }
}
