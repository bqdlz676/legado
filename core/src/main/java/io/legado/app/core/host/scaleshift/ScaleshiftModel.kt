package io.legado.app.core.host.scaleshift

/**
 * 鳞纹错位装配模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明错位结果与事件封闭集合，不引用其他 host 包。
 * 主题：错位量与鳞径推出相邻行偏移、重叠判定与半数行数；尺寸一律 Int，
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/**
 * 相邻行错位结果（不可变，外部只读；全部整数，禁 null）。
 *
 * @property requestedOffset 原始错位量（入参原值）。
 * @property scaleDiameter 鳞径（入参原值）。
 * @property rowCount 总行数（入参原值）。
 * @property effectiveOffset 落在一个鳞径周期内的实际偏移。
 * @property halfRows 半数行数（向下取整）。
 * @property pairedRows 与半数行数配对的另一半行数。
 * @property overlap 实际偏移是否小于鳞径一半，相邻行鳞片横向重叠。
 * @property mirrorOffset 反向镜像偏移。
 * @property leadGap 距半鳞咬合线的余量。
 */
data class ShiftResult(
    val requestedOffset: Int,
    val scaleDiameter: Int,
    val rowCount: Int,
    val effectiveOffset: Int,
    val halfRows: Int,
    val pairedRows: Int,
    val overlap: Boolean,
    val mirrorOffset: Int,
    val leadGap: Int,
)

/** 事件封闭集合：壳层把错位参数换算成事件，迁移收口在 [ScaleshiftHost]。 */
sealed interface ShiftEvent {

    /** 一次错位装配：错位量、鳞径、总行数，nowMs 入参代替系统钟。 */
    data class Arrange(
        val staggerOffset: Int,
        val scaleDiameter: Int,
        val rowCount: Int,
        val nowMs: Long,
    ) : ShiftEvent

    /** 复位到空装配（累计统计不清零）。 */
    data object Reset : ShiftEvent
}

/** 最近一条事件处置标记。 */
enum class ShiftMark {
    READY,
    OVERLAP,
    DIAM_ZERO,
    ROW_ZERO,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 偏移落在咬合区间，不重叠；
 * - [Degraded] 偏移过小，相邻行鳞片横向重叠；
 * - [Empty] 鳞径或行数为零；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
sealed interface ShiftStage {

    data object Ready : ShiftStage

    data object Degraded : ShiftStage

    data object Empty : ShiftStage

    data object Failed : ShiftStage
}
