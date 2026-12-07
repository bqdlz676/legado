package io.legado.app.core.host.syncclock

/** 对齐结果快照（不可变，外部只读）。 */
data class ClockState(
    val aligned: Boolean,
    val correctedMs: Long,
    val lowerBoundMs: Long,
    val upperBoundMs: Long,
    val offsetMs: Long,
    val bandMs: Long,
)

/** 时钟对齐事件封闭集合：偏移修正与可信区间收口在 [SyncclockHost]。 */
sealed interface ClockEvent {

    /** 用设备自报时刻与测得偏移对齐；toleranceMs 为可容忍偏移上限；nowMs 口径入参。 */
    data class Align(
        val deviceNowMs: Long,
        val offsetMs: Long,
        val toleranceMs: Long,
        val nowMs: Long,
    ) : ClockEvent

    data class Fail(val reason: String) : ClockEvent

    data object Reset : ClockEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ClockMark { PLAIN, ALIGNED, DRIFTED, INVALID, EMPTY, FAILED }

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ClockStage { Ready, Degraded, Empty, Failed }
