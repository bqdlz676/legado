package io.legado.app.core.host.osmanthform

/**
 * 桂花纹簇形排布模型：簇数与粒径推纵横步距、簇径与是否需减粒，纯 JVM 纯整数。
 *
 * 口径：簇数 N、粒径 g 均 ≥0，粒径必须 >0；行列按近方阵取整（r=ceil√N，c=ceil(N/r)）；
 * 簇径 = g×2；横步距 = g×r/c，纵步距 = g×c/r（整数商，除法前先判行列为零）；
 * 任一步距 < 粒径判粒距相压，需减粒。
 */

/** 排布归因：READY 排布正常；CLUSTER_ZERO 簇数为零；REDUCE 需减粒；INVALID 入参非法。 */
enum class FormReason {
    READY,
    CLUSTER_ZERO,
    REDUCE,
    INVALID,
}

/**
 * 排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出桂花簇形。
 * @property clusterCount 簇数（入参原值）。
 * @property grainSize 粒径（入参原值）。
 * @property rows 排布行数。
 * @property cols 排布列数。
 * @property clusterDiameter 簇径 = 粒径 × 2。
 * @property hStep 每粒横向步距（整数商）。
 * @property vStep 每粒纵向步距（整数商）。
 * @property reduceGrains 是否需减粒（任一步距 < 粒径）。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val grainSize: Int,
    val rows: Int,
    val cols: Int,
    val clusterDiameter: Int,
    val hStep: Int,
    val vStep: Int,
    val reduceGrains: Boolean,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [OsmanthformHost]。 */
sealed interface FormEvent {

    /** 按簇数、粒径排布；负值或粒径为零落 Failed，簇数为零落 Empty，需减粒落 Degraded。 */
    data class Inspect(
        val clusterCount: Int,
        val grainSize: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；CLUSTER_ZERO 簇数为零；REDUCE 需减粒；INVALID 入参非法。 */
enum class FormMark {
    READY,
    CLUSTER_ZERO,
    REDUCE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 需减粒；Empty 簇数为零；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
