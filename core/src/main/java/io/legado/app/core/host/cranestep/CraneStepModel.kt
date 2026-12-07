package io.legado.app.core.host.cranestep

/**
 * 鹤姿立颈包：立姿高与颈长推算颈占高千分比，判断颈长是否过短并给建议颈长。
 * 纯 JVM 纯整数，本包独立声明，不依赖其他包间符号。
 */

/**
 * 鹤姿测算结果（全部整数，禁 null 兜底）。
 *
 * @property stanceHeight 立姿高（入参原值）。
 * @property neckLength 颈长（入参原值）。
 * @property neckRatioPerMille 颈占高比（颈长 × 1000 / 立姿高，千分比整数商）。
 * @property tooShort 是否颈长过短（千分比低于下限）。
 * @property advisedNeck 建议颈长。
 */
data class CraneStepResult(
    val stanceHeight: Int,
    val neckLength: Int,
    val neckRatioPerMille: Int,
    val tooShort: Boolean,
    val advisedNeck: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [CraneStepHost]。 */
sealed interface CraneStepEvent {

    /** 按立姿高与颈长测算；负值落 Failed，立姿高或颈长为 0 落 Empty。 */
    data class Measure(
        val stanceHeight: Int,
        val neckLength: Int,
        val nowMs: Long,
    ) : CraneStepEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : CraneStepEvent
}

/** 收口标记：READY 颈长合规；SHORT 颈短待补；HEIGHT_ZERO 立姿高为零；NECK_ZERO 颈长为零；INVALID 入参非法。 */
enum class CraneStepMark {
    READY,
    SHORT,
    HEIGHT_ZERO,
    NECK_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 立姿合规；Degraded 颈短待补；Empty 立姿高或颈长为零；Failed 入参非法。 */
sealed interface CraneStepStage {

    data object Ready : CraneStepStage

    data object Degraded : CraneStepStage

    data object Empty : CraneStepStage

    data object Failed : CraneStepStage
}
