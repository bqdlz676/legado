package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架封面裁剪焦点偏移计算器单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/shelf/CoverFocusFitter.kt`）：
 * - 方向：源比 > 目标比裁左右，源比 < 目标比裁上下，两比相等不裁；
 * - 份额：居中 0.5、顶 / 左 0.0、底 / 右 1.0、自定义取入参；余量乘份额四舍五入得起点；
 * - 拒绝：源宽 / 源高非正、目标比非正、份额为负、份额越界、极端比、未知模式，各落封闭原因码；
 * - 同输入两次裁决逐字段幂等；结果不依赖哈希序。
 *
 * 每条用例标注「改哪一条生产规则会让它红」；生产件只读，本文件不改动同包既有件。
 * 夹具数值为参考实现预演（Python 算术口径），红绿只认云端 CI。
 */
class CoverFocusFitterTest {

    private fun fit(
        sourceWidth: Int,
        sourceHeight: Int,
        targetRatio: Double,
        mode: CoverFocusMode,
        focusOffset: Double = 0.5,
    ) = CoverFocusFitter.focus(
        CoverFocusInput(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetRatio = targetRatio,
            mode = mode,
            focusOffset = focusOffset,
        ),
    )

    private fun focused(state: CoverFocusState): CoverFocusState.Focused =
        state as CoverFocusState.Focused

    private fun rejected(state: CoverFocusState): CoverFocusState.Rejected =
        state as CoverFocusState.Rejected

    @Test
    fun `阈值常量-极端比与偏移边界落定值`() {
        // 红点：常量表被改值（极端比放宽 / 偏移边界漂移），本用例红。
        assertEquals(16.0, CoverFocusLimits.EXTREME_RATIO.toDouble(), 1e-9)
        assertEquals(0.0, CoverFocusLimits.OFFSET_MIN.toDouble(), 1e-9)
        assertEquals(1.0, CoverFocusLimits.OFFSET_MAX.toDouble(), 1e-9)
    }

    @Test
    fun `宽图居中-横向裁窗居中起算`() {
        // 红点：宽图改裁上下 / 不居中 / 窗长或起点算错，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.CENTER))
        assertEquals(CoverFocusAxis.HORIZONTAL_CROP, state.axis)
        assertEquals(150, state.cropLength)
        assertEquals(300, state.fullLength)
        assertEquals(75, state.cropStart)
        assertEquals(0.5, state.offsetFraction.toDouble(), 1e-9)
        assertEquals(CoverFocusClampDirection.NONE, state.clampDirection)
    }

    @Test
    fun `高图居中-纵向裁窗居中起算`() {
        // 红点：高图改裁左右 / 不居中 / 窗长或起点算错，本用例红。
        val state = focused(fit(200, 300, 0.75, CoverFocusMode.CENTER))
        assertEquals(CoverFocusAxis.VERTICAL_CROP, state.axis)
        assertEquals(267, state.cropLength)
        assertEquals(300, state.fullLength)
        assertEquals(17, state.cropStart)
        assertEquals(0.5, state.offsetFraction.toDouble(), 1e-9)
        assertEquals(CoverFocusClampDirection.NONE, state.clampDirection)
    }

    @Test
    fun `等比-不裁整图出窗`() {
        // 红点：等比图被裁出非零余量 / 方向判成裁窗，本用例红。
        val state = focused(fit(200, 100, 2.0, CoverFocusMode.CENTER))
        assertEquals(CoverFocusAxis.NO_CROP, state.axis)
        assertEquals(200, state.cropLength)
        assertEquals(200, state.fullLength)
        assertEquals(0, state.cropStart)
        assertEquals(CoverFocusClampDirection.NONE, state.clampDirection)
    }

    @Test
    fun `宽图顶对齐-贴左起算`() {
        // 红点：顶对齐宽图不贴左 / 起点被按居中算，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.TOP))
        assertEquals(CoverFocusAxis.HORIZONTAL_CROP, state.axis)
        assertEquals(0, state.cropStart)
        assertEquals(0.0, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `高图顶对齐-贴顶起算`() {
        // 红点：顶对齐高图不贴顶 / 起点被按居中算，本用例红。
        val state = focused(fit(200, 300, 0.75, CoverFocusMode.TOP))
        assertEquals(CoverFocusAxis.VERTICAL_CROP, state.axis)
        assertEquals(0, state.cropStart)
        assertEquals(0.0, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `宽图底对齐-贴右起算`() {
        // 红点：底对齐宽图不贴右 / 起点被按居中算，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.BOTTOM))
        assertEquals(CoverFocusAxis.HORIZONTAL_CROP, state.axis)
        assertEquals(150, state.cropStart)
        assertEquals(1.0, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `高图底对齐-贴底起算`() {
        // 红点：底对齐高图不贴底 / 起点被按居中算，本用例红。
        val state = focused(fit(200, 300, 0.75, CoverFocusMode.BOTTOM))
        assertEquals(CoverFocusAxis.VERTICAL_CROP, state.axis)
        assertEquals(33, state.cropStart)
        assertEquals(1.0, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `自定义0点25-宽图按份额落窗`() {
        // 红点：自定义份额被忽略 / 起点按居中或贴边算，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.CUSTOM, 0.25))
        assertEquals(CoverFocusAxis.HORIZONTAL_CROP, state.axis)
        assertEquals(38, state.cropStart)
        assertEquals(0.25, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `自定义0点75-高图按份额落窗`() {
        // 红点：自定义份额被忽略 / 起点按居中或贴边算，本用例红。
        val state = focused(fit(200, 300, 0.75, CoverFocusMode.CUSTOM, 0.75))
        assertEquals(CoverFocusAxis.VERTICAL_CROP, state.axis)
        assertEquals(25, state.cropStart)
        assertEquals(0.75, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `自定义份额0-贴起点合法`() {
        // 红点：份额 0.0 被当负份拒绝 / 起点未贴起点，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.CUSTOM, 0.0))
        assertEquals(0, state.cropStart)
        assertEquals(CoverFocusClampDirection.NONE, state.clampDirection)
    }

    @Test
    fun `自定义份额1-贴终点合法`() {
        // 红点：份额 1.0 被当越界拒绝 / 起点未贴终点，本用例红。
        val state = focused(fit(200, 300, 0.75, CoverFocusMode.CUSTOM, 1.0))
        assertEquals(33, state.cropStart)
        assertEquals(CoverFocusClampDirection.NONE, state.clampDirection)
    }

    @Test
    fun `非自定义模式-入参份额被忽略按模式落窗`() {
        // 红点：居中模式消费了入参份额 / 份额透传到结果，本用例红。
        val state = focused(fit(300, 200, 0.75, CoverFocusMode.CENTER, 0.25))
        assertEquals(75, state.cropStart)
        assertEquals(0.5, state.offsetFraction.toDouble(), 1e-9)
    }

    @Test
    fun `源宽非正-拒绝`() {
        // 红点：零宽 / 负宽被静默按整图落窗，本用例红。
        val state = rejected(fit(0, 200, 0.75, CoverFocusMode.CENTER))
        assertEquals(CoverFocusRejectReason.SOURCE_WIDTH_NOT_POSITIVE, state.reason)
        assertTrue(state.detail.contains("0"))
    }

    @Test
    fun `源高非正-拒绝`() {
        // 红点：零高 / 负高被静默按整图落窗，本用例红。
        val state = rejected(fit(300, -1, 0.75, CoverFocusMode.CENTER))
        assertEquals(CoverFocusRejectReason.SOURCE_HEIGHT_NOT_POSITIVE, state.reason)
        assertTrue(state.detail.contains("-1"))
    }

    @Test
    fun `目标比非正-拒绝`() {
        // 红点：非正比被兜底成 1:1 落窗，本用例红。
        val state = rejected(fit(300, 200, 0.0, CoverFocusMode.CENTER))
        assertEquals(CoverFocusRejectReason.TARGET_RATIO_NOT_POSITIVE, state.reason)
    }

    @Test
    fun `偏移为负-拒绝`() {
        // 红点：负份额被兜底成 0，本用例红。
        val state = rejected(fit(300, 200, 0.75, CoverFocusMode.CUSTOM, -0.1))
        assertEquals(CoverFocusRejectReason.FOCUS_OFFSET_NEGATIVE, state.reason)
        assertTrue(state.detail.contains("-0.1"))
    }

    @Test
    fun `偏移超1-拒绝`() {
        // 红点：越界份额被静默夹到 1.0，本用例红。
        val state = rejected(fit(300, 200, 0.75, CoverFocusMode.CUSTOM, 1.5))
        assertEquals(CoverFocusRejectReason.FOCUS_OFFSET_OUT_OF_RANGE, state.reason)
        assertTrue(state.detail.contains("1.5"))
    }

    @Test
    fun `目标比极端16比1-拒绝`() {
        // 红点：极端宽比被当普通比落窗，本用例红。
        val state = rejected(fit(300, 200, 16.0, CoverFocusMode.CENTER))
        assertEquals(CoverFocusRejectReason.EXTREME_RATIO, state.reason)
    }

    @Test
    fun `源比极端瘦长-拒绝`() {
        // 红点：瘦长源图被当普通图落窗，本用例红。
        val state = rejected(fit(2, 200, 0.75, CoverFocusMode.CENTER))
        assertEquals(CoverFocusRejectReason.EXTREME_RATIO, state.reason)
    }

    @Test
    fun `未知模式标识-拒绝`() {
        // 红点：未知标识被静默兜底成居中，本用例红。
        val state = rejected(
            CoverFocusFitter.focusToken("sideways", 300, 200, 0.75, 0.5),
        )
        assertEquals(CoverFocusRejectReason.UNKNOWN_FOCUS_MODE, state.reason)
        assertTrue(state.detail.contains("sideways"))
    }

    @Test
    fun `模式token四档往返解析`() {
        // 红点：token 映射错档 / 未知标识被映射成枚举，本用例红。
        assertEquals(CoverFocusMode.CENTER, CoverFocusMode.fromToken("center"))
        assertEquals(CoverFocusMode.TOP, CoverFocusMode.fromToken(" top "))
        assertEquals(CoverFocusMode.BOTTOM, CoverFocusMode.fromToken("BOTTOM"))
        assertEquals(CoverFocusMode.CUSTOM, CoverFocusMode.fromToken("custom"))
        assertNull(CoverFocusMode.fromToken("sideways"))
        assertNull(CoverFocusMode.fromToken(null))
    }

    @Test
    fun `同输入两次裁决-逐字段幂等`() {
        // 红点：裁决引入随机 / 遍历序 / 可变状态，两次结果不一致，本用例红。
        val first = fit(300, 200, 0.75, CoverFocusMode.CUSTOM, 0.25)
        val second = fit(300, 200, 0.75, CoverFocusMode.CUSTOM, 0.25)
        assertEquals(first, second)
    }

    @Test
    fun `裁窗长度-不越源尺寸`() {
        // 红点：窗长算成超过原图全长，本用例红。
        val wide = focused(fit(300, 200, 0.75, CoverFocusMode.CENTER))
        assertTrue(wide.cropLength <= wide.fullLength)
        val tall = focused(fit(200, 300, 0.75, CoverFocusMode.CENTER))
        assertTrue(tall.cropLength <= tall.fullLength)
    }

    @Test
    fun `事件推进-类型入口与token入口同口径`() {
        // 红点：两条入口裁决分叉 / 事件分发走错分支，本用例红。
        val typed = fit(300, 200, 0.75, CoverFocusMode.CENTER)
        val token = CoverFocusFitter.focusToken("center", 300, 200, 0.75, 0.5)
        assertEquals(typed, token)

        val eventTyped = CoverFocusFitter.reduce(
            CoverFocusEvent.FocusRequested(
                CoverFocusInput(300, 200, 0.75, CoverFocusMode.CENTER, 0.5),
            ),
        )
        val eventToken = CoverFocusFitter.reduce(
            CoverFocusEvent.FocusTokenRequested("center", 300, 200, 0.75, 0.5),
        )
        assertEquals(eventTyped, eventToken)
        assertEquals(typed, eventToken)
    }
}
