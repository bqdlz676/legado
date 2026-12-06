package io.legado.app.core.host.readinggable

import io.legado.app.core.host.readinggable.ReadinggableEvent
import io.legado.app.core.host.readinggable.ReadinggableMark
import io.legado.app.core.host.readinggable.ReadinggableStage
import io.legado.app.core.host.readinggable.ReadinggableStats
import io.legado.app.core.host.readinggable.GableSpec
import io.legado.app.core.host.readinggable.GableState

/**
 * 阅读山墙状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，山墙高与坐高钳制、
 * 余量折算与碰头判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gableHeightDp 钳到 [200, 600]，越界计 clamped。
 * - ② seatHeightDp 钳到 [40, 120]，越界计 clamped。
 * - ③ headroom = (gableHeightDp - seatHeightDp) / gableHeightDp，钳到 [0, 1]（负数钳 0）。
 * - ④ headroom < 0.35 时 bump=true，计 bump。
 * - ⑤ 同 gable+seat 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bump）/ Empty（未设山墙）/ Failed。
 */
class ReadinggableHost {

    private companion object {
        /** 山墙高下限（判据①）。 */
        const val GABLE_MIN = 200f

        /** 山墙高上限（判据①）。 */
        const val GABLE_MAX = 600f

        /** 坐高下限（判据②）。 */
        const val SEAT_MIN = 40f

        /** 坐高上限（判据②）。 */
        const val SEAT_MAX = 120f

        /** 余量上限（判据③）。 */
        const val HEADROOM_MAX = 1f

        /** 碰头阈值：余量低于该值判碰头（判据④）。 */
        const val BUMP_HEADROOM = 0.35f
    }

    /** 当前山墙快照（不可变，外部只读）。 */
    var state: GableState = GableState(
        spec = GableSpec(gableHeightDp = 0f, seatHeightDp = 0f),
        headroom = 0f,
        bump = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggableStage = ReadinggableStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggableMark = ReadinggableMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggableStats = ReadinggableStats.Empty
        private set

    /** 当前山墙高（已钳制）。 */
    private var gableHeightDp: Float = 0f

    /** 当前坐高（已钳制）。 */
    private var seatHeightDp: Float = 0f

    /** 是否已设山墙（判据⑥ Empty 口径）。 */
    private var gableKnown: Boolean = false

    /** 当前碰头标志（快照回读）。 */
    private var bump: Boolean = false

    /** 当前头顶余量（快照回读）。 */
    private var headroom: Float = 0f

    /** 上一条原始山墙高；用于判据⑤幂等比对。 */
    private var rawGable: Float? = null

    /** 上一条原始坐高；用于判据⑤幂等比对。 */
    private var rawSeat: Float? = null

    /** 降级置位：发生过 clamped / bump 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggableEvent): GableState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggableEvent.SetGable -> onSetGable(event.h)
            is ReadinggableEvent.SetSeat -> onSetSeat(event.h)
            ReadinggableEvent.Reset -> onReset()
        }
    }

    private fun onSetGable(h: Float): GableState {
        if (stage == ReadinggableStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("山墙高非有限值：$h")
            return state
        }
        gableKnown = true

        // 判据⑤：连续同山墙同坐高幂等，早退不改状态，避免重复累加碰头 / 钳制计数。
        val idempotent = rawGable != null && rawGable == h && rawSeat != null && rawSeat == seatHeightDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggableMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < GABLE_MIN || h > GABLE_MAX
        gableHeightDp = h.coerceIn(GABLE_MIN, GABLE_MAX)
        rawGable = h

        recomputeHeadroom()
        bump = headroom < BUMP_HEADROOM
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggableMark.CLAMPED
            }
            bump -> {
                degraded = true
                stats = stats.copy(bumpCount = stats.bumpCount + 1)
                lastMark = ReadinggableMark.BUMP
            }
            else -> lastMark = ReadinggableMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeat(h: Float): GableState {
        if (stage == ReadinggableStage.Failed) {
            return reject()
        }
        // 判据⑥：未设山墙时坐高动作被拒，快照保持 Empty。
        if (!gableKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("坐高非有限值：$h")
            return state
        }

        // 判据⑤：连续同坐高山墙同高幂等，早退不改状态。
        val idempotent = rawSeat != null && rawSeat == h && rawGable != null && rawGable == gableHeightDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggableMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < SEAT_MIN || h > SEAT_MAX
        seatHeightDp = h.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeat = h

        recomputeHeadroom()
        bump = headroom < BUMP_HEADROOM
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggableMark.CLAMPED
            }
            bump -> {
                degraded = true
                stats = stats.copy(bumpCount = stats.bumpCount + 1)
                lastMark = ReadinggableMark.BUMP
            }
            else -> lastMark = ReadinggableMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GableState {
        gableHeightDp = 0f
        seatHeightDp = 0f
        gableKnown = false
        bump = false
        headroom = 0f
        rawGable = null
        rawSeat = null
        degraded = false
        stage = ReadinggableStage.Empty
        reason = null
        lastMark = ReadinggableMark.PLAIN
        return publish()
    }

    /** 判据③：余量 = (山墙高 - 坐高) / 山墙高，钳到 [0, 1]，负数钳 0。 */
    private fun recomputeHeadroom() {
        val raw = (gableHeightDp - seatHeightDp) / gableHeightDp
        headroom = raw.coerceIn(0f, HEADROOM_MAX)
    }

    private fun refreshStage() {
        if (stage == ReadinggableStage.Failed) {
            return
        }
        stage = when {
            !gableKnown -> ReadinggableStage.Empty
            degraded -> ReadinggableStage.Degraded
            else -> ReadinggableStage.Ready
        }
    }

    private fun reject(): GableState {
        lastMark = ReadinggableMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinggableStage.Failed
        lastMark = ReadinggableMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): GableState {
        state = GableState(
            spec = GableSpec(gableHeightDp = gableHeightDp, seatHeightDp = seatHeightDp),
            headroom = headroom,
            bump = bump,
        )
        return state
    }
}
