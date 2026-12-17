package io.legado.app.core.a2.render2

import kotlin.math.max
import kotlin.math.min

/**
 * 绘制参数三态契约。
 *
 * 为什么退化输入也要走三态而不是置零透传：线宽、透明度、步长一旦静默取 0，绘制层会
 * 画出不可见线条或除零步长，且很难回溯；显式标记 Clamped / Invalid 后，调度层可以按
 * 状态选择降级样式，而不是拿到一个看似合法的零值。
 */
sealed class PaintState {

    /** 输入可解析，缺省项按内置假设补齐。 */
    object Assumed : PaintState()

    /** 数值越过合法区间，已夹取到边界后继续计算。 */
    object Clamped : PaintState()

    /** 输入非法（非数值、非正、区间颠倒等），value 为兜底值，结果不可信。 */
    object Invalid : PaintState()
}

/**
 * 带三态标记的绘制参数结果。
 *
 * @param value 兜底后的可用值
 * @param state 本次判定落到的三态之一
 * @param note 判定原因的简短说明
 */
data class PaintOutcome<T>(val value: T, val state: PaintState, val note: String)

/**
 * 推导后的描边参数。
 *
 * @param lineWidth 核定线宽（已夹取到合法区间）
 * @param alpha 核定透明度，落在 [0, 1]
 * @param sampleStep 采样步长（由视口尺寸与缩放推导）
 * @param state 整套参数落到的三态
 */
data class StrokeSpec(
    val lineWidth: Double,
    val alpha: Double,
    val sampleStep: Double,
    val state: PaintState,
)

/**
 * 绘制参数推导器：线宽 / 透明度 / 采样步长由尺寸与缩放推导，统一处理退化输入。
 *
 * 为什么推导放在纯内核：线宽随缩放缩放、透明度夹取到 [0,1]、步长随视口密度变化，
 * 这些规则不依赖 Canvas；绘制层只消费推导出的数值，便于在单测里穷举退化组合，也避免
 * 内核直接持有平台画笔对象。
 */
object StrokeParamDeriver {

    /** 透明度合法下界。 */
    const val MIN_ALPHA: Double = 0.0

    /** 透明度合法上界。 */
    const val MAX_ALPHA: Double = 1.0

    /** 步长下限：低于此值视为过细，夹取到该容差，避免除零级步长。 */
    private const val MIN_STEP: Double = 1e-12

    /**
     * 推导线宽：baseWidth × zoom，夹到 [minWidth, maxWidth]。
     *
     * 输入含非数值、基数 / 缩放为负或区间颠倒判 Invalid，兜底 0；低于下限或高于上限
     * 记 Clamped；其余原值记 Assumed。
     */
    fun deriveLineWidth(
        baseWidth: Double,
        zoom: Double,
        minWidth: Double,
        maxWidth: Double,
    ): PaintOutcome<Double> {
        if (baseWidth.isNaN() || zoom.isNaN() || minWidth.isNaN() || maxWidth.isNaN()) {
            return PaintOutcome(0.0, PaintState.Invalid, "线宽输入含非数值")
        }
        if (baseWidth < 0.0 || zoom < 0.0 || minWidth < 0.0 || maxWidth < minWidth) {
            return PaintOutcome(0.0, PaintState.Invalid, "线宽输入非法或区间颠倒")
        }
        val raw = baseWidth * zoom
        if (raw < minWidth) {
            return PaintOutcome(minWidth, PaintState.Clamped, "线宽低于下限已夹取")
        }
        if (raw > maxWidth) {
            return PaintOutcome(maxWidth, PaintState.Clamped, "线宽高于上限已夹取")
        }
        return PaintOutcome(raw, PaintState.Assumed, "线宽在合法区间")
    }

    /**
     * 推导透明度：夹取到 [0, 1]。
     *
     * 非数值判 Invalid 兜底 0；越界记 Clamped；区间内原值记 Assumed。
     */
    fun deriveAlpha(opacity: Double): PaintOutcome<Double> {
        if (opacity.isNaN()) {
            return PaintOutcome(0.0, PaintState.Invalid, "透明度非数值")
        }
        if (opacity < MIN_ALPHA) {
            return PaintOutcome(MIN_ALPHA, PaintState.Clamped, "透明度低于 0 已夹取")
        }
        if (opacity > MAX_ALPHA) {
            return PaintOutcome(MAX_ALPHA, PaintState.Clamped, "透明度高于 1 已夹取")
        }
        return PaintOutcome(opacity, PaintState.Assumed, "透明度在合法区间")
    }

    /**
     * 推导采样步长：视口短边 / (缩放 × 基准密度)，步长随放大变细、随视口变大变粗。
     *
     * 视口尺寸、缩放或密度非正，或含非数值判 Invalid 兜底 1.0；步长过细夹取到下限，
     * 步长超过视口尺寸夹取到视口尺寸；合法区间内原值记 Assumed。
     */
    fun deriveSampleStep(
        viewportSize: Double,
        zoom: Double,
        density: Double,
    ): PaintOutcome<Double> {
        if (viewportSize.isNaN() || zoom.isNaN() || density.isNaN()) {
            return PaintOutcome(1.0, PaintState.Invalid, "步长输入含非数值")
        }
        if (viewportSize <= 0.0 || zoom <= 0.0 || density <= 0.0) {
            return PaintOutcome(1.0, PaintState.Invalid, "步长输入非正")
        }
        val raw = viewportSize / (zoom * density)
        if (raw <= MIN_STEP) {
            return PaintOutcome(MIN_STEP, PaintState.Clamped, "步长过细已夹取下限")
        }
        if (raw > viewportSize) {
            return PaintOutcome(viewportSize, PaintState.Clamped, "步长超过视口已夹取")
        }
        return PaintOutcome(raw, PaintState.Assumed, "步长推导完成")
    }

    /**
     * 汇总推导一套描边参数；任一项 Invalid 则整套记 Invalid，任一 Clamped 则整套记
     * Clamped，兜底值沿用各项结果，不做二次抹平。
     */
    fun deriveSpec(
        baseWidth: Double,
        zoom: Double,
        minWidth: Double,
        maxWidth: Double,
        opacity: Double,
        viewportSize: Double,
        density: Double,
    ): StrokeSpec {
        val width = deriveLineWidth(baseWidth, zoom, minWidth, maxWidth)
        val alpha = deriveAlpha(opacity)
        val step = deriveSampleStep(viewportSize, zoom, density)
        val state = when {
            width.state == PaintState.Invalid ||
                alpha.state == PaintState.Invalid ||
                step.state == PaintState.Invalid -> PaintState.Invalid

            width.state == PaintState.Clamped ||
                alpha.state == PaintState.Clamped ||
                step.state == PaintState.Clamped -> PaintState.Clamped

            else -> PaintState.Assumed
        }
        return StrokeSpec(
            lineWidth = width.value,
            alpha = alpha.value,
            sampleStep = step.value,
            state = state,
        )
    }
}
