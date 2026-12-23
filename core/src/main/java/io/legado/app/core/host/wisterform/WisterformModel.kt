package io.legado.app.core.host.wisterform

/**
 * 紫藤纹压印·花串垂距包：花串数与串长推算每串垂距、串内朵距，判断是否过密，纯 JVM 纯整数。
 *
 * 为什么过密用垂距比对朵径：垂距不足一朵径，上下两串花相叠压，压印纹样糊成一片，故以垂距 < 朵径判过密。
 */

/** 花串归因：READY 排布疏朗；DENSE 过密；CLUSTER_ZERO 串数为零；LENGTH_INVALID 串长非法；INVALID 入参非法。 */
enum class FormReason {
    READY,
    DENSE,
    CLUSTER_ZERO,
    LENGTH_INVALID,
    INVALID,
}

/**
 * 花串排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 花串归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出紫藤纹。
 * @property clusterCount 花串数（入参原值）。
 * @property clusterLength 串长（入参原值，整数像素）。
 * @property flowerDiameter 朵径（常量基准，整数像素）。
 * @property hangDropPerCluster 每串垂距 = 串长 / 串数（整数商）。
 * @property intraFlowerGap 串内朵距 = 串长 / 每串朵数（整数商）。
 * @property overDense 是否过密（垂距严格小于朵径）。
 * @property advisedClusterCount 建议串数 = 串长 / 朵径（整数商，下限 1）。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val clusterLength: Int,
    val flowerDiameter: Int,
    val hangDropPerCluster: Int,
    val intraFlowerGap: Int,
    val overDense: Boolean,
    val advisedClusterCount: Int,
)

/** 事件封闭集合：壳层发动作，花串规则收口在 [WisterformHost]。 */
sealed interface FormEvent {

    /** 按串数、串长排布；负值落 Failed，串数为零或串长非法落 Empty。 */
    data class Inspect(
        val clusterCount: Int,
        val clusterLength: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 疏朗；DENSE 过密；CLUSTER_ZERO 串数为零；LENGTH_INVALID 串长非法；INVALID 入参非法。 */
enum class FormMark {
    READY,
    DENSE,
    CLUSTER_ZERO,
    LENGTH_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 疏朗；Degraded 过密；Empty 串数为零或串长非法；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
