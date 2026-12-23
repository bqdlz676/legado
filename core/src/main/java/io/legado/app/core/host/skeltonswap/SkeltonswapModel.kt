package io.legado.app.core.host.skeltonswap

/**
 * 骨架到真内容过渡只读快照：已加载占比、淡入进度、是否该切换、切换阈值、回执时刻。
 *
 * @param loadedRatio 已加载占比，钳制到 0–1000
 * @param fadeProgress 淡入进度，0–1000；与占比同口径
 * @param shouldSwap 占比达到阈值即应从骨架切到真内容
 * @param threshold 切换阈值（0–1000）；入参可改，默认 800
 * @param nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class SwapState(
    val loadedRatio: Int,
    val fadeProgress: Int,
    val shouldSwap: Boolean,
    val threshold: Int,
    val nowMs: Long,
)

/**
 * 过渡状态机输入事件封闭集合。
 *
 * 视觉层只把加载进度与阈值调整翻译成这些事件；占比钳制与切换口径全部收口在
 * [SkeltonswapHost]，渲染层不得自行判断何时撤骨架。
 */
sealed interface SwapEvent {

    /** 上报一次整数占比；越界值钳制并落 Degraded。 */
    data class Progress(
        val loadedRatio: Int,
        val nowMs: Long,
    ) : SwapEvent

    /** 上报原始占比文本；不可解析进入 Failed。 */
    data class ProgressRaw(
        val ratioText: String,
        val nowMs: Long,
    ) : SwapEvent

    /** 调整切换阈值；合法区间 0–1000，越界被拦截。 */
    data class SetThreshold(
        val threshold: Int,
    ) : SwapEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : SwapEvent
}
