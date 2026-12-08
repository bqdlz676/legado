package io.legado.app.core.text.layout.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 图版统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致；附空输入全零不抛。
 */
class FigureStatsTest {

    private val metrics = FigureMetrics(contentWidth = 100f, contentHeight = 200f, bodyFontSize = 10f)

    @Test
    fun `统计计数与输入标记一致`() {
        // 改坏：任一计数漏算或串项，即红。
        val boxes = listOf(
            assertNotNull(FigureBox.of("a", 200f, 100f, metrics = metrics)),
            assertNotNull(FigureBox.of("b", 100f, 300f, metrics = metrics)),
        )
        val placed = listOf(
            PlacedFigure(boxes[0], null, pushed = true, fitPage = false, groupPushed = false, 150f),
            PlacedFigure(boxes[1], null, pushed = false, fitPage = true, groupPushed = true, 80f),
        )

        val stats = FigureStats.summarize(boxes, placed)

        assertEquals(2, stats.figureCount)
        assertEquals(1, stats.shrunkCount)
        assertEquals(1, stats.pushedCount)
        assertEquals(1, stats.fitPageCount)
        assertEquals(1, stats.groupPushedCount)
    }

    @Test
    fun `空输入统计全零不抛`() {
        assertEquals(FigureStats.Empty, FigureStats.summarize(emptyList(), emptyList()))
    }
}
