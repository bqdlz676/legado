package io.legado.app.core.a11y

import io.legado.app.core.a11y.guard.ReadabilityGuard
import io.legado.app.core.a11y.guard.ReadabilityGuard.GuardResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadabilityGuard] 字号 / 行距 / 配色可读性守卫单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：WCAG 亮度对比、字号分流阈值、恰好等于阈值判达标；不达标出建议色；
 * 字号 / 行距非法落 Invalid；行距越界单独留痕。每条用例标注「改坏哪条规则会让它红」。
 */
class ReadabilityGuardTest {

    private fun ready(result: GuardResult): GuardResult.Ready = result as GuardResult.Ready

    private val black: Long = 0xFF000000L
    private val white: Long = 0xFFFFFFFFL

    @Test
    fun `白底黑字高对比达标`() {
        // 红点：黑白极值对比未判达标，或比值算错，本用例红。
        val verdict = ready(ReadabilityGuard.evaluate(textSizeSp = 16.0, lineSpacing = 1.4, foreground = black, background = white)).verdict
        assertTrue(verdict.passed)
        assertEquals(21.0, verdict.ratio, 1e-9)
        assertTrue(verdict.lineSpacingOk)
        assertTrue(verdict.fontSizeOk)
    }

    @Test
    fun `低对比前景返回替代色建议`() {
        // 红点：不达标时无建议，或建议色复算对比未提升，本用例红。
        val gray: Long = 0xFF999999L
        val verdict = ready(ReadabilityGuard.evaluate(textSizeSp = 16.0, lineSpacing = 1.4, foreground = gray, background = white)).verdict
        assertFalse(verdict.passed)
        assertNotNull(verdict.suggestion)
        assertTrue(verdict.suggestion!!.achievedRatio >= verdict.ratio)
    }

    @Test
    fun `对比度恰好等于阈值判达标低于阈值判不达标`() {
        // 红点：等值边界被 EPS 余量误判，或低于阈值仍放行，本用例红。
        assertTrue(ReadabilityGuard.passes(4.5, 4.5))
        assertTrue(ReadabilityGuard.passes(3.0, 3.0))
        assertFalse(ReadabilityGuard.passes(4.49, 4.5))
    }

    @Test
    fun `大字号走大字档较低阈值`() {
        // 红点：≥18sp 仍按正文档 4.5 判级，本用例红。
        val verdict = ready(ReadabilityGuard.evaluate(textSizeSp = 20.0, lineSpacing = 1.4, foreground = black, background = white)).verdict
        assertTrue(verdict.large)
        assertEquals(ReadabilityGuard.LARGE_RATIO, verdict.threshold, 1e-9)
    }

    @Test
    fun `行距越界标行距不达标但不抛异常`() {
        // 红点：行距超上限被静默夹取，或未留痕 lineSpacingOk，本用例红。
        val verdict = ready(ReadabilityGuard.evaluate(textSizeSp = 16.0, lineSpacing = 2.5, foreground = black, background = white)).verdict
        assertFalse(verdict.lineSpacingOk)
        assertFalse(verdict.passed)
    }

    @Test
    fun `字号非正落非法输入态`() {
        // 红点：负字号 / 零字号仍出 Ready，本用例红。
        assertTrue(ReadabilityGuard.evaluate(textSizeSp = -1.0, lineSpacing = 1.4, foreground = black, background = white) is GuardResult.Invalid)
        assertTrue(ReadabilityGuard.evaluate(textSizeSp = 0.0, lineSpacing = 1.4, foreground = black, background = white) is GuardResult.Invalid)
    }

    @Test
    fun `行距非正落非法输入态`() {
        // 红点：零行距 / 负行距进入守卫，本用例红。
        assertTrue(ReadabilityGuard.evaluate(textSizeSp = 16.0, lineSpacing = 0.0, foreground = black, background = white) is GuardResult.Invalid)
    }

    @Test
    fun `前景带透明度先叠合底色不崩`() {
        // 红点：alpha 叠合分支抛异常，或未按等效色算对比，本用例红。
        val translucentRed: Long = 0x80FF0000L
        val verdict = ready(ReadabilityGuard.evaluate(textSizeSp = 16.0, lineSpacing = 1.4, foreground = translucentRed, background = white)).verdict
        assertTrue(verdict.ratio in 1.0..21.0)
    }
}
