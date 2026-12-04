package io.legado.app.core.text.layout.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图注折行单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④注文超版心宽折行、续行与注文首字对齐；附空注文只出前缀行。
 * 夹具版心宽 100、正文字号 10、注文倍数 0.85（注文字号 8.5，全角每字 8.5 宽）。
 */
class CaptionBlockTest {

    private val metrics = FigureMetrics(contentWidth = 100f, contentHeight = 200f, bodyFontSize = 10f)

    @Test
    fun `注文折行续行缩进与注文首字对齐`() {
        // 改坏：续行不缩前缀宽，第二行顶到前缀正下方，即红。
        val note = "一二三四五六七八九十一二三四五六七八九十"
        val block = CaptionBlock.compose("图一", note, CaptionAlign.CENTER, metrics)

        assertEquals(3, block.lines.size)
        assertTrue(block.lines[0].text.startsWith("图一　"))
        // 前缀「图一　」宽 3 字 × 8.5 = 25.5，续行按此缩进。
        assertEquals(25.5f, block.lines[1].indent, 0.001f)
        assertEquals(25.5f, block.lines[2].indent, 0.001f)
        assertEquals(8, block.lines[1].text.length)
        assertEquals(4, block.lines[2].text.length)
    }

    @Test
    fun `空注文只出前缀行不折行`() {
        val block = CaptionBlock.compose("图一", "", CaptionAlign.RIGHT, metrics)

        assertEquals(1, block.lines.size)
        assertEquals(0f, block.lines[0].indent, 0.001f)
    }
}
