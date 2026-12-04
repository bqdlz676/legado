package io.legado.app.core.text.layout.orphan

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 段首孤行判定单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④段首页尾剩余不足标 orphan 且给出需挪行数；⑤短段不拆标 tinyPara。
 */
class WidowTest {

    private val spec = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 20)

    @Test
    fun `页尾残片不足段首下限标 orphan 并给需挪行数`() {
        // 改坏：残片够 / 不够判反，或需挪行数不计残片槽位，即红。
        val orphan = Widow.widow(Paragraph("p", totalLines = 6), linesOnPage = 1, spec)
        assertEquals(WidowStatus.ORPHAN, orphan.status)
        assertEquals(1, orphan.linesToMove)

        val enough = Widow.widow(Paragraph("p", totalLines = 6), linesOnPage = 3, spec)
        assertEquals(WidowStatus.OK, enough.status)
        assertEquals(0, enough.linesToMove)
    }

    @Test
    fun `段落本身短于下限标 tinyPara 整段跟着走`() {
        // 改坏：短段也走拆分判定，即红（一条完整记载会被页缝劈开）。
        val tiny = Widow.widow(Paragraph("p", totalLines = 1), linesOnPage = 1, spec)
        assertEquals(WidowStatus.TINY_PARA, tiny.status)
        assertEquals(1, tiny.linesToMove)

        val zero = Widow.widow(Paragraph("p", totalLines = 0), linesOnPage = 0, spec)
        assertEquals(WidowStatus.TINY_PARA, zero.status)
        assertEquals(0, zero.linesToMove)
    }
}
