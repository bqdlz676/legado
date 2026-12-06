package io.legado.app.core.host.readingcurio

import kotlin.math.min

/**
 * 阅读珍玩柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格架数 / 射灯数钳制、
 * 赏玩聚焦折算与过曝判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfCount 钳到 [1, 20]，越界计 clamped。
 * - ② spotlightCount 钳到 [0, 12]，越界计 clamped。
 * - ③ focus = min(1, 格架/20×0.4 + 射灯/12.0×0.6)，钳到 [0, 1]。
 * - ④ spotlightCount > 9 时 overexposed=true，计 overexposed。
 * - ⑤ 同格架同射灯幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overexposed）/ Empty（未设格架）/ Failed。
 */
class ReadingcurioHost {

    private companion object {
        /** 格架数下限（判据①）。 */
        const val SHELF_MIN = 1

        /** 格架数上限（判据①）。 */
        const val SHELF_MAX = 20

        /** 格架折算基准：20 格架时格架项为 1（判据③）。 */
        const val SHELF_BASE = 20f

        /** 射灯数下限（判据②）。 */
        const val SPOT_MIN = 0

        /** 射灯数上限（判据②）。 */
        const val SPOT_MAX = 12

        /** 射灯折算基准：12 盏时射灯项为 1（判据③）。 */
        const val SPOT_BASE = 12.0f

        /** 格架项权重（判据③）。 */
        const val SHELF_WEIGHT = 0.4f

        /** 射灯项权重（判据③）。 */
        const val SPOT_WEIGHT = 0.6f

        /** 赏玩聚焦下限（判据③）。 */
        const val FOCUS_MIN = 0f

        /** 赏玩聚焦上限（判据③）。 */
        const val FOCUS_MAX = 1f

        /** 过曝闸门：射灯数严格大于 9 才计入（判据④）。 */
        const val SPOT_GATE = 9
    }

    /** 当前珍玩柜快照（不可变，外部只读）。 */
    var state: CurioState = CurioState(
        spec = CurioSpec(shelfCount = SHELF_MIN, spotlightCount = SPOT_MIN),
        focus = 0f,
        overexposed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcurioStage = ReadingcurioStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcurioMark = ReadingcurioMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcurioStats = ReadingcurioStats.Empty
        private set

    /** 当前格架数（已钳制）。 */
    private var shelves: Int = SHELF_MIN

    /** 当前射灯数（已钳制）。 */
    private var spots: Int = SPOT_MIN

    /** 是否已设格架数（判据⑥ Empty 口径）。 */
    private var shelvesKnown: Boolean = false

    /** 是否已设射灯数；未设前不触发过曝标记，避免空数据误报。 */
    private var spotsKnown: Boolean = false

    /** 当前过曝标记（快照回读）。 */
    private var overexposed: Boolean = false

    /** 当前赏玩聚焦（快照回读）。 */
    private var focus: Float = 0f

    /** 上一条原始格架数；用于判据⑤幂等比对。 */
    private var rawShelves: Int? = null

    /** 上一条原始射灯数；用于判据⑤幂等比对。 */
    private var rawSpots: Int? = null

    /** 降级置位：发生过 clamped / overexposed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcurioEvent): CurioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcurioEvent.SetShelves -> onSetShelves(event.n)
            is ReadingcurioEvent.SetSpots -> onSetSpots(event.s)
            ReadingcurioEvent.Reset -> onReset()
        }
    }

    private fun onSetShelves(n: Int): CurioState {
        if (stage == ReadingcurioStage.Failed) {
            return reject()
        }
        shelvesKnown = true

        // 判据⑤：连续同格架同射灯幂等，早退不改状态，避免重复累计过曝 / 钳制计数。
        val idempotent = rawShelves != null && rawShelves == n && rawSpots != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcurioMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SHELF_MIN || n > SHELF_MAX
        shelves = n.coerceIn(SHELF_MIN, SHELF_MAX)
        rawShelves = n

        recomputeFocus()
        // 过曝由射灯闸门判定：格架事件只回读快照标记，不重复累计过曝计数，避免同态双计。
        overexposed = spotsKnown && spots > SPOT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcurioMark.CLAMPED
        } else {
            lastMark = ReadingcurioMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpots(s: Int): CurioState {
        if (stage == ReadingcurioStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格架数时射灯上报被拒，快照保持 Empty。
        if (!shelvesKnown) {
            return reject()
        }
        spotsKnown = true

        // 判据⑤：连续同射灯同格架幂等，早退不改状态。
        val idempotent = rawShelves != null && rawSpots != null && rawSpots == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcurioMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SPOT_MIN || s > SPOT_MAX
        spots = s.coerceIn(SPOT_MIN, SPOT_MAX)
        rawSpots = s

        recomputeFocus()
        overexposed = spots > SPOT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcurioMark.CLAMPED
            }
            overexposed -> {
                degraded = true
                stats = stats.copy(overexposedCount = stats.overexposedCount + 1)
                lastMark = ReadingcurioMark.OVEREXPOSED
            }
            else -> lastMark = ReadingcurioMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：赏玩聚焦 = min(1, 格架/20×0.4 + 射灯/12.0×0.6)，再钳到 [0, 1]。 */
    private fun recomputeFocus() {
        val shelfPart = shelves.toFloat() / SHELF_BASE * SHELF_WEIGHT
        val spotPart = spots.toFloat() / SPOT_BASE * SPOT_WEIGHT
        val rawFocus = shelfPart + spotPart
        focus = min(FOCUS_MAX, rawFocus.coerceIn(FOCUS_MIN, FOCUS_MAX))
    }

    private fun onReset(): CurioState {
        shelves = SHELF_MIN
        spots = SPOT_MIN
        shelvesKnown = false
        spotsKnown = false
        overexposed = false
        focus = 0f
        rawShelves = null
        rawSpots = null
        degraded = false
        stage = ReadingcurioStage.Empty
        reason = null
        lastMark = ReadingcurioMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcurioStage.Failed) {
            return
        }
        stage = when {
            !shelvesKnown -> ReadingcurioStage.Empty
            degraded -> ReadingcurioStage.Degraded
            else -> ReadingcurioStage.Ready
        }
    }

    private fun reject(): CurioState {
        lastMark = ReadingcurioMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcurioStage.Failed
        lastMark = ReadingcurioMark.INVALID
    }

    private fun publish(): CurioState {
        state = CurioState(
            spec = CurioSpec(shelfCount = shelves, spotlightCount = spots),
            focus = focus,
            overexposed = overexposed,
        )
        return state
    }
}
