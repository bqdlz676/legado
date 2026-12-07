package io.legado.app.core.host.lotusstep

/**
 * 莲纹压印·层径递降模型：层数与层径递降推每层瓣数、总瓣数与是否需限层，纯 JVM 纯整数。
 *
 * 为什么按层径线性递降：外层径大瓣多、内层径小瓣少，层径 = 基径 ×（层数 - 层序）/ 层数，
 * 全程整数商，不引入浮点比例。
 */

/** 层叠归因：READY 层数可叠；LAYER_ZERO 层数为零；LIMIT_NEEDED 需限层；INVALID 入参非法。 */
enum class StepReason {
    READY,
    LAYER_ZERO,
    LIMIT_NEEDED,
    INVALID,
}

/**
 * 层叠结论（全部整数，禁 null 兜底）。
 *
 * @property reason 层叠归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出莲纹层叠花面。
 * @property layerCount 层数（入参原值）。
 * @property baseDiameter 基径（入参原值）。
 * @property layerDiameters 自外向内每层递降层径。
 * @property layerPetals 自外向内每层瓣数。
 * @property totalPetals 各层瓣数合计。
 * @property needLimit 是否需限层（层数 >3）。
 * @property advisedLayers 建议层数上限。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val layerCount: Int,
    val baseDiameter: Int,
    val layerDiameters: List<Int>,
    val layerPetals: List<Int>,
    val totalPetals: Int,
    val needLimit: Boolean,
    val advisedLayers: Int,
)

/** 事件封闭集合：壳层发动作，层叠规则收口在 [LotusstepHost]。 */
sealed interface StepEvent {

    /** 按层数、基径收口；负值落 Failed，层数为零落 Empty，层数超 3 落 Degraded。 */
    data class Inspect(
        val layerCount: Int,
        val baseDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空层叠结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 可叠；LAYER_ZERO 层数为零；LIMIT_NEEDED 需限层；INVALID 入参非法。 */
enum class StepMark {
    READY,
    LAYER_ZERO,
    LIMIT_NEEDED,
    INVALID,
}

/** 宿主显式四态：Ready 层数可叠；Degraded 需限层；Empty 层数为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
