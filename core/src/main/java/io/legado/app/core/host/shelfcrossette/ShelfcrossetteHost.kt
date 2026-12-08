package io.legado.app.core.host.shelfcrossette

import kotlin.math.min

/**
 * 卷草托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数 / 出挑钳制、
 * 舒展度折算与折断判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① curlTurns 钳到 [1, 8]，越界计 clamped。
 * - ② outriggerMm 钳到 [5, 180]，越界计 clamped。
 * - ③ spread = min(1, 圈数/8×0.5 + 出挑/180×0.5)，钳到 [0, 1]。
 * - ④ outriggerMm > 150mm 时 snapped=true，计 snapped。
 * - ⑤ 同圈数同出挑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / snapped）/ Empty（未设卷曲）/ Failed。
 */
class ShelfcrossetteHost {

    private companion object {
        /** 卷曲圈数下限（判据①）。 */
        const val CURLS_MIN = 1

        /** 卷曲圈数上限（判据①）。 */
        const val CURLS_MAX = 8

        /** 圈数折算基准：8 圈时圈数项为 1（判据③）。 */
        const val CURLS_BASE = 8f

        /** 出挑下限（毫米，判据②）。 */
        const val OUTRIGGER_MIN = 5f

        /** 出挑上限（毫米，判据②）。 */
        const val OUTRIGGER_MAX = 180f

        /** 圈数项权重（判据③）。 */
        const val CURLS_WEIGHT = 0.5f

        /** 出挑项权重（判据③）。 */
        const val OUTRIGGER_WEIGHT = 0.5f

        /** 舒展度下限（判据③）。 */
        const val SPREAD_MIN = 0f

        /** 舒展度上限（判据③）。 */
        const val SPREAD_MAX = 1f

        /** 折断闸门：出挑严格大于 150mm 才计入（判据④）。 */
        const val SNAP_GATE = 150f
    }

    /** 当前卷草托快照（不可变，外部只读）。 */
    var state: CrossetteState = CrossetteState(
        spec = CrossetteSpec(curlTurns = CURLS_MIN, outriggerMm = OUTRIGGER_MIN),
        spread = 0f,
        snapped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcrossetteStage = ShelfcrossetteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcrossetteMark = ShelfcrossetteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcrossetteStats = ShelfcrossetteStats.Empty
        private set

    /** 当前卷曲圈数（已钳制）。 */
    private var curls: Int = CURLS_MIN

    /** 当前出挑长度（已钳制）。 */
    private var outrigger: Float = OUTRIGGER_MIN

    /** 是否已设卷曲圈数（判据⑥ Empty 口径）。 */
    private var curlsKnown: Boolean = false

    /** 是否已设出挑；未设前不触发折断标记，避免空数据误报。 */
    private var outriggerKnown: Boolean = false

    /** 当前折断标记（快照回读）。 */
    private var snapped: Boolean = false

    /** 当前舒展度（快照回读）。 */
    private var spread: Float = 0f

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var rawCurls: Int? = null

    /** 上一条原始出挑；用于判据⑤幂等比对。 */
    private var rawOutrigger: Float? = null

    /** 降级置位：发生过 clamped / snapped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcrossetteEvent): CrossetteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcrossetteEvent.SetCurls -> onSetCurls(event.n)
            is ShelfcrossetteEvent.SetOutrigger -> onSetOutrigger(event.v)
            ShelfcrossetteEvent.Reset -> onReset()
        }
    }

    private fun onSetCurls(n: Int): CrossetteState {
        if (stage == ShelfcrossetteStage.Failed) {
            return reject()
        }
        curlsKnown = true

        // 判据⑤：连续同圈数同出挑幂等，早退不改状态，避免重复累加折断 / 钳制计数。
        val idempotent = rawCurls != null && rawCurls == n && rawOutrigger != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcrossetteMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CURLS_MIN || n > CURLS_MAX
        curls = n.coerceIn(CURLS_MIN, CURLS_MAX)
        rawCurls = n

        // 判据④：出挑未上报时不据默认零值判折断；齐套后按 false→true 跃迁落账一次。
        val wasSnapped = snapped
        recomputeSpread()
        val snappedNow = outriggerKnown && outrigger > SNAP_GATE
        snapped = snappedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfcrossetteMark.CLAMPED
        } else if (snappedNow) {
            degraded = true
            if (!wasSnapped) {
                stats = stats.copy(snappedCount = stats.snappedCount + 1)
            }
            lastMark = ShelfcrossetteMark.SNAPPED
        } else {
            lastMark = ShelfcrossetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOutrigger(v: Float): CrossetteState {
        if (stage == ShelfcrossetteStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("出挑长度非有限值：$v")
            return state
        }
        // 判据⑥：未设卷曲圈数时出挑上报被拒，快照保持 Empty。
        if (!curlsKnown) {
            return reject()
        }
        outriggerKnown = true

        // 判据⑤：连续同出挑同圈数幂等，早退不改状态。
        val idempotent = rawCurls != null && rawOutrigger != null && rawOutrigger == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcrossetteMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < OUTRIGGER_MIN || v > OUTRIGGER_MAX
        outrigger = v.coerceIn(OUTRIGGER_MIN, OUTRIGGER_MAX)
        rawOutrigger = v

        // 判据④：只在 false→true 跃迁时落一次折断账，重复落定事件不重复累计。
        val wasSnapped = snapped
        recomputeSpread()
        val snappedNow = outrigger > SNAP_GATE
        snapped = snappedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcrossetteMark.CLAMPED
            }
            snappedNow -> {
                degraded = true
                if (!wasSnapped) {
                    stats = stats.copy(snappedCount = stats.snappedCount + 1)
                }
                lastMark = ShelfcrossetteMark.SNAPPED
            }
            else -> lastMark = ShelfcrossetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：舒展度 = min(1, 圈数/8×0.5 + 出挑/180×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSpread() {
        val curlsPart = curls.toFloat() / CURLS_BASE * CURLS_WEIGHT
        val outriggerPart = outrigger / OUTRIGGER_MAX * OUTRIGGER_WEIGHT
        val rawSpread = curlsPart + outriggerPart
        spread = min(SPREAD_MAX, rawSpread.coerceIn(SPREAD_MIN, SPREAD_MAX))
    }

    private fun onReset(): CrossetteState {
        curls = CURLS_MIN
        outrigger = OUTRIGGER_MIN
        curlsKnown = false
        outriggerKnown = false
        snapped = false
        spread = 0f
        rawCurls = null
        rawOutrigger = null
        degraded = false
        stage = ShelfcrossetteStage.Empty
        reason = null
        lastMark = ShelfcrossetteMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcrossetteStage.Failed) {
            return
        }
        stage = when {
            !curlsKnown -> ShelfcrossetteStage.Empty
            degraded -> ShelfcrossetteStage.Degraded
            else -> ShelfcrossetteStage.Ready
        }
    }

    private fun reject(): CrossetteState {
        lastMark = ShelfcrossetteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcrossetteStage.Failed
        lastMark = ShelfcrossetteMark.INVALID
    }

    private fun publish(): CrossetteState {
        state = CrossetteState(
            spec = CrossetteSpec(curlTurns = curls, outriggerMm = outrigger),
            spread = spread,
            snapped = snapped,
        )
        return state
    }
}
