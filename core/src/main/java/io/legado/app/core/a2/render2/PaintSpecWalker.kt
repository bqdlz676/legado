package io.legado.app.core.a2.render2

import kotlin.math.min

/**
 * 单条推导参数项：标签 + 数值 + 状态。
 *
 * @param label 参数入口名（线宽 / 透明度 / 步长之一）
 * @param value 核定后的参数值
 * @param state 该入口落到的三态
 */
data class SpecEntry(val label: String, val value: Double, val state: PaintState)

/**
 * 绘制参数行走器：描边参数之上的第二支路门面，把整套规格拆成可逐行消费的参数项。
 *
 * 为什么再拆一层：推导器回答「最终数值是多少」，绘制调度需要逐项核对线宽、透明度、
 * 步长三个入口；入口列表化后，上层做参数巡检 / 降级播报不必反推 StrokeSpec 字段，
 * 也方便按条目分别上报画像。
 */
object PaintSpecWalker {

    /** 线宽入口标签。 */
    const val ENTRY_WIDTH: String = "lineWidth"

    /** 透明度入口标签。 */
    const val ENTRY_ALPHA: String = "alpha"

    /** 采样步长入口标签。 */
    const val ENTRY_STEP: String = "sampleStep"

    /** 把一套规格拆成三条参数项，顺序固定为线宽、透明度、步长。 */
    fun walk(spec: StrokeSpec): List<SpecEntry> = listOf(
        SpecEntry(ENTRY_WIDTH, spec.lineWidth, spec.state),
        SpecEntry(ENTRY_ALPHA, spec.alpha, spec.state),
        SpecEntry(ENTRY_STEP, spec.sampleStep, spec.state),
    )

    /**
     * 第二支路：按视口宽高与缩放直接推导并出参数项列表。
     *
     * 视口宽高取短边参与步长推导；宽高非法时仍返回三条兜底项，状态随推导结果记 Invalid，
     * 不抛异常、不返回空表。
     */
    fun deriveEntries(
        viewportWidth: Double,
        viewportHeight: Double,
        zoom: Double,
        baseWidth: Double,
        minWidth: Double,
        maxWidth: Double,
        opacity: Double,
        density: Double,
    ): List<SpecEntry> {
        val size = if (viewportWidth.isNaN() || viewportHeight.isNaN() ||
            viewportWidth <= 0.0 || viewportHeight <= 0.0
        ) {
            -1.0
        } else {
            min(viewportWidth, viewportHeight)
        }
        val spec = StrokeParamDeriver.deriveSpec(
            baseWidth = baseWidth,
            zoom = zoom,
            minWidth = minWidth,
            maxWidth = maxWidth,
            opacity = opacity,
            viewportSize = if (size < 0.0) 1.0 else size,
            density = density,
        )
        return walk(spec)
    }

    /**
     * 汇总参数项里各三态的条数，供画像上报与降级判断。
     *
     * 返回的映射固定含 Assumed / Clamped / Invalid 三个键，无条目时对应计数 0，
     * 避免上层按键取值时碰到缺键。
     */
    fun tally(entries: List<SpecEntry>): Map<PaintState, Int> {
        val assumed = entries.count { it.state == PaintState.Assumed }
        val clamped = entries.count { it.state == PaintState.Clamped }
        val invalid = entries.count { it.state == PaintState.Invalid }
        return mapOf(
            PaintState.Assumed to assumed,
            PaintState.Clamped to clamped,
            PaintState.Invalid to invalid,
        )
    }
}
