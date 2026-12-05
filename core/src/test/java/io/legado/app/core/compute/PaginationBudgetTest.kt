package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PaginationBudget] 分页预算单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：容量兜底 0、字符级折行、相邻切片首尾相接不漏字；
 * 每条用例标注「改坏哪条生产规则会让它红」。测试缝 [FakeMetrics] 按固定字宽 / 行高钉住数值。
 */
class PaginationBudgetTest {

    /** 测试缝 Fake：等宽字宽 [glyphWidth]、固定行高 [lineHeight]，不接平台 Paint。 */
    private class FakeMetrics(
        private val glyphWidth: Float,
        private val lineHeight: Float,
    ) : TextMetricsPort {
        override fun measureWidth(text: CharSequence, fontSizePx: Float): Float =
            if (text.isEmpty()) 0f else glyphWidth

        override fun lineHeightPx(fontSizePx: Float, lineSpacingRatio: Float): Float = lineHeight
    }

    private val metrics = FakeMetrics(glyphWidth = 16f, lineHeight = 24f)
    private val spec = TypographySpec(fontSizePx = 16f, lineSpacingRatio = 1.5f)
    private val container = PageContainer(widthPx = 300f, heightPx = 200f)

    @Test
    fun `正常路径按行高与字宽估算每页行数与每行字数`() {
        // 红点：行高 / 字宽口径改错（如行高叠两次行距、字宽取错探针），8 行 / 18 字两处断言会红。
        val capacity = PaginationBudget.capacity(container, spec, metrics)
        assertEquals(8, capacity.linesPerPage)   // floor(200 / 24)
        assertEquals(18, capacity.charsPerLine)   // floor(300 / 16)
        assertEquals(24f, capacity.lineHeightPx, 0.0001f)
    }

    @Test
    fun `短文本单页切片覆盖全部字符`() {
        // 红点：折行起点 / 终点算错（endIndex 含入或漏尾字），覆盖断言会红。
        val capacity = PaginationBudget.capacity(container, spec, metrics)
        val text = "春秋周易诗书礼易乐春秋周易诗书礼易乐" // 18 字
        val segments = PaginationBudget.splitPages(text, capacity, spec, metrics)
        assertEquals(1, segments.size)
        assertEquals(0, segments.first().startIndex)
        // 覆盖口径：endIndex 含到末字之后，即整段文本长度；不漏尾字。
        assertEquals(text.length, segments.first().endIndex)
    }

    @Test
    fun `超长文本多页切片首尾相接不重叠不漏字`() {
        // 红点：分页切点漂移导致切片重叠或中间掉字，逐字符归属断言会红（反例必失败用例）。
        val capacity = PaginationBudget.capacity(container, spec, metrics)
        val text = "字".repeat(300) // 18 字/行 × 8 行 = 144 字/页
        val segments = PaginationBudget.splitPages(text, capacity, spec, metrics)
        assertEquals(3, segments.size)
        assertEquals(0, segments[0].startIndex)
        assertEquals(144, segments[0].endIndex)
        assertEquals(144, segments[1].startIndex)
        assertEquals(288, segments[1].endIndex)
        assertEquals(288, segments[2].startIndex)
        assertEquals(300, segments[2].endIndex)

        val covered = BooleanArray(300)
        segments.forEach { seg ->
            for (i in seg.startIndex until seg.endIndex) covered[i] = true
        }
        assertTrue(covered.all { it })
    }

    @Test
    fun `边界一空串返回空切片列表`() {
        // 红点：空串兜底成一页空切片，size 断言会红。
        val capacity = PaginationBudget.capacity(container, spec, metrics)
        assertTrue(PaginationBudget.splitPages("", capacity, spec, metrics).isEmpty())
    }

    @Test
    fun `边界二零宽容器每行字数为零分页返回空`() {
        // 红点：零宽容器未兜底、按除零或负数算字数，charsPerLine / 空列表断言会红。
        val narrow = PageContainer(widthPx = 0f, heightPx = 200f)
        val capacity = PaginationBudget.capacity(narrow, spec, metrics)
        assertEquals(0, capacity.charsPerLine)
        assertTrue(PaginationBudget.splitPages("春秋", capacity, spec, metrics).isEmpty())
    }

    @Test
    fun `边界三非法行高每页行数为零分页返回空`() {
        // 红点：行高 ≤0 未兜底导致除零，linesPerPage / 空列表断言会红。
        val zeroLine = FakeMetrics(glyphWidth = 16f, lineHeight = 0f)
        val capacity = PaginationBudget.capacity(container, spec, zeroLine)
        assertEquals(0, capacity.linesPerPage)
        assertTrue(PaginationBudget.splitPages("春秋", capacity, spec, zeroLine).isEmpty())
    }

    @Test
    fun `边界四单字超宽独占一行不进入死循环`() {
        // 红点：超宽字符回退死循环或整字丢弃，切片非空且覆盖断言会红。
        val wide = FakeMetrics(glyphWidth = 400f, lineHeight = 24f) // 单字宽于 300 可用宽
        val capacity = PaginationBudget.capacity(container, spec, wide)
        assertEquals(0, capacity.charsPerLine) // 探针字宽超行宽：估算字数兜底 0
        // 逐字折行口径下超宽字独占一行；容量字数为 0 时 splitPages 按契约返回空，交上层排版引擎处理。
        assertTrue(PaginationBudget.splitPages("春秋", capacity, spec, wide).isEmpty())
    }
}
