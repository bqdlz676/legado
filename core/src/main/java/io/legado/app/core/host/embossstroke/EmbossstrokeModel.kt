package io.legado.app.core.host.embossstroke

/**
 * 封面压凸字：笔画宽与压深域模型（纯 JVM 整数）。
 * 收口立体高近似值、糊笔判定与建议压深；时间一律由事件入参 nowMs 携带。
 */

/** 宿主四态：Ready 立体比例正常；Degraded 糊笔 / 过高 / 越界；Empty 无笔画；Failed 入参非法。 */
enum class EmbossstrokeStage { Ready, Degraded, Empty, Failed }

/** 裁决原因码。 */
enum class StrokeReason {
    /** 尚未评估。 */
    INITIAL,

    /** 组合正常。 */
    READY,

    /** 笔宽过小，笔画发糊。 */
    BLURRED,

    /** 立体高相对笔宽过高，压深应收敛。 */
    RELIEF_TALL,

    /** 笔宽超出上下界。 */
    STROKE_OUT,

    /** 压深超出上下界。 */
    DEPTH_OUT,

    /** 笔画宽度为 0，空笔画。 */
    EMPTY_STROKE,

    /** 入参非法（负值等）。 */
    INVALID,
}

/** 笔画 / 压深常量与文案键单一源。 */
object StrokeSpec {
    const val MIN_STROKE: Int = 1
    const val MAX_STROKE: Int = 40
    const val MIN_DEPTH_X10: Int = 10
    const val MAX_DEPTH_X10: Int = 200
    const val DEFAULT_STROKE: Int = 8
    const val DEFAULT_DEPTH_X10: Int = 80

    /** 笔宽低于该值判糊笔。 */
    const val BLUR_BELOW: Int = 3

    /** 立体高 = 笔宽 * 压深 / 50（整数近似）。 */
    const val RELIEF_DIVISOR: Int = 50

    /** 立体高超过笔宽 2 倍判过高。 */
    const val TALL_MULT_X100: Int = 200

    /** 过高时建议压深按七成收敛。 */
    const val SUGGEST_TALL_RATIO: Int = 70

    /** 糊笔时建议压深减半。 */
    const val SUGGEST_BLUR_RATIO: Int = 50

    const val KEY_INITIAL: String = "emboss.stroke.initial"
    const val KEY_READY: String = "emboss.stroke.ready"
    const val KEY_BLURRED: String = "emboss.stroke.blurred"
    const val KEY_RELIEF_TALL: String = "emboss.stroke.relief_tall"
    const val KEY_STROKE_OUT: String = "emboss.stroke.stroke_out"
    const val KEY_DEPTH_OUT: String = "emboss.stroke.depth_out"
    const val KEY_EMPTY_STROKE: String = "emboss.stroke.empty_stroke"
    const val KEY_INVALID: String = "emboss.stroke.invalid"

    /** 笔宽是否落在合法区间。 */
    fun strokeInRange(strokeWidth: Int): Boolean = strokeWidth in MIN_STROKE..MAX_STROKE

    /** 压深是否落在合法区间。 */
    fun depthInRange(depthX10: Int): Boolean = depthX10 in MIN_DEPTH_X10..MAX_DEPTH_X10

    /** 原因码对应文案键。 */
    fun copyKey(reason: StrokeReason): String = when (reason) {
        StrokeReason.INITIAL -> KEY_INITIAL
        StrokeReason.READY -> KEY_READY
        StrokeReason.BLURRED -> KEY_BLURRED
        StrokeReason.RELIEF_TALL -> KEY_RELIEF_TALL
        StrokeReason.STROKE_OUT -> KEY_STROKE_OUT
        StrokeReason.DEPTH_OUT -> KEY_DEPTH_OUT
        StrokeReason.EMPTY_STROKE -> KEY_EMPTY_STROKE
        StrokeReason.INVALID -> KEY_INVALID
    }
}

/**
 * 笔画评估快照（不可变，外部只读）。
 * @property reason 裁决原因码。
 * @property copyKey 对应本地化文案键。
 * @property strokeWidth 生效笔宽 px。
 * @property depthX10 生效压深 x10。
 * @property reliefHeightX10 立体高整数近似 x10。
 * @property blurred 是否糊笔。
 * @property suggestedDepthX10 建议压深 x10。
 * @property nowMs 事件携带的时刻。
 */
data class StrokeState(
    val reason: StrokeReason,
    val copyKey: String,
    val strokeWidth: Int,
    val depthX10: Int,
    val reliefHeightX10: Int,
    val blurred: Boolean,
    val suggestedDepthX10: Int,
    val nowMs: Long,
)

/** 事件封闭集合：迁移规则收口在 [EmbossstrokeHost]。 */
sealed interface StrokeEvent {
    /**
     * 评估一次笔画 / 压深组合。
     * @property strokeWidth 笔宽 px。
     * @property depthX10 压深 x10。
     * @property nowMs 调用时刻入参。
     */
    data class Evaluate(val strokeWidth: Int, val depthX10: Int, val nowMs: Long) : StrokeEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : StrokeEvent
}
