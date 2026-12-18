package io.legado.app.ui.map.replay.timeline

/**
 * 回放播放状态（MAP-REPLAY-01 断言：回放全流程可暂停 / 退出；退出回原文）。
 *
 * - Idle：尚未起播。
 * - Playing：播放中，tick 推进时钟。
 * - Paused：暂停，tick 不推进。
 * - Exited：已退出，产出回原文载荷。
 * - Unavailable：回放数据缺失 / 解析失败，不得伪装可播。
 */
enum class ReplayPlaybackState {
    Idle,
    Playing,
    Paused,
    Exited,
    Unavailable,
}

/**
 * 退出回放的回原文载荷。
 *
 * @param sourceRef 原文位置引用（章节 id / 书签锚点）；起播时传入，退出时原样带回，宿主据此跳回原文。
 */
data class ExitToSource(
    val sourceRef: String,
)

/**
 * 状态机动作结果。
 *
 * @param state 动作后的状态
 * @param exit 退出载荷；仅退出动作在可播态产出，其余动作为 null
 */
data class Transition(
    val state: ReplayPlaybackState,
    val exit: ExitToSource? = null,
)

/**
 * 回放状态机（纯 JVM，确定性，时钟由外部 tick 注入，不 sleep、不依赖系统时间）。
 *
 * 不变量（单测逐项把守）：
 * - 数据缺失 start 直接落 Unavailable，不进入 Playing，不记录起播。
 * - 仅 Playing 态 tick 推进；Paused / Exited / Unavailable / Idle 时钟不动。
 * - seek 仅在 Playing / Paused 生效；其余态安全忽略。
 * - 任意可播态 exit 到达 Exited 并带回回原文载荷；Unavailable 下 exit 安全忽略，不假退出。
 * - 重复 pause / exit 幂等：重复动作不报错、不翻转状态、不丢已有载荷。
 */
class ReplayStateMachine {

    /** 当前播放状态，外部只读。 */
    var state: ReplayPlaybackState = ReplayPlaybackState.Idle
        private set

    /** 当前回放时钟，毫秒；外部只读。 */
    var clockMs: Long = 0L
        private set

    private var timeline: ReplayTimeline? = null
    private var sourceRef: String? = null

    /**
     * 起播。
     *
     * @param timeline 时间轴；null 或不可用时落 Unavailable
     * @param sourceRef 原文位置引用，退出时带回；空白视为无载荷
     */
    fun start(timeline: ReplayTimeline?, sourceRef: String): Transition {
        if (timeline == null) {
            this.timeline = null
            this.sourceRef = null
            clockMs = 0L
            state = ReplayPlaybackState.Unavailable
            return Transition(state)
        }
        this.timeline = timeline
        this.sourceRef = sourceRef.ifBlank { null }
        clockMs = 0L
        state = ReplayPlaybackState.Playing
        return Transition(state)
    }

    /** 暂停：仅 Playing → Paused；其余态安全忽略，原样返回当前态。 */
    fun pause(): Transition {
        if (state == ReplayPlaybackState.Playing) {
            state = ReplayPlaybackState.Paused
        }
        return Transition(state)
    }

    /** 续播：仅 Paused → Playing；其余态安全忽略。 */
    fun resume(): Transition {
        if (state == ReplayPlaybackState.Paused) {
            state = ReplayPlaybackState.Playing
        }
        return Transition(state)
    }

    /**
     * 推进时钟：仅 Playing 态按 [advanceMs] 推进，并钳制在时间轴总时长内。
     * Paused / Exited / Unavailable / Idle 不推进。
     */
    fun tick(advanceMs: Long): Transition {
        if (state == ReplayPlaybackState.Playing && advanceMs > 0) {
            val duration = timeline?.durationMs ?: 0L
            clockMs = (clockMs + advanceMs).coerceIn(0L, duration)
        }
        return Transition(state)
    }

    /**
     * 跳转：仅 Playing / Paused 态生效，时钟钳制在 [0, 总时长]；状态保持不变。
     * 其余态安全忽略。
     */
    fun seek(timeMs: Long): Transition {
        if (state == ReplayPlaybackState.Playing || state == ReplayPlaybackState.Paused) {
            val duration = timeline?.durationMs ?: 0L
            clockMs = timeMs.coerceIn(0L, duration)
        }
        return Transition(state)
    }

    /**
     * 退出回放。
     *
     * 可播态（Playing / Paused / Idle）→ Exited，带回 [ExitToSource]；
     * Exited 重复退出幂等，载荷照旧带回；Unavailable 安全忽略，不假退出、不带载荷。
     */
    fun exit(): Transition {
        when (state) {
            ReplayPlaybackState.Unavailable -> return Transition(state)
            ReplayPlaybackState.Exited -> return Transition(state, exitPayload())
            else -> {
                state = ReplayPlaybackState.Exited
                return Transition(state, exitPayload())
            }
        }
    }

    private fun exitPayload(): ExitToSource? = sourceRef?.let { ExitToSource(it) }
}
