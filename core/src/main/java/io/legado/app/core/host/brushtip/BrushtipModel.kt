package io.legado.app.core.host.brushtip

/**
 * 笔锋状态机模型：把落笔采样序列换算成笔迹宽度曲线与收笔回锋形态，纯 JVM 纯数据。
 *
 * 适用条件：视觉侧只发事件、本包只产出不可变快照；三包互不 import，类型包内独立声明，
 * 不持有任何平台 / Compose / UI 类型，也不读系统时钟。
 */

/**
 * 单次落笔采样：speed 为相对行笔速度（归一化前原始量），pressure 为压感（原始量）。
 */
data class StrokeSample(
    val speed: Float,
    val pressure: Float,
)

/**
 * 笔锋快照：samples 为当前笔道保留的采样序列（超容量裁最旧），width 为最近一帧笔迹
 * 宽度，taper 为收笔回锋值（仅 End 事件置位，未落笔 / 未收笔为 0）。
 */
data class BrushtipState(
    val samples: List<StrokeSample>,
    val width: Float,
    val taper: Float,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface BrushtipEvent {
    /** 起笔：开一条新笔道，清空既有采样。 */
    data object Begin : BrushtipEvent

    /** 行笔采样：当前速度与压感。 */
    data class Feed(val speed: Float, val pressure: Float) : BrushtipEvent

    /** 收笔：按末样本压感计算回锋值。 */
    data object End : BrushtipEvent

    /** 复位：回到未落笔快照；累计统计不清零。 */
    data object Reset : BrushtipEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 非有限样本丢弃；[CLAMPED] 速度 / 压感越界被钳；
 * [TRIMMED] 超容量丢最旧；[TAPERED] 收笔回锋已置位。
 */
enum class BrushtipMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    TRIMMED,
    TAPERED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected / clamped / trimmed；
 * [Empty] 未落笔；[Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class BrushtipStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
