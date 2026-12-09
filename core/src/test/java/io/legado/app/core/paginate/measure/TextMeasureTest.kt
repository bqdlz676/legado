package io.legado.app.core.paginate.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextMeasure] 测量器单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：正常态按可用宽贪心折行；空文本、非法度量、宽度过窄三类边界显式分流；
 * 代理对、零宽、制表符、全角标点四类字符逐类覆盖；长串极端值与重复调用确定性逐条断言。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class TextMeasureTest {

    /** 夹具度量：字号 16、行高 24、可用宽 320、可用高 480、字距 0。 */
    private fun metrics(
        fontSize: Double = 16.0,
        lineHeight: Double = 24.0,
        availWidth: Double = 320.0,
        availHeight: Double = 480.0,
        letterSpacing: Double = 0.0,
    ) = FontMetrics(fontSize, lineHeight, availWidth, availHeight, letterSpacing)

    /** 夹具快捷发起测量。 */
    private fun measure(block: String, m: FontMetrics = metrics(), atMs: Long = 7_000) =
        TextMeasure.measure(block, m, atMs)

    @Test
    fun `正常态按可用宽贪心折行`() {
        // 红点：折行宽度算错，或整字推进宽未取一个字号。
        // 整字宽 16，可用宽 64：每行 4 字，10 字折 3 行（4+4+2）。
        val result = measure("一二三四五六七八九十", metrics(availWidth = 64.0))
        assertTrue(result is MeasureResult.Measured)
        val measured = result as MeasureResult.Measured
        assertEquals(3, measured.lineCount)
        assertEquals(72.0, measured.pixelHeight, 1e-9)
        assertEquals(listOf(64.0, 64.0, 32.0), measured.lineWidths)
        assertTrue(measured.fitsHeight)
        assertEquals(7_000, measured.atMs)
    }

    @Test
    fun `空文本分流 TextEmpty`() {
        // 红点：空串造出零尺寸块，上层拿到空白占位。
        val result = measure("")
        assertTrue(result is MeasureResult.TextEmpty)
        assertTrue((result as MeasureResult.TextEmpty).reason.isNotBlank())
    }

    @Test
    fun `全空白文本分流 TextEmpty`() {
        // 红点：纯空格被当成可排字符，占出整行宽度。
        val result = measure("  　")
        assertTrue(result is MeasureResult.TextEmpty)
        assertTrue((result as MeasureResult.TextEmpty).reason.isNotBlank())
    }

    @Test
    fun `字号为零分流 MetricsInvalid`() {
        // 红点：零字号未拦截，推进宽全部塌成 0。
        val result = measure("一", metrics(fontSize = 0.0))
        assertTrue(result is MeasureResult.MetricsInvalid)
        assertTrue((result as MeasureResult.MetricsInvalid).reason.isNotBlank())
    }

    @Test
    fun `负行高与负可用高分流 MetricsInvalid`() {
        // 红点：负行高 / 负可用高未拦截，占高比较口径崩坏。
        assertTrue(measure("一", metrics(lineHeight = -24.0)) is MeasureResult.MetricsInvalid)
        assertTrue(measure("一", metrics(availHeight = -480.0)) is MeasureResult.MetricsInvalid)
    }

    @Test
    fun `负字距分流 MetricsInvalid`() {
        // 红点：负字距未拦截，字符推进宽被压成负值。
        val result = measure("一", metrics(letterSpacing = -1.0))
        assertTrue(result is MeasureResult.MetricsInvalid)
        assertTrue((result as MeasureResult.MetricsInvalid).reason.isNotBlank())
    }

    @Test
    fun `宽度过窄分流 WidthTooNarrow`() {
        // 红点：窄宽未拦截，半角字推进宽超出可用宽仍排进单行。
        val result = measure("a", metrics(availWidth = 1.0))
        assertTrue(result is MeasureResult.WidthTooNarrow)
        assertTrue((result as MeasureResult.WidthTooNarrow).reason.isNotBlank())
    }

    @Test
    fun `代理对整体按整字计量不拆半`() {
        // 红点：代理对被拆成两个 char 各算半角，emoji 推进宽少计一半。
        // 你(16) 好(16) 😀(16) 世(16) 界(16)，可用宽 40：每行 2 字，折 3 行。
        val result = measure("你好😀世界", metrics(availWidth = 40.0))
        val measured = result as MeasureResult.Measured
        assertEquals(3, measured.lineCount)
        assertEquals(listOf(32.0, 32.0, 16.0), measured.lineWidths)
    }

    @Test
    fun `零宽字符不占推进宽`() {
        // 红点：零宽连接符 / 零宽空格被计入行宽，把正文挤折行。
        // 一(16) + ZWSP(0) + 二(16) = 32，可用宽 32：单行排下。
        val result = measure("一​二", metrics(availWidth = 32.0))
        val measured = result as MeasureResult.Measured
        assertEquals(1, measured.lineCount)
        assertEquals(32.0, measured.lineWidths.first(), 1e-9)
    }

    @Test
    fun `制表符按固定步宽推进`() {
        // 红点：制表符被当成零宽或单空格，步长口径错误。
        // 一(16) + 制表(32) = 48 居第一行，二(16) 居第二行；可用宽 48。
        val result = measure("一\t二", metrics(availWidth = 48.0))
        val measured = result as MeasureResult.Measured
        assertEquals(2, measured.lineCount)
        assertEquals(listOf(48.0, 16.0), measured.lineWidths)
    }

    @Test
    fun `全角标点按整字宽计量`() {
        // 红点：全角逗号被当半角标点，行宽少计半个字号。
        // 你 好 ， 世 界 各 16，可用宽 32：每行 2 字，折 3 行。
        val result = measure("你好，世界", metrics(availWidth = 32.0))
        val measured = result as MeasureResult.Measured
        assertEquals(3, measured.lineCount)
        assertEquals(listOf(32.0, 32.0, 16.0), measured.lineWidths)
    }

    @Test
    fun `极端长串折行行数与宽度自洽`() {
        // 红点：长串折行累积误差，末行宽度越界或行数错位。
        // 500 个半角 a，半角宽 8，可用宽 80：每行 10 个，恰 50 行。
        val result = measure("a".repeat(500), metrics(availWidth = 80.0))
        val measured = result as MeasureResult.Measured
        assertEquals(50, measured.lineCount)
        measured.lineWidths.forEach { assertTrue(it <= 80.0 + 1e-9) }
        assertEquals(400.0, measured.pixelHeight, 1e-9)
    }

    @Test
    fun `同输入两次测量结果逐字一致`() {
        // 红点：折行遍历含不确定顺序或浮动累加，两次输出不等。
        val first = measure("一二三四五六七八九十", metrics(availWidth = 64.0))
        val second = measure("一二三四五六七八九十", metrics(availWidth = 64.0))
        assertEquals(first, second)
    }
}
