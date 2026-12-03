package io.legado.app.core.text.layout.dropcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下沉规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①capSize 随行数与行高；②sinkLines / columns 越界钳制标 clamped。
 * 夹具正文字号 20、行高 20。
 */
class DropSpecTest {

    @Test
    fun `capSize 随行数与行高联动估算`() {
        // 改坏：capSize 只认字号或只认行数，即红。
        val threeLines = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)
        assertEquals(60f, threeLines.capSizePx, 0.001f)

        val twoLines = DropSpec.of(bodySizePx = 20f, sinkLines = 2, columns = 1, lineHeightPx = 20f)
        assertEquals(40f, twoLines.capSizePx, 0.001f)

        val tallerLeading = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 24f)
        assertEquals(72f, tallerLeading.capSizePx, 0.001f)
    }

    @Test
    fun `sinkLines 与 columns 越下界钳到 1 并标 clamped`() {
        // 改坏：零 / 负值漏钳，或钳了不标 clamped，即红。
        val bad = DropSpec.of(bodySizePx = 20f, sinkLines = 0, columns = -2, lineHeightPx = 20f)
        assertEquals(1, bad.sinkLines)
        assertEquals(1, bad.columns)
        assertTrue(bad.clamped)

        val good = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)
        assertFalse(good.clamped)
    }
}
