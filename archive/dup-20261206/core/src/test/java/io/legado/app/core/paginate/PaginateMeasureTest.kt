package io.legado.app.core.paginate

import io.legado.app.core.paginate.measure.LineCollector
import io.legado.app.core.paginate.measure.MeasureStats
import io.legado.app.core.paginate.measure.MonoMetrics
import io.legado.app.core.paginate.measure.TextMeasure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * measure 包单测：宽度累加、代理对口径、fitsIn 边界、贪心断行、标点避头 / 避尾、
 * 空串兜底与计数 monoid。纯 JVM，只用 org.junit。
 *
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class PaginateMeasureTest {

    /** 等宽夹具：单字宽 10px，行高 20px，便于逐字推算。 */
    private val metrics = MonoMetrics(charWidth = 10f, lineHeightPx = 20f)
    private val measure = TextMeasure(metrics)

    @Test
    fun `宽度逐字累加与字宽一致`() {
        // 红点：累加漏字 / 多字，或未走注入度量，宽度断言会红。
        assertEquals(30f, measure.widthOf("甲乙丙"), 0.001f)
    }

    @Test
    fun `代理对按两个 code unit 计宽`() {
        // 红点：代理对被当成单字计宽（10px）或漏计，宽度断言会红。
        val emoji = "😀" // U+1F600，UTF-16 占两个 Char
        assertEquals(2, emoji.length)
        assertEquals(20f, measure.widthOf(emoji), 0.001f)
    }

    @Test
    fun `空串宽度为零`() {
        // 红点：空串走度量累加出非零值，宽度断言会红。
        assertEquals(0f, measure.widthOf(""), 0.001f)
    }

    @Test
    fun `fitsIn 放得下返回真`() {
        // 红点：宽度比较方向反了，边界内文本被判放不下，断言会红。
        assertTrue(measure.fitsIn("甲乙", 20f))
    }

    @Test
    fun `fitsIn 超宽返回假`() {
        // 红点：超宽文本被判放下，断言会红。
        assertFalse(measure.fitsIn("甲乙丙", 20f))
    }

    @Test
    fun `fitsIn 恰好相等视为放下`() {
        // 红点：边界相等被当成超宽，断言会红。
        assertTrue(measure.fitsIn("甲乙", 20f))
    }

    @Test
    fun `贪心断行每行放满容量`() {
        // 红点：断行提前（未放满即断）或延后（超宽不断），行表断言会红。
        val collector = LineCollector(metrics, maxWidth = 25f)
        val lines = collector.feed("甲乙丙丁")
        assertEquals(listOf("甲乙", "丙丁"), lines)
    }

    @Test
    fun `避头标点回挂上一行行尾`() {
        // 红点：句读闭标点被推到次行行首，第一行末字符 / 行表断言会红。
        val collector = LineCollector(metrics, maxWidth = 20f)
        val lines = collector.feed("甲乙。丙")
        assertEquals(listOf("甲乙。", "丙"), lines)
    }

    @Test
    fun `避尾开标点随次字符移到次行行首`() {
        // 红点：开括号留在上行行尾，次行首字符断言会红。
        val collector = LineCollector(metrics, maxWidth = 20f)
        val lines = collector.feed("甲「乙丙")
        assertEquals(listOf("甲", "「乙", "丙"), lines)
    }

    @Test
    fun `空串喂入不出空行`() {
        // 红点：空串造出空字符串行，行表断言会红。
        val collector = LineCollector(metrics, maxWidth = 20f)
        assertTrue(collector.feed("").isEmpty())
    }

    @Test
    fun `多次 feed 续接当前未完成行`() {
        // 红点：第二次 feed 另起一行而非续接，行表断言会红。
        val collector = LineCollector(metrics, maxWidth = 30f)
        collector.feed("甲乙")
        val lines = collector.feed("丙丁")
        assertEquals(listOf("甲乙丙", "丁"), lines)
    }

    @Test
    fun `单字超宽强制独占一行不死循环`() {
        // 红点：超宽单字被丢弃 / 反复挪位，行表或用例超时会红。
        val collector = LineCollector(metrics, maxWidth = 5f)
        val lines = collector.feed("甲乙")
        assertEquals(listOf("甲", "乙"), lines)
    }

    @Test
    fun `计数 bump 累加出快照`() {
        // 红点：bump 就地改原值或增量漏加，快照断言会红。
        val stats = MeasureStats().bump(chars = 3, lines = 2, wraps = 1)
        assertEquals(MeasureStats(chars = 3, lines = 2, wraps = 1), stats)
    }

    @Test
    fun `计数 merge 满足结合律`() {
        // 红点：合并顺序影响结果（非结合），两侧快照不等，相等断言会红。
        val a = MeasureStats(chars = 1, lines = 2, wraps = 1)
        val b = MeasureStats(chars = 3, lines = 1, wraps = 0)
        val c = MeasureStats(chars = 2, lines = 4, wraps = 2)
        assertEquals((a.merge(b)).merge(c), a.merge(b.merge(c)))
    }

    @Test
    fun `全零快照是 merge 单位元`() {
        // 红点：zero merge x 不等于 x，单位元断言会红。
        val x = MeasureStats(chars = 5, lines = 3, wraps = 2)
        assertEquals(x, MeasureStats().merge(x))
    }
}
