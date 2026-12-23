package io.legado.app.core.host.goosestep

/**
 * 雁阵纹压印·相邻雁距包：雁距与雁宽判断相邻雁是否重叠（距 < 雁宽），给出建议雁距。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 雁距测算结果（全部整数，禁 null 兜底）。
 *
 * @property gooseGap 入参雁距原值。
 * @property gooseWidth 入参雁宽原值。
 * @property overlapped 相邻是否重叠：雁距严格小于雁宽。
 * @property suggestedGap 建议雁距：重叠时取雁宽（恰好相切），否则沿用原雁距。
 * @property clearance 余量 = 雁距 - 雁宽；负值即重叠余量。
 */
data class StepResult(
    val gooseGap: Int,
    val gooseWidth: Int,
    val overlapped: Boolean,
    val suggestedGap: Int,
    val clearance: Int,
)

/** 事件封闭集合：壳层发动作，雁距规则收口在 [GoosestepHost]。 */
sealed interface StepEvent {

    /** 按雁距与雁宽测算；任一为负落 Failed，雁宽或雁距为零落 Empty。 */
    data class Step(
        val gooseGap: Int,
        val gooseWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 间距合规；OVERLAP 相邻重叠；WIDTH_ZERO 雁宽为零；GAP_ZERO 雁距为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    OVERLAP,
    WIDTH_ZERO,
    GAP_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 间距合规；Degraded 相邻重叠；Empty 雁宽或雁距为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
