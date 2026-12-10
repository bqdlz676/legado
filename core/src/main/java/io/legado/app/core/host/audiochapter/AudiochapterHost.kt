package io.legado.app.core.host.audiochapter

import io.legado.app.core.host.audiochapter.ChapterEvent
import io.legado.app.core.host.audiochapter.ChapterMark
import io.legado.app.core.host.audiochapter.ChapterSpan
import io.legado.app.core.host.audiochapter.ChapterStage
import io.legado.app.core.host.audiochapter.ChapterState

/**
 * 章节切分状态机迁移器（纯 JVM，可单测；不读系统钟）。
 *
 * 迁移要点（对应派单判据）：
 * - 总时长按章节数均分：base = total / count，余数 rem = total % count；
 * - 余数前置：前 rem 章各补 1ms，其余章取 base；
 * - 相邻章首尾相接，末章尾界等于总时长；
 * - 非法（总时长为负或章节数非正）落 Failed，不改既有切片。
 */
class AudiochapterHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: ChapterState = ChapterState(emptyList(), 0L, 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ChapterStage = ChapterStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChapterMark = ChapterMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AudiochapterStats = AudiochapterStats.Empty
        private set

    /** 事件入口：均分切分与复位统一在此分派到私有迁移，外部不直接改内部切片表，保证均分余数口径收口一处。 */
    fun dispatch(event: ChapterEvent): ChapterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ChapterEvent.Split -> onSplit(event.totalMs, event.chapterCount)
            ChapterEvent.Reset -> onReset()
        }
    }

    private fun onSplit(totalMs: Long, count: Int): ChapterState {
        // Failed 一旦落定不被常规事件覆盖：保留既有切片、原因与提示。
        if (stage == ChapterStage.Failed) {
            return state
        }
        if (totalMs < 0L || count <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ChapterMark.INVALID
            lastHint = "invalid-split"
            stage = ChapterStage.Failed
            reason = "total duration non-negative and chapter count positive"
            return state
        }
        val countLong = count.toLong()
        val base = totalMs / countLong
        val rem = (totalMs % countLong).toInt()
        val spans = mutableListOf<ChapterSpan>()
        var cursor = 0L
        for (i in 0 until count) {
            val length = base + if (i < rem) 1L else 0L
            spans.add(ChapterSpan(index = i, startMs = cursor, endMs = cursor + length, lengthMs = length))
            cursor += length
        }
        state = ChapterState(spans, totalMs, count)
        stats = stats.copy(survivorsCount = spans.size)
        if (rem == 0) {
            stats = stats.copy(evenCount = stats.evenCount + 1)
            lastMark = ChapterMark.EVEN
        } else {
            stats = stats.copy(remainderCount = stats.remainderCount + 1)
            lastMark = ChapterMark.REMAINDER
        }
        reason = null
        lastHint = null
        refreshStage(rem)
        return state
    }

    private fun onReset(): ChapterState {
        state = ChapterState(emptyList(), 0L, 0)
        stage = ChapterStage.Empty
        reason = null
        lastMark = ChapterMark.PLAIN
        lastHint = null
        return state
    }

    /** 整除落 Ready，有余数修正落 Degraded；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(rem: Int) {
        if (stage == ChapterStage.Failed) return
        stage = if (rem == 0) ChapterStage.Ready else ChapterStage.Degraded
    }
}
