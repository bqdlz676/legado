package io.legado.app.core.host.peonystep

/**
 * 牡丹纹压印·层径递降包：层数与层径递降（整数像素）推算每层瓣数、总瓣数，判断是否需限层。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 层径递降结果（全部整数，禁 null 兜底）。
 *
 * @property layerCount 入参层数原值。
 * @property baseDiameter 外层花径原值（整数像素）。
 * @property layerPetals 自外向内每层瓣数，第 i 层瓣数 = 该层径 / 瓣数单位（整数商）。
 * @property totalPetals 总瓣数 = 各层瓣数求和。
 * @property needLimitLayer 是否需限层（层数严格大于 3）。
 * @property advisedLayerCount 建议层数；需限层时钳到上限 3，否则沿用原层数。
 */
data class StepResult(
    val layerCount: Int,
    val baseDiameter: Int,
    val layerPetals: List<Int>,
    val totalPetals: Int,
    val needLimitLayer: Boolean,
    val advisedLayerCount: Int,
)

/** 事件封闭集合：壳层发动作，层径规则收口在 [PeonystepHost]。 */
sealed interface StepEvent {

    /** 按层数与外层花径递降排布；层数或花径为负落 Failed，层数为零或花径为零落 Empty。 */
    data class Inspect(
        val layerCount: Int,
        val baseDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空递降结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 层序成立；LIMIT 需限层；LAYER_ZERO 层数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    LIMIT,
    LAYER_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 层序成立；Degraded 需限层；Empty 层数为零或花径为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
