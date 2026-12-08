package io.legado.app.core.host.readseal

import io.legado.app.core.host.readseal.ReadsealEvent
import io.legado.app.core.host.readseal.ReadsealMark
import io.legado.app.core.host.readseal.ReadsealStage
import io.legado.app.core.host.readseal.ReadsealState
import io.legado.app.core.host.readseal.ReadsealStats
import io.legado.app.core.host.readseal.SealDot

/**
 * 读印状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 章数 ≤0 不落印，计 rejected。
 * - ② 每 3 章一枚印，印位序号从 0 递增，总量 = ceil(章数/3)。
 * - ③ 带批注章节对应的印标 annotated=true，计 marked。
 * - ④ sealGap 钳到 [4, 24] dp，越界计 clamped。
 * - ⑤ 印位超过 40 枚只保留最后 40 枚，计 trimmed。
 * - ⑥ 四态 Ready / Degraded(有 marked/clamped/trimmed) / Empty(无章) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型。
 */
class ReadsealHost {

    private companion object {
        /** 每几章落一枚印（判据②）。 */
        const val CHAPTERS_PER_DOT = 3

        /** 印位上限：超出只保留最后 40 枚（判据⑤）。 */
        const val MAX_DOTS = 40

        /** 印距下限 dp（判据④）。 */
        const val GAP_MIN = 4f

        /** 印距上限 dp。 */
        const val GAP_MAX = 24f

        /** 兜底印距 dp。 */
        const val DEFAULT_GAP = 12f
    }

    /** 当前读印快照（不可变，外部只读）。 */
    var state: ReadsealState = ReadsealState(
        dots = emptyList(),
        sealGap = DEFAULT_GAP,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadsealStage = ReadsealStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadsealMark = ReadsealMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadsealStats = ReadsealStats.Empty
        private set

    /** 当前印位序列。 */
    private var dots: List<SealDot> = emptyList()

    /** 当前印距 dp。 */
    private var sealGap = DEFAULT_GAP

    /** 降级置位：发生过 marked / clamped / trimmed 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadsealEvent): ReadsealState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadsealEvent.DataReady -> onDataReady(event.chapters, event.annotatedCount)
            is ReadsealEvent.SetGap -> onSetGap(event.v)
            is ReadsealEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(chapters: Int, annotatedCount: Int): ReadsealState {
        if (stage == ReadsealStage.Failed) {
            return reject()
        }
        if (chapters <= 0) {
            // 判据①：无章不落印，清空印位。
            dots = emptyList()
            lastMark = ReadsealMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }
        val annotated = annotatedCount.coerceIn(0, chapters)
        val total = (chapters + CHAPTERS_PER_DOT - 1) / CHAPTERS_PER_DOT
        val rawDots = mutableListOf<SealDot>()
        for (i in 0 until total) {
            val marked = annotated > i * CHAPTERS_PER_DOT
            rawDots.add(SealDot(index = i, annotated = marked))
        }
        val markedDots = rawDots.count { it.annotated }
        val trimmed = rawDots.size > MAX_DOTS
        val kept = if (trimmed) rawDots.takeLast(MAX_DOTS) else rawDots
        dots = kept
        if (markedDots > 0) {
            degraded = true
            stats = stats.copy(markedCount = stats.markedCount + markedDots)
        }
        if (trimmed) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
        lastMark = when {
            trimmed -> ReadsealMark.TRIMMED
            markedDots > 0 -> ReadsealMark.MARKED
            else -> ReadsealMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(v: Float): ReadsealState {
        if (stage == ReadsealStage.Failed) {
            return reject()
        }
        if (!v.isFinite()) {
            return reject()
        }
        val clamped = v < GAP_MIN || v > GAP_MAX
        sealGap = v.coerceIn(GAP_MIN, GAP_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadsealMark.CLAMPED
        } else {
            lastMark = ReadsealMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ReadsealState {
        dots = emptyList()
        sealGap = DEFAULT_GAP
        degraded = false
        stage = ReadsealStage.Empty
        lastMark = ReadsealMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadsealStage.Failed) {
            return
        }
        stage = when {
            dots.isEmpty() -> ReadsealStage.Empty
            degraded -> ReadsealStage.Degraded
            else -> ReadsealStage.Ready
        }
    }

    private fun reject(): ReadsealState {
        lastMark = ReadsealMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ReadsealState {
        val next = ReadsealState(
            dots = dots,
            sealGap = sealGap,
        )
        state = next
        return next
    }
}
