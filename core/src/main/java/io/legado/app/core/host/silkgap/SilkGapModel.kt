package io.legado.app.core.host.silkgap

/**
 * 绢面经纬密度差纯数据模型（纯 JVM 整数，东方美学·绢帛军图）。
 *
 * 本包收口经纬密度差与张力（0–1000）到变形度、是否起皱、建议张力；
 * 不持有 UI / 平台类型，不引用其他 host 包，时间一律由 nowMs 入参带入。
 */

/**
 * 疏密均衡规格（不可变，外部只读）。
 *
 * @property warpDensity 经线密度，单位根/寸；非负。
 * @property weftDensity 纬线密度，单位根/寸；非负。
 * @property tension 上机张力，区间 0–1000。
 */
data class GapSpec(
    val warpDensity: Int,
    val weftDensity: Int,
    val tension: Int,
)

/**
 * 疏密均衡快照（不可变，外部只读）。
 *
 * @property warpDensity 归一后的经线密度。
 * @property weftDensity 归一后的纬线密度。
 * @property diff 经纬密度差绝对值。
 * @property deformation 变形度标度（0–1000），= diff × tension / 1000。
 * @property wrinkled 密度差 > 300 即起皱。
 * @property suggestedTension 建议张力；差越大建议降得越低，钳回 0–1000。
 */
data class GapState(
    val warpDensity: Int,
    val weftDensity: Int,
    val diff: Int,
    val deformation: Int,
    val wrinkled: Boolean,
    val suggestedTension: Int,
)

/** 事件封闭集合：均衡侧发动作，计算规则收口在 [SilkGapHost]。 */
sealed interface SilkGapEvent {
    /** 设均衡规格；nowMs 为调用方带入的毫秒时间戳，Host 不取系统时钟。 */
    data class SetBalance(val spec: GapSpec, val nowMs: Long) : SilkGapEvent

    /** 复位到未设规格态；nowMs 同上。 */
    data class Reset(val nowMs: Long) : SilkGapEvent
}

/** 本包内收口标记：常规接受 / 非法输入 / 空态或 Failed 下被挡回。 */
enum class SilkGapMark {
    PLAIN,
    INVALID,
    REJECTED,
}

/** 宿主四态：Ready / Degraded（起皱）/ Empty（未设规格）/ Failed（越界输入）。 */
sealed interface SilkGapStage {
    data object Ready : SilkGapStage
    data object Degraded : SilkGapStage
    data object Empty : SilkGapStage
    data object Failed : SilkGapStage
}
