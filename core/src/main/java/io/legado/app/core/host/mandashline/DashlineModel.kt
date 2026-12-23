package io.legado.app.core.host.mandashline

/**
 * 书口描墨线：虚线段模型（纯 JVM 整数，不持有平台 / UI 类型，不读系统时钟）。
 *
 * 适用条件：视觉侧只发配置事件，本包只产出不可变快照；类型包内独立声明，
 * 不与其他 mandash 包互相 import。
 */

/**
 * 一条墨线的描线参数：lineLength 为线总长，dashLen 为单段实线长，gapLen 为段间间隙长。
 * 负值在 Host 侧判 Failed，零值按空态 / 非法口径分别处置。
 */
data class DashlineInput(
    val lineLength: Int,
    val dashLen: Int,
    val gapLen: Int,
)

/**
 * 描线结论快照：segmentCount 虚线段数；lastPadded 末段是否补齐到整段；
 * solidTotal 实线总长；remainder 末段余长（整周期之外的残长）；nowMs 由入参带入。
 */
data class DashlineState(
    val segmentCount: Int,
    val lastPadded: Boolean,
    val solidTotal: Int,
    val remainder: Int,
    val nowMs: Long,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface DashlineEvent {
    /** 按参数计算一条虚线的段数与实线长。 */
    data class Configure(
        val lineLength: Int,
        val dashLen: Int,
        val gapLen: Int,
        val nowMs: Long,
    ) : DashlineEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : DashlineEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[PADDED] 末段补齐到整段；[SHORT_TAIL] 末段不足整段；
 * [REJECTED] Failed 状态下拒收；[FAILED] 参数非法判失败。
 */
enum class DashlineMark {
    PLAIN,
    PADDED,
    SHORT_TAIL,
    REJECTED,
    FAILED,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 末段过短或间隙为零；
 * [Empty] 线长为零或尚未配置；[Failed] 参数非法（负值 / 段长为零）。
 */
enum class DashlineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
