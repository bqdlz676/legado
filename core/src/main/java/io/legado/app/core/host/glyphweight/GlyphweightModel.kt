package io.legado.app.core.host.glyphweight

/**
 * 字重与字距换算模型（纯 JVM 整数档表，不碰系统字体 API）。
 *
 * 解决什么：按细 / 常规 / 粗三档字重，给出笔画补偿量与字距增量（整数单位），叠加到
 * 基准笔画与基准字距上；结果按可读边界钳位，越界即标记 Degraded。本件只做档表换算，
 * 不加载字体文件、不读网络与时钟。
 *
 * 口径（对齐派单判据）：
 * - 细档笔画补偿 −2、字距增量 +1；常规档 0、0；粗档 +3、−1（判据①）；
 * - 换算后笔画钳位到 [STROKE_MIN, STROKE_MAX]，字距钳位到 [TRACK_MIN, TRACK_MAX]（判据②）；
 * - 任一结果触发钳位即记 clamped，回执带 clamped=true（判据③）；
 * - 基准笔画或基准字距为负判 Failed（判据④）；
 * - 档表恒定三档，未知取值不会落入默认分支（判据⑤）；
 * - 四态收口：Ready 直接换算 / Degraded 发生钳位 / Empty 尚未换算 / Failed 脏数据（判据⑥）。
 */

/** 字重档位：细 / 常规 / 粗。 */
enum class WeightGrade {
    Thin,
    Regular,
    Bold,
}

/** 单档换算参数：笔画补偿与字距增量，均为整数单位。 */
data class WeightProfile(
    val grade: WeightGrade,
    val strokeComp: Int,
    val trackingAdd: Int,
)

/** 一次换算查询：基准笔画与基准字距均为非负整数。 */
data class WeightQuery(
    val grade: WeightGrade,
    val baseStroke: Int,
    val baseTracking: Int,
    val nowMs: Long,
)

/** 单次换算回执：stroke / tracking 为钳位后的最终值，clamped 表示是否触发过边界。 */
data class WeightResult(
    val grade: WeightGrade,
    val stroke: Int,
    val tracking: Int,
    val clamped: Boolean,
)

/** 宿主快照（不可变，外部只读）。 */
data class WeightState(
    val result: WeightResult?,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚无任何一次换算。 */
        val Empty: WeightState = WeightState(null, 0L)
    }
}

/** 事件封闭集合：换算 / 复位，输入收口在 GlyphweightHost。 */
sealed interface GlyphweightEvent {

    /** 按档位与基准值换算笔画与字距。 */
    data class Apply(val query: WeightQuery) : GlyphweightEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : GlyphweightEvent
}

/** 处置标记：PLAIN 直接换算；CLAMPED 触发钳位；FAILED 脏数据。 */
enum class GlyphweightMark {
    PLAIN,
    CLAMPED,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GlyphweightStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 笔画可读边界（整数单位）。 */
const val STROKE_MIN: Int = 0
const val STROKE_MAX: Int = 32

/** 字距可读边界（整数单位，允许负字距）。 */
const val TRACK_MIN: Int = -16
const val TRACK_MAX: Int = 16
