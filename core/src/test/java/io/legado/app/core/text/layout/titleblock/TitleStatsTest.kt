package io.legado.app.core.text.layout.titleblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 题统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致；附空入账全零、平均量为 null 不抛。
 */
class TitleStatsTest {

    private fun record(
        stats: TitleStats,
        spec: TitleSpec,
        title: String,
        width: Float,
        remain: Float,
    ) {
        val wrap = Wrap.wrap(title, spec, availPx = width)
        val center = Center.center(wrap.lines, spec, availPx = width, vertical = false)
        val space = Space.space(spec, bodyRemainPx = remain)
        stats.record(spec, wrap, center, space)
    }

    @Test
    fun `各标记计数与入账输入一致`() {
        val valid = TitleSpec.of(18f, 2f, 70f, 30f, 0f)
        val clamped = TitleSpec.of(18f, -1f, 45f, 30f, 0f)
        val oneLine = TitleSpec.of(18f, 2f, 200f, 30f, 0f)
        val invalid = TitleSpec.of(0f, 2f, 200f, 30f, 0f)

        val stats = TitleStats()
        record(stats, valid, "天地玄黄宇宙", 70f, remain = 300f)   // 2 行，snapped 60
        record(stats, clamped, "一二三四五六七八九十", 45f, remain = 100f) // 5 行 tooMany，squeezed 30
        record(stats, oneLine, "秋水", 200f, remain = 300f)      // 1 行 singleLine，snapped 60
        record(stats, invalid, "落空", 200f, remain = 50f)         // invalid，starved 0

        val snapshot = stats.snapshot()
        assertEquals(4, snapshot.titles)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.tooManyLinesCount)
        assertEquals(1, snapshot.singleLineCount)
        assertEquals(2, snapshot.snappedCount)
        assertEquals(1, snapshot.squeezedCount)
        assertEquals(1, snapshot.starvedCount)

        // 有效行数 2 + 5 + 1 = 8，3 条有效，均值 8/3；最大 5。
        val averageLines = assertNotNull(snapshot.averageLines)
        assertEquals(8f / 3f, averageLines, 0.001f)
        assertEquals(5, snapshot.maxLines)
        // 留白 60 + 30 + 60 = 150，3 条有效，均值 50。
        val averageSpacePx = assertNotNull(snapshot.averageSpacePx)
        assertEquals(50f, averageSpacePx, 0.001f)
    }

    @Test
    fun `空入账统计全零平均量为 null`() {
        val snapshot = TitleStats().snapshot()
        assertEquals(0, snapshot.titles)
        assertEquals(0, snapshot.invalidCount)
        assertEquals(0, snapshot.clampedCount)
        assertEquals(0, snapshot.tooManyLinesCount)
        assertEquals(0, snapshot.singleLineCount)
        assertEquals(0, snapshot.snappedCount)
        assertEquals(0, snapshot.squeezedCount)
        assertEquals(0, snapshot.starvedCount)
        assertEquals(0, snapshot.maxLines)
        assertNull(snapshot.averageLines)
        assertNull(snapshot.averageSpacePx)
    }
}
