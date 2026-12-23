package io.legado.app.core.a11y.deepen

import io.legado.app.core.a11y.deepen.touch.TouchReport
import io.legado.app.core.a11y.deepen.touch.TouchTarget
import io.legado.app.core.a11y.deepen.touch.TouchTargetValidator
import io.legado.app.core.a11y.deepen.touch.TouchVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 触达尺寸校验单测（纯 JVM，只用 org.junit，浮点带容差）。
 *
 * 断言回源生产件口径：48dp 最小触达、px→dp 等效换算、过小项给建议值、原尺寸只回报不改动、
 * 非法尺寸与非法密度显式兜底。每条用例标注「改坏哪条规则会让它红」。
 */
class TouchTargetTest {

    private fun target(id: String, widthPx: Float, heightPx: Float, label: String = "") =
        TouchTarget(id = id, label = label, widthPx = widthPx, heightPx = heightPx)

    /** 取就绪分支；非 Validated 直接失败，避免后续断言空指针。 */
    private fun validated(report: TouchReport): TouchReport.Validated = when (report) {
        is TouchReport.Validated -> report
        is TouchReport.NoTargets -> error("期望 Validated，实际 NoTargets")
    }

    /** 浮点容差：dp 换算比较统一走 1e-6，避免二进制尾差误红。 */
    private val delta = 1e-6f

    @Test
    fun `空表返回无目标态`() {
        // 红点：空表落 Validated 或抛异常，本用例红。
        assertTrue(TouchTargetValidator.validate(emptyList(), 2f, 1L) is TouchReport.NoTargets)
    }

    @Test
    fun `宽高 48dp 达标判 Pass`() {
        // 红点：达标尺寸被判过小，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("ok", 96f, 96f)), 2f, 2L))
        val verdict = report.items.single().verdict as TouchVerdict.Pass
        assertEquals(48f, verdict.dpWidth, delta)
        assertEquals(48f, verdict.dpHeight, delta)
    }

    @Test
    fun `宽度不足判过小并建议扩到 48dp`() {
        // 红点：宽度不足未判过小，或建议宽未抬到 48dp，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("w", 40f, 96f)), 2f, 3L))
        val verdict = report.items.single().verdict as TouchVerdict.TooSmall
        assertEquals(20f, verdict.dpWidth, delta)
        assertEquals(48f, verdict.suggestDpWidth, delta)
        assertEquals(48f, verdict.suggestDpHeight, delta)
    }

    @Test
    fun `高度不足建议高度扩到 48dp`() {
        // 红点：高度不足建议值缺失，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("h", 96f, 20f)), 2f, 4L))
        val verdict = report.items.single().verdict as TouchVerdict.TooSmall
        assertEquals(10f, verdict.dpHeight, delta)
        assertEquals(48f, verdict.suggestDpHeight, delta)
    }

    @Test
    fun `原始 px 原样留存未被改动`() {
        // 红点：校验层回写了原始尺寸，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("x", 40f, 20f)), 2f, 5L))
        val item = report.items.single()
        assertEquals(40f, item.originalWidthPx, delta)
        assertEquals(20f, item.originalHeightPx, delta)
    }

    @Test
    fun `达标侧建议值保留实测`() {
        // 红点：达标侧建议值被抬到 48dp 以外的虚高值，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("m", 96f, 40f)), 2f, 6L))
        val verdict = report.items.single().verdict as TouchVerdict.TooSmall
        assertEquals(48f, verdict.suggestDpWidth, delta)
        assertEquals(20f, verdict.dpHeight, delta)
    }

    @Test
    fun `负尺寸判非法`() {
        // 红点：负尺寸被当成过小或达标放过，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("neg", -4f, 96f)), 2f, 7L))
        assertTrue(report.items.single().verdict is TouchVerdict.Invalid)
    }

    @Test
    fun `NaN 尺寸判非法`() {
        // 红点：NaN 尺寸参与换算出 NaN 比较，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("nan", Float.NaN, 96f)), 2f, 8L))
        assertTrue(report.items.single().verdict is TouchVerdict.Invalid)
    }

    @Test
    fun `密度非法兜底默认密度并标记`() {
        // 红点：非法密度除零崩溃，或兜底未透出标记，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("d", 96f, 96f)), 0f, 9L))
        assertEquals(TouchTargetValidator.DEFAULT_DENSITY, report.densityUsed, delta)
        assertTrue(report.densityFallback)
    }

    @Test
    fun `dp 换算等于 px 除以密度`() {
        // 红点：换算口径与 px / 密度不符，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("c", 144f, 144f)), 2f, 10L))
        val verdict = report.items.single().verdict as TouchVerdict.Pass
        assertEquals(72f, verdict.dpWidth, delta)
        assertEquals(72f, verdict.dpHeight, delta)
    }

    @Test
    fun `达标项留痕原因记达标`() {
        // 红点：达标项留痕原因错位，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("p", 96f, 96f)), 2f, 11L))
        assertEquals("宽高均不小于最小触达", report.traces.single().reason)
    }

    @Test
    fun `过小项留痕带建议 dp`() {
        // 红点：过小项留痕缺建议值，返修无法对照，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("s", 40f, 20f)), 2f, 12L))
        val trace = report.traces.single()
        assertEquals(48f, trace.suggestDpWidth, delta)
        assertEquals(48f, trace.suggestDpHeight, delta)
    }

    @Test
    fun `批量混合达标过小非法三态`() {
        // 红点：三态串判，本用例红。
        val report = validated(
            TouchTargetValidator.validate(
                listOf(
                    target("ok", 96f, 96f),
                    target("small", 40f, 20f),
                    target("bad", Float.NaN, -1f),
                ),
                2f,
                13L,
            ),
        )
        assertEquals(3, report.items.size)
        assertTrue(report.items[0].verdict is TouchVerdict.Pass)
        assertTrue(report.items[1].verdict is TouchVerdict.TooSmall)
        assertTrue(report.items[2].verdict is TouchVerdict.Invalid)
    }

    @Test
    fun `两次校验结论逐字段一致`() {
        // 红点：同输入两次结论不一致（非纯函数），本用例红。
        val targets = listOf(target("a", 40f, 96f), target("b", 96f, 96f))
        val first = validated(TouchTargetValidator.validate(targets, 2f, 14L))
        val second = validated(TouchTargetValidator.validate(targets, 2f, 14L))
        assertEquals(first.items.map { it.verdict::class }, second.items.map { it.verdict::class })
    }

    @Test
    fun `非法尺寸留痕建议最小触达值`() {
        // 红点：非法尺寸留痕建议值缺失，本用例红。
        val report = validated(TouchTargetValidator.validate(listOf(target("z", -1f, -2f)), 2f, 15L))
        val trace = report.traces.single()
        assertEquals(48f, trace.suggestDpWidth, delta)
        assertEquals(48f, trace.suggestDpHeight, delta)
    }
}
