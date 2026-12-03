package io.legado.app.core.text.layout.dropcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文让宽单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④受影响行可排宽；⑤起始左偏移；⑥行尾不足最小宽标 skipped；
 * ⑦多余行不让宽；⑪sinkLines=1 时仅首行受影响。
 * 夹具字号 20、行高 20、下沉 3 行、占 1 列，盒 (0,0) 宽 20 高 60，满行宽 100。
 */
class RunAroundTest {

    private val spec = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)
    private val box = DropBox.of(spec, topY = 0f, lineHeightPx = 20f)

    private fun lines(vararg ys: Float, fullWidth: Float = 100f): List<AroundLine> =
        ys.mapIndexed { index, y -> AroundLine(ordinal = index, topY = y, fullWidth = fullWidth) }

    @Test
    fun `受影响行可排宽为满行宽减盒宽`() {
        // 改坏：可排宽漏减盒宽，或盒外行误压窄，即红。
        val result = RunAround.narrow(lines(0f, 20f, 40f, 60f), box, lineHeightPx = 20f)

        assertEquals(80f, result[0].usableWidth, 0.001f)
        assertEquals(80f, result[1].usableWidth, 0.001f)
        assertEquals(80f, result[2].usableWidth, 0.001f)
        assertEquals(100f, result[3].usableWidth, 0.001f)
    }

    @Test
    fun `让宽行起始左偏移贴盒右沿盒外行回零`() {
        val result = RunAround.narrow(lines(0f, 20f, 40f, 60f), box, lineHeightPx = 20f)

        assertEquals(20f, result[0].startX, 0.001f)
        assertEquals(20f, result[1].startX, 0.001f)
        assertEquals(20f, result[2].startX, 0.001f)
        assertEquals(0f, result[3].startX, 0.001f)
    }

    @Test
    fun `行尾不足最小宽标 skipped 整行回满宽`() {
        // 改坏：窄行硬排导致半字宽行，或 skipped 漏标，即红。
        val result = RunAround.narrow(
            lines(0f, 20f, 40f),
            box,
            lineHeightPx = 20f,
            minUsableWidth = 80.5f,
        )

        assertTrue(result[0].skipped)
        assertFalse(result[0].narrowed)
        assertEquals(0f, result[0].startX, 0.001f)
        assertEquals(100f, result[0].usableWidth, 0.001f)
    }

    @Test
    fun `超出盒高覆盖行数的多余行不让宽`() {
        // 盒高盖 3 行；第四行虽落纵向区间内，仍回满宽。
        val result = RunAround.narrow(lines(0f, 16f, 32f, 48f), box, lineHeightPx = 20f)

        assertTrue(result[0].narrowed)
        assertTrue(result[1].narrowed)
        assertTrue(result[2].narrowed)
        assertFalse(result[3].narrowed)
        assertEquals(100f, result[3].usableWidth, 0.001f)
    }

    @Test
    fun `sinkLines 为 1 时仅首行受影响`() {
        val oneLineSpec = DropSpec.of(bodySizePx = 20f, sinkLines = 1, columns = 1, lineHeightPx = 20f)
        val oneLineBox = DropBox.of(oneLineSpec, topY = 0f, lineHeightPx = 20f)

        val result = RunAround.narrow(lines(0f, 20f, 40f), oneLineBox, lineHeightPx = 20f)

        assertTrue(result[0].narrowed)
        assertFalse(result[1].narrowed)
        assertFalse(result[2].narrowed)
        assertEquals(100f, result[1].usableWidth, 0.001f)
        assertEquals(100f, result[2].usableWidth, 0.001f)
    }
}
