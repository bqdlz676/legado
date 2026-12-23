package io.legado.app.ui2.typo.metric

import org.junit.Assert.assertEquals
import org.junit.Test

class IndentRuleTest {

    private val base = 2f

    @Test
    fun `empty string returns zero`() {
        assertEquals(0f, firstLineIndent("", base), 1e-4f)
    }

    @Test
    fun `blank whitespace returns zero`() {
        assertEquals(0f, firstLineIndent("   \t ", base), 1e-4f)
    }

    @Test
    fun `body paragraph returns base`() {
        assertEquals(base, firstLineIndent("夜饮东坡醒复醉，归来仿佛三更。", base), 1e-4f)
    }

    @Test
    fun `body ending with period returns base`() {
        assertEquals(base, firstLineIndent("敲门都不应，倚杖听江声。", base), 1e-4f)
    }

    @Test
    fun `short title without punctuation returns zero`() {
        assertEquals(0f, firstLineIndent("临江仙", base), 1e-4f)
    }

    @Test
    fun `long line is treated as body not title`() {
        val long = "这是一段特别特别长的正文内容用来超过标题字数限制所以不应当作标题来顶格处理"
        assertEquals(base, firstLineIndent(long, base), 1e-4f)
    }

    @Test
    fun `double quote dialogue returns zero`() {
        assertEquals(0f, firstLineIndent("“他笑了一声”", base), 1e-4f)
    }

    @Test
    fun `corner bracket dialogue returns zero`() {
        assertEquals(0f, firstLineIndent("「汝欲何之」", base), 1e-4f)
    }

    @Test
    fun `single quote dialogue returns zero`() {
        assertEquals(0f, firstLineIndent("‘子曰学而时习之’", base), 1e-4f)
    }

    @Test
    fun `straight quote dialogue returns zero`() {
        assertEquals(0f, firstLineIndent("\"她说来日方长\"", base), 1e-4f)
    }

    @Test
    fun `parenthesis opener returns zero`() {
        assertEquals(0f, firstLineIndent("（旁白）风起", base), 1e-4f)
    }

    @Test
    fun `base value is passed through unchanged`() {
        assertEquals(3.5f, firstLineIndent("一段正文内容。", 3.5f), 1e-4f)
    }

    @Test
    fun `long line with comma still indents as body`() {
        assertEquals(base, firstLineIndent("落霞与孤鹜齐飞，秋水共长天一色，渔舟唱晚。", base), 1e-4f)
    }

    @Test
    fun `dialogue wrapped in whitespace returns zero`() {
        assertEquals(0f, firstLineIndent(" 「席间不语」 ", base), 1e-4f)
    }
}
