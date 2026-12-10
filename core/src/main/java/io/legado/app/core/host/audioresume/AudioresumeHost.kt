package io.legado.app.core.host.audioresume

import io.legado.app.core.host.audioresume.ResumeEvent
import io.legado.app.core.host.audioresume.ResumeMark
import io.legado.app.core.host.audioresume.ResumePoint
import io.legado.app.core.host.audioresume.ResumeStage
import io.legado.app.core.host.audioresume.ResumeState

/**
 * 续听点计算状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 位置越界钳到章内；本章读完且非末章跳到下一章起点；末章读完钳到章尾。
 */
class AudioresumeHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: ResumeState = ResumeState(
        point = ResumePoint(0, 0L, advanced = false),
        chapterCount = 0,
        chapterLengthMs = 0L,
        loaded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ResumeStage = ResumeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ResumeMark = ResumeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AudioresumeStats = AudioresumeStats.Empty
        private set

    /** 事件入口：载上下文、算续听点、复位统一在此分派到私有迁移，外部不直接改内部落点，保证越界钳制与跳章口径收口一处。 */
    fun dispatch(event: ResumeEvent): ResumeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ResumeEvent.LoadContext -> onLoadContext(event.chapterCount, event.chapterLengthMs)
            is ResumeEvent.Resume -> onResume(event.chapterIndex, event.lastPositionMs, event.playedMs)
            ResumeEvent.Reset -> onReset()
        }
    }

    private fun onLoadContext(count: Int, lengthMs: Long): ResumeState {
        if (count <= 0 || lengthMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ResumeMark.INVALID
            lastHint = "invalid-context"
            stage = ResumeStage.Failed
            reason = "chapter count must be positive and length must be non-negative"
            return state
        }
        state = state.copy(chapterCount = count, chapterLengthMs = lengthMs, loaded = true)
        reason = null
        lastMark = ResumeMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onResume(chapterIndex: Int, lastPositionMs: Long, playedMs: Long): ResumeState {
        if (!state.loaded) {
            lastMark = ResumeMark.EMPTY
            lastHint = "no-context"
            reason = "resume before context loaded"
            return state
        }
        if (chapterIndex < 0 || chapterIndex >= state.chapterCount ||
            playedMs < 0L
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ResumeMark.INVALID
            lastHint = "invalid-resume"
            stage = ResumeStage.Failed
            reason = "resume parameters out of range"
            return state
        }
        val length = state.chapterLengthMs
        val finished = playedMs >= length || lastPositionMs == length
        val nextIndex = chapterIndex + 1
        if (finished && nextIndex < state.chapterCount) {
            state = state.copy(point = ResumePoint(nextIndex, 0L, advanced = true))
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = ResumeMark.ADVANCED
            lastHint = "advanced-next"
        } else {
            val outOfBounds = lastPositionMs < 0L || lastPositionMs > length
            val offset = lastPositionMs.coerceIn(0L, length)
            state = state.copy(point = ResumePoint(chapterIndex, offset, advanced = false))
            if (outOfBounds) {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ResumeMark.CLAMPED
                lastHint = "position-clamped"
            } else {
                lastMark = ResumeMark.PLAIN
                lastHint = null
            }
        }
        reason = null
        refreshStage()
        return state
    }

    private fun onReset(): ResumeState {
        state = ResumeState(
            point = ResumePoint(0, 0L, advanced = false),
            chapterCount = 0,
            chapterLengthMs = 0L,
            loaded = false,
        )
        stage = ResumeStage.Empty
        reason = null
        lastMark = ResumeMark.PLAIN
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == ResumeStage.Failed) return
        stage = when {
            !state.loaded -> ResumeStage.Empty
            stats.clampedCount > 0 -> ResumeStage.Degraded
            else -> ResumeStage.Ready
        }
    }
}
