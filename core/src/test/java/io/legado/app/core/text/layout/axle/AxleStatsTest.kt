package io.legado.app.core.text.layout.axle

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 卷轴轴头统计快照单测：计数、面积均值、最小可排高与喂入输入逐项吻合。纯 JVM 夹具。
 */
class AxleStatsTest {

    /** A 页：正常右卷，一条贴卷边翻转且过近，装饰不裁。 */
    private fun recordA(): AxleStats {
        val spec = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        val inset = AxleInset.inset(spec, pageWidthPx = 300f, pageHeightPx = 300f)
        val bands = RolledBand.rollSide(
            spec,
            listOf(
                SideBand(BandKind.PAGE_NUMBER, AxleSide.RIGHT, 4f),
                SideBand(BandKind.ANNOTATION, AxleSide.LEFT, 30f),
            ),
        )
        val decor = HeadDecor.decor(spec, inset.rect)
        return AxleStats.record(spec, inset, bands, decor)
    }

    /** B 页：规格非法且留白钳制，版心挤瘦保一行，无卷边，轴头太矮不出装饰。 */
    private fun recordB(): AxleStats {
        val spec = AxleSpec.of(
            headPx = -5f, tailPx = 30f, rollPx = 20f,
            headGapPx = -3f, rollGapPx = 8f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        val inset = AxleInset.inset(spec, pageWidthPx = 300f, pageHeightPx = 20f, lineHeightPx = 20f)
        val bands = RolledBand.rollSide(
            spec, listOf(SideBand(BandKind.LABEL, AxleSide.RIGHT, 12f)),
        )
        val decor = HeadDecor.decor(spec, inset.rect)
        return AxleStats.record(spec, inset, bands, decor)
    }

    // ⑪ 单页快照：各计数与面积、可排高和回执逐项吻合。
    @Test
    fun `single record matches fed receipts`() {
        val a = recordA()
        assertEquals(1, a.pageCount)
        assertEquals(0, a.invalidCount)
        assertEquals(0, a.tooTallCount)
        assertEquals(0, a.clampedCount)
        assertEquals(0, a.exhaustedCount)
        assertEquals(0, a.shrunkCount)
        assertEquals(0, a.noRollCount)
        assertEquals(1, a.tooCloseCount)
        assertEquals(1, a.flippedCount)
        assertEquals(0, a.overlapCount)
        assertEquals(0, a.trimmedCount)
        assertEquals(0, a.noDecorCount)
        assertEquals(0, a.pressedDecorCount)
        // 272 × 210 = 57120；可排高 210。
        assertEquals(57120f, a.averageAreaPx, 1e-6f)
        assertEquals(210f, a.minAvailableHeightPx, 1e-6f)
    }

    // ⑪ 汇总两页：计数累加、面积取均值、可排高取最小，与输入一致。
    @Test
    fun `aggregate sums counts and averages area`() {
        val summary = AxleStats.aggregate(listOf(recordA(), recordB()))

        assertEquals(2, summary.pageCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(0, summary.tooTallCount)
        assertEquals(1, summary.clampedCount)
        assertEquals(1, summary.exhaustedCount)
        assertEquals(1, summary.shrunkCount)
        assertEquals(1, summary.noRollCount)
        assertEquals(1, summary.tooCloseCount)
        assertEquals(1, summary.flippedCount)
        assertEquals(0, summary.overlapCount)
        assertEquals(0, summary.trimmedCount)
        assertEquals(1, summary.noDecorCount)
        assertEquals(0, summary.pressedDecorCount)

        // A 面积 57120，B 面积 300 × 20 = 6000；均值 31560。
        assertEquals(31560f, summary.averageAreaPx, 1e-6f)
        assertEquals(20f, summary.minAvailableHeightPx, 1e-6f)
    }

    // 空序列回 Empty：全零，不除零。
    @Test
    fun `empty aggregate is all zero`() {
        val empty = AxleStats.aggregate(emptyList())
        assertEquals(0, empty.pageCount)
        assertEquals(0f, empty.averageAreaPx, 1e-6f)
        assertEquals(0f, empty.minAvailableHeightPx, 1e-6f)
    }
}
