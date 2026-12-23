package io.legado.app.core.typescale.rem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号派生度量层单测（纯 JVM，只用 org.junit）。
 * 覆盖：行高 / 段距 / 首行缩进等比派生与比例钳制、整数取整误差分摊守恒。
 * 浮点比较带 1e-6f 容差；派生量单位与字号一致，无 px/sp 换算。
 */
class RemTypescaleTest {

    // —— RemLineHeight 行高 ——

    @Test
    fun `line height derives at default ratio`() {
        assertEquals(24f, RemLineHeight.derive(16f), 1e-6f) // 16 * 1.5
    }

    @Test
    fun `line height ratio clamped below minimum`() {
        assertEquals(16f, RemLineHeight.derive(16f, 0.8f), 1e-6f) // 钳到 1.0
    }

    @Test
    fun `line height ratio clamped above maximum`() {
        assertEquals(48f, RemLineHeight.derive(16f, 4f), 1e-6f) // 钳到 3.0
    }

    @Test
    fun `line height zero on illegal font size`() {
        assertEquals(0f, RemLineHeight.derive(0f), 1e-6f)
        assertEquals(0f, RemLineHeight.derive(-4f), 1e-6f)
    }

    // —— RemGap 段距 ——

    @Test
    fun `gap by font size default half em`() {
        assertEquals(8f, RemGap.byFontSize(16f), 1e-6f) // 16 * 0.5
    }

    @Test
    fun `gap ratio clamped to zero lower bound`() {
        assertEquals(0f, RemGap.byFontSize(16f, -1f), 1e-6f)
    }

    @Test
    fun `gap by line height multiple`() {
        assertEquals(24f, RemGap.byLine(24f, 1), 1e-6f)
        assertEquals(48f, RemGap.byLine(24f, 2), 1e-6f)
    }

    @Test
    fun `gap zero on illegal line height`() {
        assertEquals(0f, RemGap.byLine(0f, 2), 1e-6f)
    }

    // —— RemIndent 首行缩进 ——

    @Test
    fun `indent defaults to two chars`() {
        assertEquals(32f, RemIndent.derive(16f), 1e-6f)
    }

    @Test
    fun `indent chars clamped at upper bound`() {
        assertEquals(64f, RemIndent.derive(16f, 9), 1e-6f) // 钳到 4 字
    }

    @Test
    fun `indent charsOf reverse maps pixels to chars`() {
        assertEquals(2, RemIndent.charsOf(32f, 16f))
        assertEquals(0, RemIndent.charsOf(0f, 16f))
    }

    // —— RemRound 误差分摊 ——

    @Test
    fun `allocate splits total with conserved remainder`() {
        val parts = RemRound.allocate(7, 3)
        assertEquals(listOf(3, 2, 2), parts)
        assertEquals(7, parts.sum())
    }

    @Test
    fun `allocate empty on non positive parts`() {
        assertTrue(RemRound.allocate(7, 0).isEmpty())
    }

    @Test
    fun `proportional split keeps total conserved`() {
        val out = RemRound.roundProportional(listOf(1f, 1f, 1f), 10)
        assertEquals(3, out.size)
        assertEquals(10, out.sum())
    }

    @Test
    fun `proportional split follows larger share`() {
        val out = RemRound.roundProportional(listOf(3f, 1f), 10)
        assertEquals(10, out.sum())
        assertTrue(out[0] > out[1])
    }

    @Test
    fun `proportional split zero shares yields zeros`() {
        val out = RemRound.roundProportional(listOf(0f, 0f), 10)
        assertEquals(listOf(0, 0), out)
    }

    @Test
    fun `single rounds non negative`() {
        assertEquals(3, RemRound.single(2.6f))
        assertEquals(0, RemRound.single(-1.2f))
    }
}
