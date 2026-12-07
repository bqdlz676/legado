package io.legado.app.core.host.skeltonblank

import io.legado.app.core.host.skeltonblank.BlankSkipEvent
import io.legado.app.core.host.skeltonblank.BlankSkipState
import io.legado.app.core.host.skeltonblank.SkeltonblankStats
import io.legado.app.core.host.skeltonblank.SkeltonblankStatsRecorder

/** 耗时低于该值视为极速加载，直接跳过骨架。 */
private const val FAST_LIMIT_MS: Long = 150L

/** 临界带上界：[150, 200) 毫秒仍展示骨架但提示偏慢。 */
private const val BORDERLINE_END_MS: Long = 200L

/**
 * 跳过判定显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 代替状态：正常判定、临界偏慢、尚未评估、耗时非法是四种分流，
 * 视觉层必须按态区分；空值不能表达"耗时为负"这类非法回执。
 */
sealed interface BlankSkipHostState {

    /** 判定完成：跳过或正常展示骨架，均属稳态。 */
    data class Ready(
        val snapshot: BlankSkipState,
    ) : BlankSkipHostState

    /** 耗时落在临界带：仍展示骨架，但给偏慢提示。 */
    data class Degraded(
        val snapshot: BlankSkipState,
    ) : BlankSkipHostState

    /** 空闲态：尚未评估过任何场景。 */
    data class Empty(
        val snapshot: BlankSkipState,
    ) : BlankSkipHostState

    /** 耗时非法（负值）：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: BlankSkipState,
    ) : BlankSkipHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class BlankSkipMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的判定态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class BlankSkipResult(
    val state: BlankSkipHostState,
    val mark: BlankSkipMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [BlankSkipHostState] 一一对应。 */
enum class BlankSkipStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 骨架不适用场景判定状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - 耗时 < 150ms：极速加载，跳过骨架；其次缓存命中；再次离线读本地。
 * - 耗时落在 [150, 200)：临界偏慢，落 Degraded，仍展示骨架。
 * - 其余正常展示骨架；负耗时进入 Failed 并计 rejected。
 * - [BlankSkipEvent.Reset] 复位且统计不清零。
 */
class SkeltonblankHost {

    private var skip: Boolean = false
    private var reasonCode: String = ""
    private var copyKey: String = ""
    private var durationMs: Long = 0L
    private var nowMs: Long = 0L
    private var configured: Boolean = false
    private var degraded: Boolean = false
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: BlankSkipHostState = BlankSkipHostState.Empty(
        BlankSkipState(false, "", "", 0L, 0L),
    )
    private val recorder = SkeltonblankStatsRecorder()

    /** 投递一个判定事件，返回迁移回执。 */
    fun accept(event: BlankSkipEvent): BlankSkipResult {
        recorder.recordEvent()
        return when (event) {
            is BlankSkipEvent.Evaluate -> onEvaluate(event.durationMs, event.cacheHit, event.offline, event.nowMs)
            is BlankSkipEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): BlankSkipHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): BlankSkipStage = when (state) {
        is BlankSkipHostState.Ready -> BlankSkipStage.Ready
        is BlankSkipHostState.Degraded -> BlankSkipStage.Degraded
        is BlankSkipHostState.Empty -> BlankSkipStage.Empty
        is BlankSkipHostState.Failed -> BlankSkipHostState.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SkeltonblankStats = recorder.snapshot()

    private fun onEvaluate(duration: Long, cacheHit: Boolean, offline: Boolean, nowMsIn: Long): BlankSkipResult {
        if (duration < 0L) {
            recorder.recordRejected()
            failed = true
            failureCode = "negativeDuration"
            nowMs = nowMsIn
            rebuild()
            return BlankSkipResult(state, BlankSkipMark.INVALID, failureCode)
        }
        configured = true
        durationMs = duration
        nowMs = nowMsIn
        failed = false
        failureCode = ""
        degraded = false
        when {
            duration < FAST_LIMIT_MS -> {
                skip = true
                reasonCode = "fast_load"
                copyKey = "skeleton.skip.fast"
                recorder.recordFast()
                recorder.recordSkipped()
            }
            cacheHit -> {
                skip = true
                reasonCode = "cache_hit"
                copyKey = "skeleton.skip.cache"
                recorder.recordCache()
                recorder.recordSkipped()
            }
            offline -> {
                skip = true
                reasonCode = "offline"
                copyKey = "skeleton.skip.offline"
                recorder.recordOffline()
                recorder.recordSkipped()
            }
            duration < BORDERLINE_END_MS -> {
                skip = false
                reasonCode = "borderline"
                copyKey = "skeleton.hint.borderline"
                degraded = true
            }
            else -> {
                skip = false
                reasonCode = "show_skeleton"
                copyKey = ""
            }
        }
        rebuild()
        return BlankSkipResult(state, BlankSkipMark.OK, "")
    }

    private fun onReset(): BlankSkipResult {
        skip = false
        reasonCode = ""
        copyKey = ""
        durationMs = 0L
        nowMs = 0L
        configured = false
        degraded = false
        failed = false
        failureCode = ""
        rebuild()
        return BlankSkipResult(state, BlankSkipMark.OK, "")
    }

    private fun rebuild() {
        val snapshot = BlankSkipState(skip, reasonCode, copyKey, durationMs, nowMs)
        val next = when {
            failed -> BlankSkipHostState.Failed(failureCode, snapshot)
            !configured -> BlankSkipHostState.Empty(snapshot)
            degraded -> BlankSkipHostState.Degraded(snapshot)
            else -> BlankSkipHostState.Ready(snapshot)
        }
        state = next
    }
}
