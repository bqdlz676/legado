package io.legado.app.core.host.skeletonpulse

import io.legado.app.core.host.skeletonpulse.PulseEvent
import io.legado.app.core.host.skeletonpulse.PulseState
import io.legado.app.core.host.skeletonpulse.SkeletonpulseStats
import io.legado.app.core.host.skeletonpulse.SkeletonpulseStatsRecorder

/** 周期长度下限（毫秒）；低于该值视为非法入参。 */
private const val MIN_PERIOD_MS: Long = 1L

/** 明暗比例上界：1000 对应最亮。 */
private const val RATIO_MAX: Int = 1000

/**
 * 脉冲相位显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 代替状态：相位正常、时钟回拨偏移、尚未装配、周期非法是四种分流，
 * 视觉层必须按态区分；空值不能表达"周期非法"。
 */
sealed interface PulseHostState {

    /** 相位齐备，比例可直接取用于渲染。 */
    data class Ready(
        val snapshot: PulseState,
    ) : PulseHostState

    /** 回执时刻早于相位零点（时钟回拨）；相位钳到 0，比例为 0。 */
    data class Degraded(
        val snapshot: PulseState,
    ) : PulseHostState

    /** 空闲态：尚未装配相位。 */
    data class Empty(
        val snapshot: PulseState,
    ) : PulseHostState

    /** 周期非法：携带可读原因码，等待下一次合法装配恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: PulseState,
    ) : PulseHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class PulseMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的相位态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class PulseResult(
    val state: PulseHostState,
    val mark: PulseMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [PulseHostState] 一一对应。 */
enum class PulseStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 脉冲相位状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [PulseEvent.Arm] 校验周期大于 0；记录零点与周期，按装配时刻算首帧比例。
 * - [PulseEvent.Tick] 用存储的零点与周期推进三角波；未装配被拦截。
 * - 三角波在一个周期内 0→1000→0，周期边界回到 0，跨周期连续不跳变。
 * - 回执早于零点落 Degraded；[PulseEvent.Reset] 复位且统计不清零。
 */
class SkeletonpulseHost {

    private var startMs: Long = 0L
    private var periodMs: Long = 0L
    private var ratio: Int = 0
    private var cycle: Long = 0L
    private var nowMs: Long = 0L
    private var armed: Boolean = false
    private var skew: Boolean = false
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: PulseHostState = PulseHostState.Empty(
        PulseState(0L, 0L, 0, 0L, 0L),
    )
    private val recorder = SkeletonpulseStatsRecorder()

    /** 投递一个相位事件，返回迁移回执。 */
    fun accept(event: PulseEvent): PulseResult {
        recorder.recordEvent()
        return when (event) {
            is PulseEvent.Arm -> onArm(event.startMs, event.periodMs, event.nowMs)
            is PulseEvent.Tick -> onTick(event.nowMs)
            is PulseEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): PulseHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): PulseStage = when (state) {
        is PulseHostState.Ready -> PulseStage.Ready
        is PulseHostState.Degraded -> PulseStage.Degraded
        is PulseHostState.Empty -> PulseStage.Empty
        is PulseHostState.Failed -> PulseStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SkeletonpulseStats = recorder.snapshot()

    private fun onArm(start: Long, period: Long, nowMsIn: Long): PulseResult {
        if (period < MIN_PERIOD_MS) {
            recorder.recordRejected()
            armed = false
            failed = true
            failureCode = "periodOutOfRange"
            nowMs = nowMsIn
            rebuild()
            return PulseResult(state, PulseMark.INVALID, failureCode)
        }
        startMs = start
        periodMs = period
        nowMs = nowMsIn
        failed = false
        failureCode = ""
        armed = true
        applyElapsed(nowMsIn)
        rebuild()
        return PulseResult(state, PulseMark.OK, "")
    }

    private fun onTick(nowMsIn: Long): PulseResult {
        if (!armed || failed) {
            recorder.recordRejected()
            return PulseResult(state, PulseMark.INVALID, "notArmed")
        }
        nowMs = nowMsIn
        applyElapsed(nowMsIn)
        recorder.recordTick()
        rebuild()
        return PulseResult(state, PulseMark.OK, "")
    }

    private fun onReset(): PulseResult {
        startMs = 0L
        periodMs = 0L
        ratio = 0
        cycle = 0L
        nowMs = 0L
        armed = false
        skew = false
        failed = false
        failureCode = ""
        rebuild()
        return PulseResult(state, PulseMark.OK, "")
    }

    private fun applyElapsed(nowMsIn: Long) {
        val elapsedRaw = nowMsIn - startMs
        if (elapsedRaw < 0L) {
            skew = true
            ratio = 0
            cycle = 0L
            return
        }
        skew = false
        val elapsed = elapsedRaw
        cycle = Math.floorDiv(elapsed, periodMs)
        val phase = elapsed.mod(periodMs)
        val half = periodMs / 2L
        ratio = if (half <= 0L) {
            0
        } else if (phase <= half) {
            (phase * RATIO_MAX / half).toInt()
        } else {
            ((periodMs - phase) * RATIO_MAX / half).toInt()
        }
        recorder.recordRatio(ratio)
    }

    private fun rebuild() {
        val snapshot = PulseState(startMs, periodMs, ratio, cycle, nowMs)
        val next = when {
            failed -> PulseHostState.Failed(failureCode, snapshot)
            !armed -> PulseHostState.Empty(snapshot)
            skew -> PulseHostState.Degraded(snapshot)
            else -> PulseHostState.Ready(snapshot)
        }
        state = next
    }
}
