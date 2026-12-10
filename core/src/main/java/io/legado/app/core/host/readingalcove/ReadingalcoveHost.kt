package io.legado.app.core.host.readingalcove

import io.legado.app.core.host.readingalcove.AlcoveSpec
import io.legado.app.core.host.readingalcove.AlcoveState
import io.legado.app.core.host.readingalcove.ReadingalcoveEvent
import io.legado.app.core.host.readingalcove.ReadingalcoveMark
import io.legado.app.core.host.readingalcove.ReadingalcoveStage
import io.legado.app.core.host.readingalcove.ReadingalcoveStats

/**
 * 阅读壁龛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛宽 / 坐具宽钳制与
 * 局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nicheWidthDp 钳到 [200, 800]，越界计 clamped。
 * - ② seatWidthDp 钳到 [160, 700]，越界计 clamped。
 * - ③ slack = (nicheWidthDp - seatWidthDp) / nicheWidthDp，钳到 [0, 1]，负数钳 0。
 * - ④ slack < 0.15 时 cramped=true，计 cramped。
 * - ⑤ 同 niche+seat 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设龛宽）/ Failed。
 */
class ReadingalcoveHost {

    private companion object {
        /** 龛宽下限（判据①）。 */
        const val NICHE_MIN = 200f

        /** 龛宽上限（判据①）。 */
        const val NICHE_MAX = 800f

        /** 坐具宽下限（判据②）。 */
        const val SEAT_MIN = 160f

        /** 坐具宽上限（判据②）。 */
        const val SEAT_MAX = 700f

        /** 局促余量阈值（判据④）：严格小于才局促。 */
        const val CRAMP_SLACK = 0.15f
    }

    /** 当前壁龛快照（不可变，外部只读）。 */
    var state: AlcoveState = AlcoveState(
        spec = AlcoveSpec(nicheWidthDp = NICHE_MIN, seatWidthDp = SEAT_MIN),
        slack = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingalcoveStage = ReadingalcoveStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingalcoveMark = ReadingalcoveMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingalcoveStats = ReadingalcoveStats.Empty
        private set

    /** 龛宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasNiche: Boolean = false

    /** 当前龛宽（钳制后）。 */
    private var niche: Float = NICHE_MIN

    /** 当前坐具宽（钳制后）。 */
    private var seat: Float = SEAT_MIN

    /** 上一条原始龛宽；用于判据⑤幂等比对。 */
    private var lastRawNiche: Float? = null

    /** 上一条原始坐具宽；用于判据⑤幂等比对。 */
    private var lastRawSeat: Float? = null

    /** 当前余量快照（回读字段；Reset 后归零）。 */
    private var slack: Float = 0f

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧局促状态：false→true 边沿累计，同一条记录不双计。 */
    private var wasCramped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingalcoveEvent): AlcoveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingalcoveEvent.SetNiche -> onSetNiche(event.w)
            is ReadingalcoveEvent.SetSeat -> onSetSeat(event.w)
            ReadingalcoveEvent.Reset -> onReset()
        }
    }

    private fun onSetNiche(w: Float): AlcoveState {
        if (stage == ReadingalcoveStage.Failed) {
            return reject()
        }
        if (!w.isFinite()) {
            return fail("龛宽非有限值：$w")
        }

        val clamped = w < NICHE_MIN || w > NICHE_MAX
        niche = w.coerceIn(NICHE_MIN, NICHE_MAX)
        hasNiche = true
        val idempotent = lastRawNiche != null && lastRawSeat != null &&
            lastRawSeat == seat && lastRawNiche == w
        lastRawNiche = w
        lastRawSeat = seat
        recomputeSlack()

        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            stats = stats.copy(successCount = stats.successCount + 1)
            lastMark = ReadingalcoveMark.IDEMPOTENT
            return publish()
        }
        val cramped = slack < CRAMP_SLACK
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingalcoveMark.CLAMPED
            }
            cramped && !wasCramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadingalcoveMark.CRAMPED
            }
            cramped -> lastMark = ReadingalcoveMark.CRAMPED
            else -> lastMark = ReadingalcoveMark.PLAIN
        }
        wasCramped = cramped
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeat(w: Float): AlcoveState {
        if (stage == ReadingalcoveStage.Failed) {
            return reject()
        }
        // 判据⑥：未设龛宽时坐具动作被拒，快照保持空态。
        if (!hasNiche) {
            return reject()
        }
        if (!w.isFinite()) {
            return fail("坐具宽非有限值：$w")
        }

        val clamped = w < SEAT_MIN || w > SEAT_MAX
        seat = w.coerceIn(SEAT_MIN, SEAT_MAX)
        val idempotent = lastRawNiche != null && lastRawSeat != null &&
            lastRawNiche == niche && lastRawSeat == w
        lastRawNiche = niche
        lastRawSeat = w
        recomputeSlack()

        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            stats = stats.copy(successCount = stats.successCount + 1)
            lastMark = ReadingalcoveMark.IDEMPOTENT
            return publish()
        }
        val cramped = slack < CRAMP_SLACK
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingalcoveMark.CLAMPED
            }
            cramped && !wasCramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadingalcoveMark.CRAMPED
            }
            cramped -> lastMark = ReadingalcoveMark.CRAMPED
            else -> lastMark = ReadingalcoveMark.PLAIN
        }
        wasCramped = cramped
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): AlcoveState {
        niche = NICHE_MIN
        seat = SEAT_MIN
        hasNiche = false
        lastRawNiche = null
        lastRawSeat = null
        slack = 0f
        wasCramped = false
        degraded = false
        stage = ReadingalcoveStage.Empty
        reason = null
        lastMark = ReadingalcoveMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingalcoveStage.Failed) {
            return
        }
        stage = when {
            !hasNiche -> ReadingalcoveStage.Empty
            degraded -> ReadingalcoveStage.Degraded
            else -> ReadingalcoveStage.Ready
        }
    }

    private fun reject(): AlcoveState {
        lastMark = ReadingalcoveMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): AlcoveState {
        stage = ReadingalcoveStage.Failed
        reason = message
        lastMark = ReadingalcoveMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AlcoveState {
        state = AlcoveState(
            spec = AlcoveSpec(nicheWidthDp = niche, seatWidthDp = seat),
            slack = slack,
            cramped = slack < CRAMP_SLACK,
        )
        return state
    }

    /** 余量 = (龛宽 - 坐具宽) / 龛宽，钳到 [0, 1]，负数钳 0（判据③）；龛宽钳后 ≥ 200，不除零。 */
    private fun recomputeSlack() {
        val raw = (niche - seat) / niche
        slack = raw.coerceIn(0f, 1f)
    }
}
