package io.legado.app.core.host.readinghourglass

import io.legado.app.core.host.readinghourglass.HourglassSpec
import io.legado.app.core.host.readinghourglass.HourglassState
import io.legado.app.core.host.readinghourglass.ReadinghourglassEvent
import io.legado.app.core.host.readinghourglass.ReadinghourglassMark
import io.legado.app.core.host.readinghourglass.ReadinghourglassStage
import io.legado.app.core.host.readinghourglass.ReadinghourglassStats

/**
 * 阅读沙漏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拒入 / 钳制 /
 * 末段提示规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① totalMin ≤ 0 沙漏不可用，此时 Drain 被拒计 rejected。
 * - ② Drain 的 min ≤ 0 被拒计 rejected。
 * - ③ elapsedMin 钳到 [0, totalMin]，越界计 clamped。
 * - ④ topRatio = (total - elapsed)/total、bottomRatio = elapsed/total，两者之和恒 1。
 * - ⑤ topRatio < 0.15 进入末段提示计 nearlyOut。
 * - ⑥ 四态 Ready / Degraded（有 clamped / nearlyOut）/ Empty（未设总时长）/ Failed。
 */
class ReadinghourglassHost {

    private companion object {
        /** 未设总时长的内部标记值。 */
        const val TOTAL_UNSET = 0

        /** 末段提示阈值：上半沙量低于此值进入末段（判据⑤）。 */
        const val NEARLY_OUT_RATIO = 0.15f
    }

    /** 当前沙漏快照（不可变，外部只读）。 */
    var state: HourglassState = HourglassState(
        spec = HourglassSpec(totalMin = TOTAL_UNSET, elapsedMin = TOTAL_UNSET),
        topRatio = 0f,
        bottomRatio = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinghourglassStage = ReadinghourglassStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinghourglassMark = ReadinghourglassMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinghourglassStats = ReadinghourglassStats.Empty
        private set

    /** 当前总时长（分钟）；0 表示未设。 */
    private var totalMin: Int = TOTAL_UNSET

    /** 当前已读时长（分钟）。 */
    private var elapsedMin: Int = TOTAL_UNSET

    /** 降级置位：发生过 clamped / nearlyOut 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinghourglassEvent): HourglassState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinghourglassEvent.SetTotal -> onSetTotal(event.n)
            is ReadinghourglassEvent.Drain -> onDrain(event.min)
            ReadinghourglassEvent.Reset -> onReset()
        }
    }

    private fun onSetTotal(n: Int): HourglassState {
        if (stage == ReadinghourglassStage.Failed) {
            return reject()
        }
        if (n <= TOTAL_UNSET) {
            return reject()
        }

        totalMin = n
        val clamped = elapsedMin > totalMin
        if (clamped) {
            elapsedMin = totalMin
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadinghourglassMark.CLAMPED
        } else {
            lastMark = ReadinghourglassMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDrain(min: Int): HourglassState {
        if (stage == ReadinghourglassStage.Failed) {
            return reject()
        }
        if (totalMin <= TOTAL_UNSET) {
            return reject()
        }
        if (min <= TOTAL_UNSET) {
            return reject()
        }

        val rawElapsed = elapsedMin + min
        val clamped = rawElapsed > totalMin
        elapsedMin = rawElapsed.coerceIn(0, totalMin)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        val top = topRatioOf()
        val nearlyOut = top < NEARLY_OUT_RATIO
        if (nearlyOut) {
            degraded = true
            stats = stats.copy(nearlyOutCount = stats.nearlyOutCount + 1)
        }

        lastMark = when {
            clamped -> ReadinghourglassMark.CLAMPED
            nearlyOut -> ReadinghourglassMark.NEARLYOUT
            else -> ReadinghourglassMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun topRatioOf(): Float {
        if (totalMin <= TOTAL_UNSET) {
            return 0f
        }
        return (totalMin - elapsedMin).toFloat() / totalMin.toFloat()
    }

    private fun bottomRatioOf(): Float {
        if (totalMin <= TOTAL_UNSET) {
            return 0f
        }
        return elapsedMin.toFloat() / totalMin.toFloat()
    }

    private fun onReset(): HourglassState {
        totalMin = TOTAL_UNSET
        elapsedMin = TOTAL_UNSET
        degraded = false
        stage = ReadinghourglassStage.Empty
        reason = null
        lastMark = ReadinghourglassMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinghourglassStage.Failed) {
            return
        }
        stage = when {
            totalMin <= TOTAL_UNSET -> ReadinghourglassStage.Empty
            degraded -> ReadinghourglassStage.Degraded
            else -> ReadinghourglassStage.Ready
        }
    }

    private fun reject(): HourglassState {
        lastMark = ReadinghourglassMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): HourglassState {
        state = HourglassState(
            spec = HourglassSpec(totalMin = totalMin, elapsedMin = elapsedMin),
            topRatio = topRatioOf(),
            bottomRatio = bottomRatioOf(),
        )
        return state
    }
}
