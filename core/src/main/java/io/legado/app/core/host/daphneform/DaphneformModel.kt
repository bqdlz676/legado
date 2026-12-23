package io.legado.app.core.host.daphneform

/**
 * 瑞香纹压印花簇配比模型：花簇数与簇径推每花步距、簇内层数与是否过密，纯 JVM 纯整数。
 *
 * 为什么步距取整数分度：落刀按整格分度，小数步距无法转成刻模档位，故一律整数商。
 */

/** 配比归因：READY 配比正常；TOO_DENSE 步距小于簇径过密；COUNT_ZERO 簇数为零；DIAMETER_ZERO 簇径为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    TOO_DENSE,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 花簇配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落瑞香簇纹。
 * @property clusterCount 花簇数（入参原值）。
 * @property clusterDiameter 簇径（入参原值，兼作花径参照）。
 * @property perFlowerStep 每花步距（分度）= 基准分度 / 花簇数（整数商）。
 * @property layerCount 簇内层数 = 簇径 / 每花步距（整数商，步距为零时记零）。
 * @property tooDense 是否过密（步距 < 簇径）。
 * @property baseSpan 分度基准（常量 360）。
 * @property advisedCount 建议簇数：过密时按簇径反推，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val clusterDiameter: Int,
    val perFlowerStep: Int,
    val layerCount: Int,
    val tooDense: Boolean,
    val baseSpan: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花簇规则收口在 [DaphneformHost]。 */
sealed interface FormEvent {

    /** 按簇数、簇径配比；负值落 Failed，簇数/簇径为零落 Empty，过密布 Degraded。 */
    data class Inspect(
        val clusterCount: Int,
        val clusterDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；TOO_DENSE 过密；COUNT_ZERO 簇数为零；DIAMETER_ZERO 簇径为零；INVALID 非法。 */
enum class FormMark {
    READY,
    TOO_DENSE,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
