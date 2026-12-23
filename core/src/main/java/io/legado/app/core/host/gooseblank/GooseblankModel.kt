package io.legado.app.core.host.gooseblank

/**
 * 雁阵纹压印·空态收口包：雁数为零、阵角非法、雁宽为零三种空态，各自给出文案键与兜底建议。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 空态收口结果（全部字段非空，禁 null 兜底）。
 *
 * @property emptyKind 空态类别：0 非空态，1 雁数为零，2 阵角非法，3 雁宽为零。
 * @property copyKey 文案键，供壳层 i18n 查表；非空态为空串。
 * @property suggestion 兜底建议文案；非空态为空串。
 * @property gooseCount 入参雁数原值。
 * @property angleDeg 入参阵角原值。
 * @property gooseWidth 入参雁宽原值。
 */
data class BlankResult(
    val emptyKind: Int,
    val copyKey: String,
    val suggestion: String,
    val gooseCount: Int,
    val angleDeg: Int,
    val gooseWidth: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [GooseblankHost]。 */
sealed interface BlankEvent {

    /** 按雁数、阵角、雁宽巡检；雁数或雁宽为负落 Failed。 */
    data class Inspect(
        val gooseCount: Int,
        val angleDeg: Int,
        val gooseWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空巡检结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 参数齐备；SINGLE 单雁待补；COUNT_ZERO 雁数为零；ANGLE_INVALID 阵角非法；WIDTH_ZERO 雁宽为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    SINGLE,
    COUNT_ZERO,
    ANGLE_INVALID,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 参数齐备；Degraded 单雁不成阵；Empty 三种空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
