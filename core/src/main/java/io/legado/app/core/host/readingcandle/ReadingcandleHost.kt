package io.legado.app.core.host.readingcandle

import io.legado.app.core.host.readingcandle.CandleSpec
import io.legado.app.core.host.readingcandle.CandleState
import io.legado.app.core.host.readingcandle.ReadingcandleEvent
import io.legado.app.core.host.readingcandle.ReadingcandleMark
import io.legado.app.core.host.readingcandle.ReadingcandleStage
import io.legado.app.core.host.readingcandle.ReadingcandleStats

/**
 * 读数烛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，燃烧规则收口在
 * 本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① totalMinutes ≤ 0 蜡烛不可用，Burn 被拒计 rejected。
 * - ② burnedMinutes 钳到 [0, totalMinutes]，越界计 clamped。
 * - ③ remainingRatio = (total − burned) / total，恒在 [0, 1]。
 * - ④ remainingRatio < 0.1 时 nearlyOut=true，计 nearly。
 * - ⑤ Burn 传入 ≤ 0 被拒计 rejected。
 * - ⑥ 四态 Ready / Degraded（clamped / nearly）/ Empty（未设总时长）/ Failed。
 */
class ReadingcandleHost {

    private companion object {
        /** 将尽比例阈值：剩余一成（判据④）。 */
        const val NEARLY_RATIO = 0.1f
    }

    /** 当前蜡烛快照（不可变，外部只读）。 */
    var state: CandleState = CandleState(spec = CandleSpec(0, 0), remainingRatio = 1f, nearlyOut = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcandleStage = ReadingcandleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcandleMark = ReadingcandleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcandleStats = ReadingcandleStats.Empty
        private set

    /** 当前总时长分钟；null 表示未设（Empty）。 */
    private var total: Int? = null

    /** 已燃分钟。 */
    private var burned: Int = 0

    /** 上一帧将尽标志：合取派生标记只在 false→true 跃迁时计一次，用于边沿触发。 */
    private var wasNearly: Boolean = false

    /** 降级置位：发生过 clamped / nearly 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcandleEvent): CandleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcandleEvent.SetTotal -> onSetTotal(event.n)
            is ReadingcandleEvent.Burn -> onBurn(event.minutes)
            is ReadingcandleEvent.Reset -> onReset()
        }
    }

    private fun onSetTotal(n: Int): CandleState {
        if (stage == ReadingcandleStage.Failed) {
            return reject()
        }
        if (n <= 0) {
            return reject()
        }
        total = n
        val clamped = burned > n
        if (clamped) {
            burned = n
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        commitNearlyTransition()
        lastMark = when {
            currentNearly() -> ReadingcandleMark.NEARLY
            clamped -> ReadingcandleMark.CLAMPED
            else -> ReadingcandleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onBurn(minutes: Int): CandleState {
        if (stage == ReadingcandleStage.Failed) {
            return reject()
        }
        val t = total
        if (t == null) {
            return reject()
        }
        if (minutes <= 0) {
            return reject()
        }
        val rawBurned = burned + minutes
        val clamped = rawBurned > t
        burned = rawBurned.coerceIn(0, t)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        commitNearlyTransition()
        lastMark = when {
            currentNearly() -> ReadingcandleMark.NEARLY
            clamped -> ReadingcandleMark.CLAMPED
            else -> ReadingcandleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CandleState {
        total = null
        burned = 0
        wasNearly = false
        degraded = false
        stage = ReadingcandleStage.Empty
        reason = null
        lastMark = ReadingcandleMark.PLAIN
        return publish()
    }

    /** 剩余比例：未设总时长时为 1；否则 (total − burned) / total，恒在 [0, 1]（判据③）。 */
    private fun remainingRatio(): Float {
        val t = total ?: return 1f
        return (t - burned).toFloat() / t.toFloat()
    }

    /**
     * 将尽由总时长与已燃分钟合取派生，不归任一 setter：只在 false→true 跃迁时计一次，
     * 两入口共用本段，避免同一将尽态被第二个字段事件重复累计。
     */
    private fun commitNearlyTransition() {
        val nearly = currentNearly()
        val became = nearly && !wasNearly
        if (became) {
            degraded = true
            stats = stats.copy(nearlyCount = stats.nearlyCount + 1)
        }
        wasNearly = nearly
    }

    /** 将尽判定：剩余比例低于一成（判据④）；未设总时长时不提示。 */
    private fun currentNearly(): Boolean {
        if (total == null) {
            return false
        }
        return remainingRatio() < NEARLY_RATIO
    }

    private fun refreshStage() {
        if (stage == ReadingcandleStage.Failed) {
            return
        }
        stage = when {
            total == null -> ReadingcandleStage.Empty
            degraded -> ReadingcandleStage.Degraded
            else -> ReadingcandleStage.Ready
        }
    }

    private fun reject(): CandleState {
        lastMark = ReadingcandleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CandleState {
        val t = total ?: 0
        state = CandleState(
            spec = CandleSpec(totalMinutes = t, burnedMinutes = burned),
            remainingRatio = remainingRatio(),
            nearlyOut = currentNearly(),
        )
        return state
    }
}
