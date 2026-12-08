package io.legado.app.core.host.shelfledge

import io.legado.app.core.host.shelfledge.ShelfledgeEvent
import io.legado.app.core.host.shelfledge.ShelfledgeMark
import io.legado.app.core.host.shelfledge.ShelfledgeStage
import io.legado.app.core.host.shelfledge.ShelfledgeStats
import io.legado.app.core.host.shelfledge.LedgeSpec
import io.legado.app.core.host.shelfledge.LedgeState
import kotlin.math.min

/**
 * 书架压条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，压条厚度 / 书宽钳制、
 * 挡书率折算与塌边判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stripThickMm 钳到 [0.5, 6] mm，计 clamped。
 * - ② bookWidthMm 钳到 [80, 400] mm，计 clamped。
 * - ③ holdRate = min(1, stripThickMm / bookWidthMm × 60)，钳到 [0, 1]。
 * - ④ holdRate < 0.08 时 sags=true，计 sags；塌边判定需两维齐套，且只在 false→true
 *   跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同厚同宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sags）/ Empty（未设压条）/ Failed。
 */
class ShelfledgeHost {

    private companion object {
        /** 压条厚度下限 mm（判据①）。 */
        const val STRIP_MIN = 0.5f

        /** 压条厚度上限 mm（判据①）。 */
        const val STRIP_MAX = 6f

        /** 书宽下限 mm（判据②）。 */
        const val WIDTH_MIN = 80f

        /** 书宽上限 mm（判据②）。 */
        const val WIDTH_MAX = 400f

        /** 挡书率上限（判据③）。 */
        const val HOLD_MAX = 1f

        /** 厚度相对书宽的折合倍率（判据③）。 */
        const val HOLD_SCALE = 60f

        /** 塌边阈值：挡书率严格低于此值判塌边（判据④）。 */
        const val SAG_RATE = 0.08f
    }

    /** 当前压条快照（不可变，外部只读）。 */
    var state: LedgeState = LedgeState(
        spec = LedgeSpec(stripThickMm = 0f, bookWidthMm = 0f),
        holdRate = 0f,
        sags = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfledgeStage = ShelfledgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfledgeMark = ShelfledgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfledgeStats = ShelfledgeStats.Empty
        private set

    /** 当前压条厚度（已钳制）。 */
    private var stripThickMm: Float = 0f

    /** 当前书宽（已钳制）。 */
    private var bookWidthMm: Float = 0f

    /** 是否已设压条（判据⑥ Empty 口径）。 */
    private var stripKnown: Boolean = false

    /** 当前塌边标志（快照回读）。 */
    private var sags: Boolean = false

    /** 当前挡书率（快照回读）。 */
    private var holdRate: Float = 0f

    /** 上一条原始压条厚度；用于判据⑤幂等比对。 */
    private var rawStrip: Float? = null

    /** 上一条原始书宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 降级置位：发生过 clamped / sags 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfledgeEvent): LedgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfledgeEvent.SetStrip -> onSetStrip(event.mm)
            is ShelfledgeEvent.SetWidth -> onSetWidth(event.mm)
            ShelfledgeEvent.Reset -> onReset()
        }
    }

    private fun onSetStrip(mm: Float): LedgeState {
        if (stage == ShelfledgeStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("压条厚度非有限值：$mm")
            return state
        }
        stripKnown = true

        // 判据⑤：连续同厚同宽幂等，早退不改状态，避免重复累加塌边 / 钳制计数。
        val idempotent = rawStrip != null && rawStrip == mm && rawWidth != null && rawWidth == bookWidthMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfledgeMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < STRIP_MIN || mm > STRIP_MAX
        stripThickMm = mm.coerceIn(STRIP_MIN, STRIP_MAX)
        rawStrip = mm

        recomputeHoldRate()
        // 判据④：次维（书宽）未上报时不据默认零值判塌边；齐套后按 false→true 跃迁落账一次。
        val wasSags = sags
        val sagsNow = rawWidth != null && holdRate < SAG_RATE
        sags = sagsNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfledgeMark.CLAMPED
            }
            sagsNow -> {
                degraded = true
                if (!wasSags) {
                    stats = stats.copy(sagCount = stats.sagCount + 1)
                }
                lastMark = ShelfledgeMark.SAG
            }
            else -> lastMark = ShelfledgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(mm: Float): LedgeState {
        if (stage == ShelfledgeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设压条时书宽动作被拒，快照保持 Empty。
        if (!stripKnown) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("书宽非有限值：$mm")
            return state
        }

        // 判据⑤：连续同宽同厚幂等，早退不改状态。
        val idempotent = rawWidth != null && rawWidth == mm && rawStrip != null && rawStrip == stripThickMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfledgeMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        bookWidthMm = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = mm

        recomputeHoldRate()
        val wasSags = sags
        val sagsNow = holdRate < SAG_RATE
        sags = sagsNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfledgeMark.CLAMPED
            }
            sagsNow -> {
                degraded = true
                if (!wasSags) {
                    stats = stats.copy(sagCount = stats.sagCount + 1)
                }
                lastMark = ShelfledgeMark.SAG
            }
            else -> lastMark = ShelfledgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LedgeState {
        stripThickMm = 0f
        bookWidthMm = 0f
        stripKnown = false
        sags = false
        holdRate = 0f
        rawStrip = null
        rawWidth = null
        degraded = false
        stage = ShelfledgeStage.Empty
        reason = null
        lastMark = ShelfledgeMark.PLAIN
        return publish()
    }

    /** 判据③：挡书率 = min(1, 压条厚 / 书宽 × 60)，钳到 [0, 1]；书宽未设时记 0，避免除零。 */
    private fun recomputeHoldRate() {
        if (bookWidthMm <= 0f) {
            holdRate = 0f
            return
        }
        val raw = stripThickMm / bookWidthMm * HOLD_SCALE
        holdRate = min(HOLD_MAX, raw.coerceIn(0f, HOLD_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfledgeStage.Failed) {
            return
        }
        stage = when {
            !stripKnown -> ShelfledgeStage.Empty
            degraded -> ShelfledgeStage.Degraded
            else -> ShelfledgeStage.Ready
        }
    }

    private fun reject(): LedgeState {
        lastMark = ShelfledgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfledgeStage.Failed
        lastMark = ShelfledgeMark.INVALID
    }

    private fun publish(): LedgeState {
        state = LedgeState(
            spec = LedgeSpec(stripThickMm = stripThickMm, bookWidthMm = bookWidthMm),
            holdRate = holdRate,
            sags = sags,
        )
        return state
    }
}
