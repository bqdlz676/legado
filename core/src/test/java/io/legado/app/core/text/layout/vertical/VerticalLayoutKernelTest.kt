package io.legado.app.core.text.layout.vertical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排几何内核单测：满行换列、列号方向、半字距、句读居中、引号两档、注音越界缩排、
 * 锚点桥接互逆、空串兜底、统计一致。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class VerticalLayoutKernelTest {

    /** 夹具：字高 20 格，每列 5 字，列宽等于字高。 */
    private fun metrics(capacity: Int = 5): VerticalMetrics =
        VerticalMetrics.of(charHeight = 20f, columnCapacity = capacity)

    /** ① 满行换列：字数超过单列容量后，后续字落到 column 1、column 2。 */
    @Test
    fun `full column wraps to next column`() {
        val text = "一二三四五六七八九十一二" // 12 字
        val result = VerticalLayout.layout(text, metrics())

        assertEquals(12, result.chars.size)
        assertEquals(0, result.chars[0].point.column)
        assertEquals(1, result.chars[5].point.column)
        assertEquals(2, result.chars[10].point.column)
    }

    /** ② 列号自右向左递增：列号序列单调不减，首个换列位置恰在容量边界。 */
    @Test
    fun `column number increases right to left`() {
        val text = "一二三四五六七八九十" // 10 字，capacity 5
        val result = VerticalLayout.layout(text, metrics())
        val columns = result.chars.map { it.point.column }

        assertEquals(0, columns.first())
        assertTrue(columns == columns.sorted())
        assertEquals(0, columns[4])
        assertEquals(1, columns[5])
    }

    /** ③ 半字距生效：默认字距为半字高，纵向步距等于字高加半字高。 */
    @Test
    fun `default char gap is half char height`() {
        val m = metrics()
        assertEquals(10f, m.charGap, 1e-6f)
        assertEquals(30f, m.rowPitch, 1e-6f)
        assertEquals(30f, m.columnPitch, 1e-6f)
    }

    /** ④ 句读居中：句读字符落在格内居中档位，且被识别为标点。 */
    @Test
    fun `sentence punctuation centers in glyph box`() {
        val result = VerticalLayout.layout("你，好。、？", metrics())
        val byIndex = result.chars.associateBy { it.char }

        for (punct in listOf('，', '。', '、', '？')) {
            val placed = byIndex.getValue(punct)
            assertEquals(VerticalLayout.GlyphSlot.CENTER, placed.slot)
            assertTrue(placed.isPunctuation)
        }
    }

    /** ⑤ 引号右上两档：开引号居右上档，闭引号居右下档。 */
    @Test
    fun `quotes split into raised and lowered slots`() {
        val result = VerticalLayout.layout("「『」』", metrics())
        val byChar = result.chars.associateBy { it.char }

        assertEquals(VerticalLayout.GlyphSlot.RAISED, byChar.getValue('「').slot)
        assertEquals(VerticalLayout.GlyphSlot.RAISED, byChar.getValue('『').slot)
        assertEquals(VerticalLayout.GlyphSlot.LOWERED, byChar.getValue('」').slot)
        assertEquals(VerticalLayout.GlyphSlot.LOWERED, byChar.getValue('』').slot)
    }

    /** ⑥ 注音不越线：半宽在半列宽以内时不缩排，保持原宽落位。 */
    @Test
    fun `ruby within column midline stays unclipped`() {
        val layout = VerticalLayout.layout("天地玄黄", metrics())
        val marks = listOf(RubyPlacement.RubyMark(charIndex = 0, text = "tiān", width = 12f))
        val placed = RubyPlacement.place(marks, layout)

        assertEquals(1, placed.slots.size)
        val slot = placed.slots.first()
        assertFalse(slot.clipped)
        assertEquals(12f, slot.width, 1e-6f)
        assertTrue(slot.width / 2f <= layout.metrics.columnWidth / 2f)
    }

    /** ⑦ 越界标 clipped 并缩排：超出半列宽先压到 0.6 倍再排，留缩排标记。 */
    @Test
    fun `ruby overflow marks clipped and shrinks to ratio`() {
        val layout = VerticalLayout.layout("天地玄黄", metrics())
        val marks = listOf(RubyPlacement.RubyMark(charIndex = 1, text = "dì", width = 30f))
        val placed = RubyPlacement.place(marks, layout)

        val slot = placed.slots.first()
        assertTrue(slot.clipped)
        assertEquals(30f * RubyPlacement.CLIP_RATIO, slot.width, 1e-6f)
        assertTrue(slot.width / 2f <= layout.metrics.columnWidth / 2f)
    }

    /** ⑧ 桥接双向互逆含端点：首字、中间字、末字 locate 后 charIndexOf 回到原值。 */
    @Test
    fun `bridge round trips at endpoints and middle`() {
        val capacity = 5
        val text = "一二三四五六七八九十一二" // 12 字
        VerticalLayout.layout(text, metrics(capacity))

        for (index in listOf(0, 3, 7, 11)) {
            val located = VerticalAnchorBridge.locate(index, capacity)
            assertEquals(index, VerticalAnchorBridge.charIndexOf(located.column, located.row, capacity))
            val point = VerticalAnchorBridge.pointOf(index, metrics(capacity))
            assertEquals(located.column, point.column)
            assertEquals(index, point.charIndex)
        }
    }

    /** ⑨ 空串不抛：布局为空、统计全零、空注音列表直返，均不抛异常。 */
    @Test
    fun `empty text does not throw`() {
        val result = VerticalLayout.layout("", metrics())
        assertTrue(result.chars.isEmpty())

        val stats = VerticalStats.summarize(result, emptyList())
        assertEquals(0, stats.columnCount)
        assertEquals(0, stats.totalChars)
        assertEquals(0, stats.rubyClippedCount)
        assertTrue(stats.perColumnCharCount.isEmpty())

        val ruby = RubyPlacement.place(emptyList(), result)
        assertTrue(ruby.slots.isEmpty())
        assertTrue(ruby.orphanIndices.isEmpty())
    }

    /** ⑩ 统计一致：各列字数之和等于总字数，列数与实际落位一致。 */
    @Test
    fun `stats per column sums to total chars`() {
        val text = "一二三四五六七八九十一二" // 12 字，capacity 5 → [5,5,2]
        val layout = VerticalLayout.layout(text, metrics())
        val stats = VerticalStats.summarize(layout, emptyList())

        assertEquals(3, stats.columnCount)
        assertEquals(listOf(5, 5, 2), stats.perColumnCharCount)
        assertEquals(stats.totalChars, stats.totalPerColumn)
        assertEquals(12, stats.totalChars)
    }

    /** ⑪ 注音锚点缺失：找不到落点的注音进 orphan 清单，不静默丢条目、不崩。 */
    @Test
    fun `ruby with missing anchor lands in orphans`() {
        val layout = VerticalLayout.layout("天地玄黄", metrics())
        val marks = listOf(RubyPlacement.RubyMark(charIndex = 99, text = "x", width = 8f))
        val placed = RubyPlacement.place(marks, layout)

        assertTrue(placed.slots.isEmpty())
        assertEquals(listOf(99), placed.orphanIndices)
    }

    /** ⑫ 非法规格兜底：容量非正时不崩，全部落单列并留 warning，不丢字。 */
    @Test
    fun `invalid metrics degrade without throwing`() {
        val bad = VerticalMetrics.of(charHeight = 20f, columnCapacity = 0)
        val result = VerticalLayout.layout("山水", bad)

        assertEquals(2, result.chars.size)
        assertTrue(result.chars.all { it.point.column == 0 })
        assertTrue(result.warnings.isNotEmpty())
    }
}
