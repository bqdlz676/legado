package io.legado.app.core.host.skeletonpulse

/**
 * 脉冲相位只读快照：起始时刻、周期、明暗插值比例、已走周期数、回执时刻。
 *
 * @param startMs 相位零点入参；本包不读系统钟
 * @param periodMs 单个明暗周期长度（毫秒）；必须大于 0
 * @param ratio 明暗插值比例，整数 0–1000；0 最暗，1000 最亮
 * @param cycle 已走完的完整周期数；跨周期连续，不跳变
 * @param nowMs 回执时刻入参；只原样留痕
 */
data class PulseState(
    val startMs: Long,
    val periodMs: Long,
    val ratio: Int,
    val cycle: Long,
    val nowMs: Long,
)

/**
 * 脉冲相位状态机输入事件封闭集合。
 *
 * 视觉层只把时钟回执翻译成这些事件；三角波相位口径全部收口在
 * [SkeletonpulseHost]，渲染层不得自行算明暗。
 */
sealed interface PulseEvent {

    /** 装配相位零点与周期；周期非法进入 Failed。 */
    data class Arm(
        val startMs: Long,
        val periodMs: Long,
        val nowMs: Long,
    ) : PulseEvent

    /** 按新回执时刻推进相位；未装配被拦截。 */
    data class Tick(
        val nowMs: Long,
    ) : PulseEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : PulseEvent
}
