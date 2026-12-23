package io.legado.app.core.scrollletter.axis

/**
 * 卷轴展开速率曲线 · 进度 t → eased 行程占比（纯函数，无状态、无随机）。
 * 为什么单列：曲线形状是视觉节奏的决策端口；门面只按预设取曲线、不内联公式，
 * 便于单测对每种曲线形状单独回源反例。
 */
enum class AxisCurvePreset {
    /** 匀速：起止同速，作为对照基线。 */
    LINEAR,

    /** 先快后缓：前段拉开、末端收住，贴合绢帛舒展手感。 */
    EASE_OUT,

    /** 两端缓、中段快：起笔收笔皆留顿挫，用于长卷。 */
    EASE_IN_OUT,
}

/**
 * 速率曲线纯函数集合；不持有可变状态，同输入两次映射逐位一致。
 */
object ScrollAxisCurve {

    /**
     * 按预设把进度折算为行程占比。
     * @param preset 曲线预设。
     * @param t 进度（0..1）；越界钳制由门面闸负责，本函数只做形状映射。
     * @return 行程占比（0..1）。
     */
    fun eased(preset: AxisCurvePreset, t: Float): Float = when (preset) {
        AxisCurvePreset.LINEAR -> t
        AxisCurvePreset.EASE_OUT -> 1f - (1f - t) * (1f - t)
        AxisCurvePreset.EASE_IN_OUT -> t * t * (3f - 2f * t)
    }
}
