package io.legado.app.core.text.layout.ribbon

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 绶带统计单测：单次快照与输入一致、汇总累加、空序列归零。纯 JVM 夹具。
 */
class RibbonStatsTest {

    // ⑪ 单次快照：标记、带长、可用宽、最终字号、容量与各输入一致。
    @Test
    fun `record matches inputs`() {
        val spec = RibbonSpec.of(28f, 6f, 4f, 200f)
        val outline = RibbonOutlineFactory.outline(spec, 120f)
        val inset = TextInsetFactory.inset(spec)
        val fit = RibbonFit.fit("第一章", spec, charSizePx = 18f)

        val stats = RibbonStats.record(spec, outline, inset, fit)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.truncatedCount)
        assertEquals(0, stats.collapsedCount)
        assertEquals(120f, stats.bandLengthPx, 1e-6f)
        assertEquals(188f, stats.availableTextWidthPx, 1e-6f)
        assertEquals(18f, stats.finalCharSizePx, 1e-6f)
        assertEquals(10, stats.capacityChars)
    }

    // 汇总：计数 / 带长 / 可用宽 / 容量累加，最终字号取末次记录。
    @Test
    fun `aggregate sums counts and keeps last size`() {
        val spec = RibbonSpec.of(28f, 6f, 4f, 200f)
        val a = RibbonStats.record(
            spec,
            RibbonOutlineFactory.outline(spec, 120f),
            TextInsetFactory.inset(spec),
            RibbonFit.fit("第一章", spec, charSizePx = 18f),
        )

        val bad = RibbonSpec.of(0f, 28f, 28f, 60f)
        val b = RibbonStats.record(
            bad,
            RibbonOutlineFactory.outline(bad, 300f),
            TextInsetFactory.inset(bad),
            RibbonFit.fit("章".repeat(20), bad),
        )

        val merged = RibbonStats.aggregate(listOf(a, b))
        assertEquals(1, merged.clampedCount)
        // a 未截宽也未截尾；b 轮廓截宽与文字截尾在同一记录只计一次，合计 1。
        assertEquals(1, merged.truncatedCount)
        assertEquals(1, merged.collapsedCount)
        assertEquals(180f, merged.bandLengthPx, 1e-6f)
        assertEquals(192f, merged.availableTextWidthPx, 1e-6f)
        assertEquals(b.finalCharSizePx, merged.finalCharSizePx, 1e-6f)
        assertEquals(10, merged.capacityChars)
    }

    // 空序列汇总回 Empty，不除零。
    @Test
    fun `empty aggregate is Empty`() {
        assertEquals(RibbonStats.Empty, RibbonStats.aggregate(emptyList()))
    }
}
