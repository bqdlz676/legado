package io.legado.app.core.host.sfxqueue

import io.legado.app.core.host.sfxqueue.SfxEvent
import io.legado.app.core.host.sfxqueue.SfxKind
import io.legado.app.core.host.sfxqueue.SfxMark
import io.legado.app.core.host.sfxqueue.SfxRequest
import io.legado.app.core.host.sfxqueue.SfxStage
import io.legado.app.core.host.sfxqueue.SfxState
import io.legado.app.core.host.sfxqueue.SfxQueueStats
import kotlin.math.abs

/**
 * 音效触发队列状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 优先级表：CONFIRM / ERROR / SUCCESS = 2，PAGE_TURN / BUBBLE_POP / OPEN_BOOK /
 *   CLOSE_BOOK = 1，其余 = 0；
 * - 队列上限 [QUEUE_CAP]；超限丢档次最低者，同档次丢最旧；在播项不参与逐出；
 * - 节流窗口 [THROTTLE_MS]：同 kind 在窗口内重复只保留先到，新请求的 atMs 不覆盖旧值；
 *   时间一律用事件携带的 atMs 比较，不读系统时钟；
 * - 静音期新请求不入队；SetMuted(false) 后恢复；
 * - 插队只比较优先级：高于队首且高于在播项才插队首，否则排队尾；在播项不会被新请求打断；
 * - 单条播放时长按 kind 查表；Tick 超时结束该条并播下一条；
 * - 未知 kind（事件传 null）丢弃并记 Degraded；DataMissing 落 Failed。
 */
class SfxQueueHost {

    /** 当前队列快照（不可变，外部只读）。 */
    var state: SfxState = SfxState(queue = emptyList(), playing = null, muted = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SfxStage = SfxStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SfxMark = SfxMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SfxQueueStats = SfxQueueStats.Empty
        private set

    private val queue: MutableList<SfxRequest> = mutableListOf()
    private var playing: SfxRequest? = null
    private var playingStartedAtMs: Long = 0L
    private var muted: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SfxEvent): SfxState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SfxEvent.Enqueue -> onEnqueue(event.kind, event.atMs)
            is SfxEvent.Tick -> onTick(event.nowMs)
            is SfxEvent.SetMuted -> onSetMuted(event.muted)
            is SfxEvent.DataMissing -> onDataMissing(event.reason)
            SfxEvent.Reset -> onReset()
        }
    }

    private fun onEnqueue(kind: SfxKind?, atMs: Long): SfxState {
        if (stage == SfxStage.Failed) {
            lastMark = SfxMark.INVALID
            return refresh()
        }
        if (kind == null) {
            // 未知种类：不入队、不动在播，记 unknown 并进 Degraded。
            stats = stats.copy(unknownCount = stats.unknownCount + 1)
            stage = SfxStage.Degraded
            lastMark = SfxMark.UNKNOWN
            return refresh()
        }
        if (muted) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = SfxMark.SUPPRESSED
            return refresh()
        }
        val existing = queue.firstOrNull { it.kind == kind }
            ?: playing?.takeIf { it.kind == kind }
        if (existing != null && abs(atMs - existing.atMs) < THROTTLE_MS) {
            // 窗口内重复：保留先到，新 atMs 不生效。
            stats = stats.copy(throttledCount = stats.throttledCount + 1)
            lastMark = SfxMark.THROTTLED
            return refresh()
        }
        val priority = priorityOf(kind)
        val candidate = SfxRequest(kind = kind, atMs = atMs, priority = priority)
        val beatsHead = queue.isEmpty() || priority > queue.first().priority
        val currentPlaying = playing
        val beatsPlaying = currentPlaying == null || priority > currentPlaying.priority
        if (beatsHead && beatsPlaying) {
            queue.add(0, candidate)
        } else {
            queue.add(candidate)
        }
        evictOverflow()
        if (playing == null) {
            promoteHead()
        }
        lastMark = SfxMark.PLAIN
        resolveStage()
        return refresh()
    }

    private fun onTick(nowMs: Long): SfxState {
        if (stage == SfxStage.Failed) {
            lastMark = SfxMark.INVALID
            return refresh()
        }
        if (playing == null && queue.isNotEmpty()) {
            promoteHead()
        }
        val current = playing
        if (current != null) {
            val elapsed = nowMs - playingStartedAtMs
            if (elapsed >= durationOf(current.kind)) {
                stats = stats.copy(clippedCount = stats.clippedCount + 1)
                playing = null
                lastMark = SfxMark.CLIPPED
                if (queue.isNotEmpty()) {
                    promoteHead()
                }
            } else {
                lastMark = SfxMark.PLAIN
            }
        } else {
            lastMark = SfxMark.PLAIN
        }
        resolveStage()
        return refresh()
    }

    private fun onSetMuted(muted: Boolean): SfxState {
        this.muted = muted
        lastMark = SfxMark.PLAIN
        resolveStage()
        return refresh()
    }

    private fun onDataMissing(reason: String): SfxState {
        this.reason = reason
        stage = SfxStage.Failed
        lastMark = SfxMark.PLAIN
        return refresh()
    }

    private fun onReset(): SfxState {
        queue.clear()
        playing = null
        playingStartedAtMs = 0L
        muted = false
        reason = null
        stage = SfxStage.Empty
        lastMark = SfxMark.PLAIN
        return refresh()
    }

    /** 超限逐出：优先级最低；同档丢最旧（atMs 最小）；在播项不在队列内，天然受保护。 */
    private fun evictOverflow() {
        while (queue.size > QUEUE_CAP) {
            var victimIndex = 0
            var victim = queue[0]
            for (i in 1 until queue.size) {
                val item = queue[i]
                if (item.priority < victim.priority ||
                    (item.priority == victim.priority && item.atMs < victim.atMs)
                ) {
                    victimIndex = i
                    victim = item
                }
            }
            queue.removeAt(victimIndex)
            stats = stats.copy(droppedCount = stats.droppedCount + 1)
        }
    }

    private fun promoteHead() {
        val head = queue.removeAt(0)
        playing = head
        playingStartedAtMs = head.atMs
    }

    private fun resolveStage() {
        if (stage == SfxStage.Failed) return
        stage = when {
            stats.unknownCount > 0 -> SfxStage.Degraded
            queue.isEmpty() && playing == null -> SfxStage.Empty
            else -> SfxStage.Ready
        }
    }

    private fun refresh(): SfxState {
        state = SfxState(queue = queue.toList(), playing = playing, muted = muted)
        return state
    }

    private companion object {
        const val QUEUE_CAP = 3
        const val THROTTLE_MS = 120L

        fun priorityOf(kind: SfxKind): Int = when (kind) {
            SfxKind.CONFIRM,
            SfxKind.ERROR,
            SfxKind.SUCCESS -> 2

            SfxKind.PAGE_TURN,
            SfxKind.BUBBLE_POP,
            SfxKind.OPEN_BOOK,
            SfxKind.CLOSE_BOOK -> 1

            else -> 0
        }

        fun durationOf(kind: SfxKind): Int = when (kind) {
            SfxKind.PAGE_TURN -> 220
            SfxKind.BUBBLE_POP -> 180
            SfxKind.TAP -> 90
            else -> 300
        }
    }
}
