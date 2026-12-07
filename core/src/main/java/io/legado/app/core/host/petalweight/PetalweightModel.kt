package io.legado.app.core.host.petalweight

/**
 * 瓣面留白包：瓣宽与线宽推算瓣内空白率并判断是否糊瓣，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 留白测算结果（全部整数，禁 null 兜底）。
 *
 * @property petalWidth 瓣宽（入参原值）。
 * @property strokeWidth 线宽（入参原值）。
 * @property blankWidth 瓣内空白净宽，非负。
 * @property blankPermille 空白率（千分比，0–1000）。
 * @property clogged 是否糊瓣（空白率低于阈值）。
 * @property suggestedStroke 建议线宽。
 */
data class WeightResult(
    val petalWidth: Int,
    val strokeWidth: Int,
    val blankWidth: Int,
    val blankPermille: Int,
    val clogged: Boolean,
    val suggestedStroke: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [PetalweightHost]。 */
sealed interface WeightEvent {

    /** 按瓣宽与线宽测算；非法入参落 Failed，瓣宽或线宽为 0 落 Empty。 */
    data class Measure(
        val petalWidth: Int,
        val strokeWidth: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 留白充足；CLOGGED 糊瓣待减线宽；WIDTH_ZERO 瓣宽为零；STROKE_ZERO 线宽为零；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    CLOGGED,
    WIDTH_ZERO,
    STROKE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 留白充足；Degraded 糊瓣待修；Empty 瓣宽或线宽为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
