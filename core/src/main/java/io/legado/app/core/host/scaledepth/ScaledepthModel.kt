package io.legado.app.core.host.scaledepth

/**
 * 鳞纹压深装配模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明压深结果与事件封闭集合，不引用其他 host 包。
 * 主题：压深与鳞厚推出起伏高、过深判定与建议压深；尺寸一律 Int，
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/**
 * 压深评估结果（不可变，外部只读；全部整数，禁 null）。
 *
 * @property pressDepth 压深（入参原值）。
 * @property scaleThickness 鳞厚（入参原值）。
 * @property reliefHeight 起伏高（取压深原值）。
 * @property margin 鳞厚剩余余量。
 * @property percent 压深占鳞厚的百分比（向下取整）。
 * @property tooDeep 是否过深：压深 > 鳞厚的 3/4。
 * @property suggestedDepth 建议压深；过深时回收到鳞厚 3/4。
 */
data class DepthResult(
    val pressDepth: Int,
    val scaleThickness: Int,
    val reliefHeight: Int,
    val margin: Int,
    val percent: Int,
    val tooDeep: Boolean,
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层把压深参数换算成事件，迁移收口在 [ScaledepthHost]。 */
sealed interface DepthEvent {

    /** 一次压深评估：压深、鳞厚，nowMs 入参代替系统钟。 */
    data class Measure(
        val pressDepth: Int,
        val scaleThickness: Int,
        val nowMs: Long,
    ) : DepthEvent

    /** 复位到空评估（累计统计不清零）。 */
    data object Reset : DepthEvent
}

/** 最近一条事件处置标记。 */
enum class DepthMark {
    READY,
    TOO_DEEP,
    DEPTH_ZERO,
    THICK_ZERO,
    THROUGH,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 压深在安全区间；
 * - [Degraded] 压深超过鳞厚 3/4，需要回收；
 * - [Empty] 压深或鳞厚为零；
 * - [Failed] 压深压穿鳞厚，或入参非法。
 */
sealed interface DepthStage {

    data object Ready : DepthStage

    data object Degraded : DepthStage

    data object Empty : DepthStage

    data object Failed : DepthStage
}
