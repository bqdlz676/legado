package io.legado.app.core.host.readingbell

import io.legado.app.core.host.readingbell.BellSpec
import io.legado.app.core.host.readingbell.BellState
import io.legado.app.core.host.readingbell.ReadingbellEvent
import io.legado.app.core.host.readingbell.ReadingbellMark
import io.legado.app.core.host.readingbell.ReadingbellStage
import io.legado.app.core.host.readingbell.ReadingbellStats

/**
 * 阅读铃状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间隔钳制、敲铃与
 * 回绕规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① intervalMin 钳到 [5, 120]，越界计 clamped。
 * - ② 静音时 Ring 被拒，计 rejected。
 * - ③ Ring 成功 rings+1，nextAtMin = rings × intervalMin，超 24×60 回绕计 wrapped。
 * - ④ 间隔变化时 nextAtMin 按比例重算，计 remapped。
 * - ⑤ 同一时刻重复 Ring（rings 未变）幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / wrapped / remapped）/ Empty（未设间隔）/ Failed。
 */
class ReadingbellHost {

    private companion object {
        /** 间隔下限分钟（判据①）。 */
        const val INTERVAL_MIN = 5

        /** 间隔上限分钟（判据①）。 */
        const val INTERVAL_MAX = 120

        /** 一日分钟数 24×60（判据③）。 */
        const val DAY_MINUTES = 24 * 60
    }

    /** 当前铃快照（不可变，外部只读）；未设间隔时间隔为 0。 */
    var state: BellState = BellState(BellSpec(intervalMin = 0, muted = false), rings = 0, nextAtMin = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbellStage = ReadingbellStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbellMark = ReadingbellMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbellStats = ReadingbellStats.Empty
        private set

    /** 当前间隔分钟；0 表示未设间隔（判据⑥）。 */
    private var intervalMin: Int = 0

    /** 当前静音态（判据②）。 */
    private var muted: Boolean = false

    /** 累计成功敲铃次数（判据③）。 */
    private var rings: Int = 0

    /** 下一铃时刻（分钟，判据③）。 */
    private var nextAtMin: Int = 0

    /** 是否已设过间隔；未设落 Empty（判据⑥）。 */
    private var intervalSet: Boolean = false

    /** 上一次敲铃后未再被其他事件打断：用于同一时刻重复敲铃去抖（判据⑤）。 */
    private var ringPending: Boolean = false

    /** 降级置位：发生过 clamped / wrapped / remapped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbellEvent): BellState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbellEvent.SetInterval -> onSetInterval(event.minutes)
            is ReadingbellEvent.SetMuted -> onSetMuted(event.muted)
            is ReadingbellEvent.Ring -> onRing()
            is ReadingbellEvent.Reset -> onReset()
        }
    }

    private fun onSetInterval(n: Int): BellState {
        if (stage == ReadingbellStage.Failed) {
            return reject()
        }
        val clamped = n < INTERVAL_MIN || n > INTERVAL_MAX
        intervalMin = n.coerceIn(INTERVAL_MIN, INTERVAL_MAX)
        intervalSet = true
        ringPending = false

        // 判据④：已有铃次时，下一铃时刻按新间隔比例重算。
        if (rings > 0) {
            stats = stats.copy(remappedCount = stats.remappedCount + 1)
            val raw = rings * intervalMin
            if (raw > DAY_MINUTES) {
                nextAtMin = raw % DAY_MINUTES
                degraded = true
                stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            } else {
                nextAtMin = raw
            }
        } else {
            nextAtMin = 0
        }

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingbellMark.CLAMPED
        } else {
            lastMark = ReadingbellMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMuted(flag: Boolean): BellState {
        if (stage == ReadingbellStage.Failed) {
            return reject()
        }
        muted = flag
        ringPending = false
        lastMark = ReadingbellMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onRing(): BellState {
        if (stage == ReadingbellStage.Failed) {
            return reject()
        }
        // 未设间隔不敲铃。
        if (!intervalSet) {
            return reject()
        }
        // 判据②：静音时 Ring 被拒。
        if (muted) {
            return reject()
        }
        // 判据⑤：同一时刻重复敲铃，rings 未变，幂等不改状态。
        if (ringPending) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbellMark.IDEMPOTENT
            return publish()
        }

        rings += 1
        val raw = rings * intervalMin
        if (raw > DAY_MINUTES) {
            nextAtMin = raw % DAY_MINUTES
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            lastMark = ReadingbellMark.WRAPPED
        } else {
            nextAtMin = raw
            lastMark = ReadingbellMark.PLAIN
        }
        ringPending = true
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BellState {
        intervalMin = 0
        muted = false
        rings = 0
        nextAtMin = 0
        intervalSet = false
        ringPending = false
        degraded = false
        stage = ReadingbellStage.Empty
        reason = null
        lastMark = ReadingbellMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbellStage.Failed) {
            return
        }
        stage = when {
            !intervalSet -> ReadingbellStage.Empty
            degraded -> ReadingbellStage.Degraded
            else -> ReadingbellStage.Ready
        }
    }

    private fun reject(): BellState {
        lastMark = ReadingbellMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): BellState {
        state = BellState(
            spec = BellSpec(intervalMin = intervalMin, muted = muted),
            rings = rings,
            nextAtMin = nextAtMin,
        )
        return state
    }
}
