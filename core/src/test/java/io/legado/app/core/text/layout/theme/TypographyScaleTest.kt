package io.legado.app.core.text.layout.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号阶内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：六级按模数递增、越界钳端点并标 clamped、行高随字号线性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TypographyScaleTest {

    /** 夹具：正文 18sp，模数 1.2。 */
    private val scale = TypographyScale(baseSize = 18f, modulus = 1.2f)

    @Test
    fun `六级字号按模数严格递增`() {
        val sizes = scale.all().map { it.fontSize }
        assertEquals(6, sizes.size)
        for (i in 1 until sizes.size) {
            assertTrue("第 $i 级应大于前一级", sizes[i] > sizes[i - 1])
        }
        // 正文 offset 0：字号即基准字号
        assertEquals(18f, scale.fontSize(TypeScaleLevel.BODY), 1e-4f)
        // 相邻级倍率恒等于模数（小标 / 正文）
        val subhead = scale.fontSize(TypeScaleLevel.SUBHEAD)
        val body = scale.fontSize(TypeScaleLevel.BODY)
        assertEquals(1.2f, subhead / body, 1e-4f)
    }

    @Test
    fun `越界序号钳到端点并标 clamped`() {
        val low = scale.step(-1)
        assertTrue(low.clamped)
        assertEquals(TypeScaleLevel.NOTE, low.level)

        val high = scale.step(TypeScaleLevel.ORDERED.size + 7)
        assertTrue(high.clamped)
        assertEquals(TypeScaleLevel.HEAD, high.level)

        val first = scale.step(0)
        val last = scale.step(TypeScaleLevel.ORDERED.size - 1)
        assertFalse(first.clamped)
        assertFalse(last.clamped)
    }

    @Test
    fun `行高随字号线性同比`() {
        val body = scale.step(TypeScaleLevel.BODY.ordinal)
        assertEquals(body.fontSize * scale.lineRatio, body.lineHeight, 1e-4f)

        // 基准字号翻倍，行高同倍率翻倍（倍率不变时线性）
        val doubled = TypographyScale(baseSize = 36f, modulus = 1.2f)
        val bodyDoubled = doubled.step(TypeScaleLevel.BODY.ordinal)
        assertEquals(bodyDoubled.fontSize / body.fontSize, bodyDoubled.lineHeight / body.lineHeight, 1e-4f)
    }

    @Test
    fun `级行高倍率可覆盖`() {
        val custom = TypographyScale(
            baseSize = 18f,
            modulus = 1.2f,
            ratioOverrides = mapOf(TypeScaleLevel.NOTE to 1.4f),
        )
        assertEquals(1.4f, custom.ratioFor(TypeScaleLevel.NOTE), 1e-4f)
        assertEquals(TypographyScale.DEFAULT_LINE_RATIO, custom.ratioFor(TypeScaleLevel.BODY), 1e-4f)
    }
}
