package io.legado.app.core.a2.pagenum2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * pagenum2 四件（Model / PageNumRules2 / PageNumCore2 / PageNumStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：第N页 / - N - / N/M / 罗马 / 中文数字五形态；
 * 空白 / 小写 / 全角推定标 ASSUMED；越上界钳制标 CLAMPED；非法留痕；
 * 序列非降序校验，跳号 / 回落 / 重复分账；页眉页脚页码行剥离出正文。
 */
class Pagenum2Test {

    /** 正例：第N页形态，数值与形态逐字对账。 */
    @Test
    fun diJie() {
        val out = PageNumCore2.recognize("第12页")
        assertEquals(12, out.value)
        assertEquals(PageForm2.DI_JIE, out.form)
        assertEquals(PageNumMark2.PLAIN, out.mark)
        assertNull(out.total)
    }

    /** 正例：- N - 形态。 */
    @Test
    fun dashed() {
        val out = PageNumCore2.recognize("- 7 -")
        assertEquals(7, out.value)
        assertEquals(PageForm2.DASHED, out.form)
        assertEquals(PageNumMark2.PLAIN, out.mark)
    }

    /** 正例：N/M 分数形态，分母入 total。 */
    @Test
    fun fraction() {
        val out = PageNumCore2.recognize("3/40")
        assertEquals(3, out.value)
        assertEquals(40, out.total)
        assertEquals(PageForm2.FRACTION, out.form)
        assertEquals(PageNumMark2.PLAIN, out.mark)
    }

    /** 正例：罗马页码 XII → 12。 */
    @Test
    fun roman() {
        val out = PageNumCore2.recognize("XII")
        assertEquals(12, out.value)
        assertEquals(PageForm2.ROMAN, out.form)
        assertEquals(PageNumMark2.PLAIN, out.mark)
    }

    /** 正例：中文数字页 十二 → 12。 */
    @Test
    fun han() {
        val out = PageNumCore2.recognize("十二")
        assertEquals(12, out.value)
        assertEquals(PageForm2.HAN, out.form)
        assertEquals(PageNumMark2.PLAIN, out.mark)
    }

    /** 正例：连续序列 1,2,3 无跳号、无回落、无重复。 */
    @Test
    fun consecutiveSequence() {
        val block = PageNumCore2.splitBlock(listOf("- 1 -", "- 2 -", "- 3 -"))
        assertEquals(3, block.entries.size)
        assertEquals(0, block.skips.size)
        assertEquals(0, block.drops.size)
        assertEquals(0, block.repeatCount)
    }

    /** 推定：首尾空白剥除后接受，标 ASSUMED。 */
    @Test
    fun assumedWhitespace() {
        val out = PageNumCore2.recognize("  第9页  ")
        assertEquals(9, out.value)
        assertEquals(PageNumMark2.ASSUMED, out.mark)
    }

    /** 推定：罗马小写按不区分大小写接受，标 ASSUMED。 */
    @Test
    fun assumedLowerRoman() {
        val out = PageNumCore2.recognize("xii")
        assertEquals(12, out.value)
        assertEquals(PageNumMark2.ASSUMED, out.mark)
    }

    /** 序列：1 → 3 → 5 两次向上跳号，跳号留痕 from/to 精确对账。 */
    @Test
    fun skipSequence() {
        val block = PageNumCore2.splitBlock(listOf("- 1 -", "- 3 -", "- 5 -"))
        assertEquals(2, block.skips.size)
        assertEquals(1, block.skips[0].from)
        assertEquals(3, block.skips[0].to)
        assertEquals(2, block.skips[0].atLine)
    }

    /** 序列：同值 2,2 记重复一次。 */
    @Test
    fun repeatSequence() {
        val block = PageNumCore2.splitBlock(listOf("- 2 -", "- 2 -"))
        assertEquals(1, block.repeatCount)
        assertEquals(0, block.skips.size)
    }

    /** 剥离：页码行从正文分出，行号精确对账。 */
    @Test
    fun stripHeaderFooter() {
        val block = PageNumCore2.splitBlock(listOf("正文一段", "- 5 -", "正文二段", "第6页"))
        assertEquals(2, block.body.size)
        assertEquals("正文一段", block.body[0])
        assertEquals(2, block.pageLines.size)
        assertEquals(2, block.pageLines[0].line)
        assertEquals(4, block.pageLines[1].line)
    }

    /** 非法：分数分子大于分母，判 BAD_PAIR，value 为 null。 */
    @Test
    fun fractionBadPair() {
        val out = PageNumCore2.recognize("5/4")
        assertNull(out.value)
        assertEquals(PageNumMark2.INVALID, out.mark)
        assertEquals(PageIssueKind2.BAD_PAIR, out.issue?.kind)
    }

    /** 非法：空行判 EMPTY。 */
    @Test
    fun emptyLine() {
        val out = PageNumCore2.recognize("")
        assertNull(out.value)
        assertEquals(PageIssueKind2.EMPTY, out.issue?.kind)
    }

    /** 非法：乱码行五种形态均不匹配，判 NOT_PAGE_LINE。 */
    @Test
    fun garbageLine() {
        val out = PageNumCore2.recognize("abc")
        assertNull(out.value)
        assertEquals(PageIssueKind2.NOT_PAGE_LINE, out.issue?.kind)
    }

    /** 序列：3 → 2 向下回落记一笔；统计画像分项对账，Empty 基线归零。 */
    @Test
    fun dropSequenceAndStats() {
        val block = PageNumCore2.splitBlock(listOf("- 3 -", "- 2 -"))
        assertEquals(1, block.drops.size)
        assertEquals(3, block.drops[0].from)
        assertEquals(2, block.drops[0].to)
        assertEquals(2, block.drops[0].atLine)

        val recorder = PageNumStats2Recorder()
        recorder.recordBlock(block)
        val s = recorder.snapshot()
        assertEquals(1, s.documents)
        assertEquals(2, s.recognized)
        assertEquals(1, s.dropCount)
        assertEquals(0, s.skipCount)
        assertEquals(0, PageNumStats2.Empty.recognized)
        assertEquals(0, PageNumStats2.Empty.invalidCount)
    }
}
