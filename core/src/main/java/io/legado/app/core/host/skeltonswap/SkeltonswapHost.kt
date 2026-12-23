package io.legado.app.core.host.skeltonswap

import io.legado.app.core.host.skeltonswap.SwapEvent
import io.legado.app.core.host.skeltonswap.SwapState
import io.legado.app.core.host.skeltonswap.SkeltonswapStats
import io.legado.app.core.host.skeltonswap.SkeltonswapStatsRecorder

/** 默认切换阈值：占比达到 800（即 80%）撤骨架。 */
private const val DEFAULT_THRESHOLD: Int = 800

/** 占比合法下界。 */
private const val RATIO_MIN: Int = 0

/** 占比合法上界。 */
private const val RATIO_MAX: Int = 1000

/**
 * 过渡显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 代替状态：进度正常、上报占比越界、尚未收到进度、原始文本不可解析
 * 是四种分流，视觉层必须按态区分；空值不能表达"占比越界"。
 */
sealed interface SwapHostState {

    /** 进度齐备，按阈值给出切换判断。 */
    data class Ready(
        val snapshot: SwapState,
    ) : SwapHostState

    /** 上报占比越界（小于 0 或大于 1000）；已钳制到合法区间。 */
    data class Degraded(
        val snapshot: SwapState,
        val rawRatio: Int,
    ) : SwapHostState

    /** 空闲态：尚未收到任何进度。 */
    data class Empty(
        val snapshot: SwapState,
    ) : SwapHostState

    /** 原始占比不可解析：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: SwapState,
    ) : SwapHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class SwapMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的过渡态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class SwapResult(
    val state: SwapHostState,
    val mark: SwapMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [SwapHostState] 一一对应。 */
enum class SwapStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 骨架到真内容过渡状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [SwapEvent.Progress] 把占比钳制到 0–1000；越界落 Degraded；达到阈值记一次切换。
 * - [SwapEvent.ProgressRaw] 解析整数；不可解析进入 Failed 并计 rejected。
 * - [SwapEvent.SetThreshold] 只接受 0–1000；越界被拦截，阈值不动。
 * - [SwapEvent.Reset] 复位且统计不清零。
 */
class SkeltonswapHost {

    private var loadedRatio: Int = 0
    private var fadeProgress: Int = 0
    private var shouldSwap: Boolean = false
    private var threshold: Int = DEFAULT_THRESHOLD
    private var nowMs: Long = 0L
    private var configured: Boolean = false
    private var degraded: Boolean = false
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: SwapHostState = SwapHostState.Empty(
        SwapState(0, 0, false, DEFAULT_THRESHOLD, 0L),
    )
    private val recorder = SkeltonswapStatsRecorder()

    /** 投递一个过渡事件，返回迁移回执。 */
    fun accept(event: SwapEvent): SwapResult {
        recorder.recordEvent()
        return when (event) {
            is SwapEvent.Progress -> onProgress(event.loadedRatio, event.nowMs)
            is SwapEvent.ProgressRaw -> onProgressRaw(event.ratioText, event.nowMs)
            is SwapEvent.SetThreshold -> onSetThreshold(event.threshold)
            is SwapEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): SwapHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): SwapStage = when (state) {
        is SwapHostState.Ready -> SwapStage.Ready
        is SwapHostState.Degraded -> SwapStage.Degraded
        is SwapHostState.Empty -> SwapStage.Empty
        is SwapHostState.Failed -> SwapStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SkeltonswapStats = recorder.snapshot()

    private fun onProgress(ratio: Int, nowMsIn: Long): SwapResult {
        configured = true
        failed = false
        failureCode = ""
        val clamped = ratio.coerceIn(RATIO_MIN, RATIO_MAX)
        loadedRatio = clamped
        fadeProgress = clamped
        nowMs = nowMsIn
        degraded = ratio < RATIO_MIN || ratio > RATIO_MAX
        if (degraded) {
            recorder.recordDegraded()
        }
        shouldSwap = loadedRatio >= threshold
        if (shouldSwap) {
            recorder.recordSwap()
        }
        rebuild(ratio)
        return SwapResult(state, SwapMark.OK, "")
    }

    private fun onProgressRaw(text: String, nowMsIn: Long): SwapResult {
        val parsed = text.trim().toIntOrNull()
        if (parsed == null) {
            recorder.recordRejected()
            failed = true
            failureCode = "unparseableRatio"
            nowMs = nowMsIn
            rebuild(loadedRatio)
            return SwapResult(state, SwapMark.INVALID, failureCode)
        }
        return onProgress(parsed, nowMsIn)
    }

    private fun onSetThreshold(value: Int): SwapResult {
        if (value < RATIO_MIN || value > RATIO_MAX) {
            recorder.recordRejected()
            return SwapResult(state, SwapMark.INVALID, "thresholdOutOfRange")
        }
        threshold = value
        shouldSwap = loadedRatio >= threshold
        rebuild(loadedRatio)
        return SwapResult(state, SwapMark.OK, "")
    }

    private fun onReset(): SwapResult {
        loadedRatio = 0
        fadeProgress = 0
        shouldSwap = false
        nowMs = 0L
        configured = false
        degraded = false
        failed = false
        failureCode = ""
        rebuild(loadedRatio)
        return SwapResult(state, SwapMark.OK, "")
    }

    private fun rebuild(rawRatio: Int) {
        val snapshot = SwapState(loadedRatio, fadeProgress, shouldSwap, threshold, nowMs)
        val next = when {
            failed -> SwapHostState.Failed(failureCode, snapshot)
            !configured -> SwapHostState.Empty(snapshot)
            degraded -> SwapHostState.Degraded(snapshot, rawRatio)
            else -> SwapHostState.Ready(snapshot)
        }
        state = next
    }
}
