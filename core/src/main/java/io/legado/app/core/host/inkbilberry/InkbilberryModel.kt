package io.legado.app.core.host.inkbilberry

/**
 * 墨点扩散半径时间曲线模型：给定 nowMs 与起点，算半径与衰减系数，禁止用系统钟。
 *
 * 适用条件：纯 JVM 纯数据，包间互不 import，类型包内独立声明；不持有平台 / UI 类型，
 * 时间一律由 `nowMs: Long` 入参带入，本包不读系统时钟，不取外部随机源。
 */

/**
 * 墨点种子：startMs 为落笔时刻（毫秒），bornRadius 为起笔半径，maxRadius 为扩散上限半径。
 */
data class BlotSeed(
    val startMs: Long,
    val bornRadius: Float,
    val maxRadius: Float,
)

/**
 * 扩散快照：radius 为当前半径，decay 为衰减系数（0–1，1 为未衰减），elapsedMs 为
 * nowMs 距起点的毫秒差；未播种时 radius / decay 为 0，elapsedMs 为 0。
 */
data class InkbilberryState(
    val seed: BlotSeed?,
    val radius: Float,
    val decay: Float,
    val elapsedMs: Long,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface InkbilberryEvent {
    /** 播种：记录起点与半径区间。 */
    data class Plant(
        val startMs: Long,
        val bornRadius: Float,
        val maxRadius: Float,
    ) : InkbilberryEvent

    /** 推进：传入外部 nowMs，按已播种种子换算半径与衰减。 */
    data class Grow(val nowMs: Long) : InkbilberryEvent

    /** 复位：回到未播种快照；累计统计不清零。 */
    data object Reset : InkbilberryEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 非有限半径 / 负时差 / 未播种被拒；[CLAMPED] 半径越界被钳；
 * [CLEARED] 复位清空。
 */
enum class InkbilberryMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    CLEARED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected / clamped；[Empty] 未播种；
 * [Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class InkbilberryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
