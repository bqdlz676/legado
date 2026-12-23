package io.legado.app.core.host.cassiastep

/**
 * 木犀纹压印簇距排布模型：簇数与本宽推每簇间距、末簇余宽与是否需减簇，纯 JVM 纯整数。
 *
 * 为什么间距取整数商：簇位按整格落刀，余宽单独留作末簇余量，小数间距无法转刻模档位。
 */

/** 排布归因：READY 排布正常；TOO_MANY 间距小于花径需减簇；COUNT_ZERO 簇数为零；WIDTH_ZERO 本宽为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    TOO_MANY,
    COUNT_ZERO,
    WIDTH_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 簇距排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排布木犀簇纹。
 * @property clusterCount 簇数（入参原值）。
 * @property sheetWidth 本宽（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perGap 每簇间距 =（本宽 - 花径）/ 簇数（整数商）。
 * @property tailRemain 末簇余宽 = 可布宽 - 间距 × 簇数。
 * @property needReduce 是否需减簇（间距 < 花径）。
 * @property advisedClusters 建议簇数：过密时按双花径反推，其余维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val sheetWidth: Int,
    val flowerDiameter: Int,
    val perGap: Int,
    val tailRemain: Int,
    val needReduce: Boolean,
    val advisedClusters: Int,
)

/** 事件封闭集合：壳层发动作，簇距规则收口在 [CassiastepHost]。 */
sealed interface StepEvent {

    /** 按簇数、本宽、花径排布；负值落 Failed，零值落 Empty，过密布 Degraded。 */
    data class Inspect(
        val clusterCount: Int,
        val sheetWidth: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；TOO_MANY 过密；COUNT_ZERO 簇数为零；WIDTH_ZERO 本宽为零；DIAMETER_ZERO 花径为零；INVALID 非法。 */
enum class StepMark {
    READY,
    TOO_MANY,
    COUNT_ZERO,
    WIDTH_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
