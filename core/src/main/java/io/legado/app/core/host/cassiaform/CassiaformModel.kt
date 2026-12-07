package io.legado.app.core.host.cassiaform

/**
 * 木犀纹压印花粒配比模型：花粒数与花径推每粒步距、簇径与是否过密，纯 JVM 纯整数。
 *
 * 为什么步距取整数分度：落刀按整格分度，小数步距无法转成刻模档位，故一律整数商。
 */

/** 配比归因：READY 配比正常；TOO_DENSE 步距小于花径过密；COUNT_ZERO 粒数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    TOO_DENSE,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 花粒配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落木犀粒纹。
 * @property seedCount 花粒数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perSeedStep 每粒步距（分度）= 基准分度 / 粒数（整数商）。
 * @property clusterDiameter 簇径 = 花径 + 步距 ×（粒数 - 1）。
 * @property tooDense 是否过密（步距 < 花径）。
 * @property baseSpan 分度基准（常量 360）。
 * @property advisedCount 建议粒数：过密时按花径反推，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val seedCount: Int,
    val flowerDiameter: Int,
    val perSeedStep: Int,
    val clusterDiameter: Int,
    val tooDense: Boolean,
    val baseSpan: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花粒规则收口在 [CassiaformHost]。 */
sealed interface FormEvent {

    /** 按粒数、花径配比；负值落 Failed，粒数/花径为零落 Empty，过密布 Degraded。 */
    data class Inspect(
        val seedCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；TOO_DENSE 过密；COUNT_ZERO 粒数为零；DIAMETER_ZERO 花径为零；INVALID 非法。 */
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
