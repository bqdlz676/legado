package io.legado.app.core.host.shelfnebris

/**
 * 鹿皮状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚度 / 鞣制轮次钳制与
 * 硬化判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hideThicknessMm 钳到 [0.5, 8] mm，计 clamped。
 * - ② tanningRounds 钳到 [0, 10]，计 clamped。
 * - ③ suppleness = min(1f, (8f - hideThicknessMm) / 7.5f × 0.4f + tanningRounds / 10f × 0.6f)，钳到 [0, 1]。
 * - ④ tanningRounds < 2 时 hardened=true，计 hardened。
 * - ⑤ 同厚度 + 同轮次重复下发计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / hardened）/ Empty（未设皮张）/ Failed。
 */
class ShelfnebrisHost {

    private companion object {
        /** 皮张厚度下限 mm（判据①）。 */
        const val HIDE_MIN = 0.5f

        /** 皮张厚度上限 mm（判据①）。 */
        const val HIDE_MAX = 8f

        /** 鞣制轮次下限（判据②）。 */
        const val TAN_MIN = 0

        /** 鞣制轮次上限（判据②）。 */
        const val TAN_MAX = 10

        /** 柔韧度下限（判据③）。 */
        const val SUPPLE_MIN = 0f

        /** 柔韧度上限（判据③）。 */
        const val SUPPLE_MAX = 1f

        /** 厚度折合柔韧度的基线厚度 mm（判据③）。 */
        const val THICKNESS_BASE = 8f

        /** 厚度跨度 mm（判据③）。 */
        const val THICKNESS_SPAN = 7.5f

        /** 厚度权重（判据③）。 */
        const val WEIGHT_THICKNESS = 0.4f

        /** 鞣制权重（判据③）。 */
        const val WEIGHT_TAN = 0.6f

        /** 鞣制轮次满分（判据③）。 */
        const val TAN_FULL = 10f

        /** 硬化阈值：轮次严格小于此值判硬化（判据④）。 */
        const val HARDENED_BELOW = 2
    }

    /** 当前鹿皮快照（不可变，外部只读）；未设皮张时规格为零值。 */
    var state: NebrisState = NebrisState(
        spec = NebrisSpec(hideThicknessMm = 0f, tanningRounds = 0),
        suppleness = SUPPLE_MIN,
        hardened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfnebrisStage = ShelfnebrisStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfnebrisMark = ShelfnebrisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfnebrisStats = ShelfnebrisStats.Empty
        private set

    /** 当前皮张厚度 mm；null 表示未设皮张（Empty）。 */
    private var hide: Float? = null

    /** 当前鞣制轮次（判据②）。 */
    private var tan: Int = 0

    /** 是否已设过皮张；未设落 Empty（判据⑥）。 */
    private var hideSet: Boolean = false

    /** 上一次发布的有效厚度；用于幂等比对（判据⑤）。 */
    private var prevHide: Float? = null

    /** 上一次发布的有效轮次；用于幂等比对（判据⑤）。 */
    private var prevTan: Int = 0

    /** 降级置位：发生过 clamped / hardened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfnebrisEvent): NebrisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfnebrisEvent.SetHide -> onSetHide(event.v)
            is ShelfnebrisEvent.SetTan -> onSetTan(event.n)
            is ShelfnebrisEvent.Reset -> onReset()
        }
    }

    private fun onSetHide(raw: Float): NebrisState {
        if (stage == ShelfnebrisStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("皮张厚度含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < HIDE_MIN || raw > HIDE_MAX
        val newHide = raw.coerceIn(HIDE_MIN, HIDE_MAX)
        val idempotent = prevHide != null && prevHide == newHide && prevTan == tan
        hide = newHide
        hideSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevHide = newHide
        prevTan = tan
        lastMark = if (clamped) ShelfnebrisMark.CLAMPED else ShelfnebrisMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTan(raw: Int): NebrisState {
        if (stage == ShelfnebrisStage.Failed) {
            return reject()
        }
        val clamped = raw < TAN_MIN || raw > TAN_MAX
        val newTan = raw.coerceIn(TAN_MIN, TAN_MAX)
        val hardened = newTan < HARDENED_BELOW
        val idempotent = prevHide != null && prevHide == hide && prevTan == newTan
        tan = newTan
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hardened) {
            degraded = true
            stats = stats.copy(hardenedCount = stats.hardenedCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevHide = hide
        prevTan = newTan
        lastMark = when {
            hardened -> ShelfnebrisMark.HARDENED
            clamped -> ShelfnebrisMark.CLAMPED
            else -> ShelfnebrisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): NebrisState {
        hide = null
        tan = 0
        hideSet = false
        prevHide = null
        prevTan = 0
        degraded = false
        reason = null
        stage = ShelfnebrisStage.Empty
        lastMark = ShelfnebrisMark.PLAIN
        return publish()
    }

    /** 柔韧贴附度：厚度越薄、轮次越多越柔韧，钳到 [0, 1]（判据③）。 */
    private fun supplenessOf(): Float {
        val thicknessPart = (THICKNESS_BASE - (hide ?: 0f)) / THICKNESS_SPAN * WEIGHT_THICKNESS
        val tanPart = tan / TAN_FULL * WEIGHT_TAN
        return minOf(SUPPLE_MAX, thicknessPart + tanPart).coerceIn(SUPPLE_MIN, SUPPLE_MAX)
    }

    /** 硬化：鞣制轮次严格小于 2（判据④）。 */
    private fun hardenedOf(): Boolean = tan < HARDENED_BELOW

    private fun refreshStage() {
        if (stage == ShelfnebrisStage.Failed) {
            return
        }
        stage = when {
            !hideSet -> ShelfnebrisStage.Empty
            degraded -> ShelfnebrisStage.Degraded
            else -> ShelfnebrisStage.Ready
        }
    }

    private fun reject(): NebrisState {
        lastMark = ShelfnebrisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfnebrisStage.Failed
        lastMark = ShelfnebrisMark.INVALID
    }

    private fun publish(): NebrisState {
        val spec = NebrisSpec(hideThicknessMm = hide ?: 0f, tanningRounds = tan)
        state = if (hide == null) {
            NebrisState(spec = spec, suppleness = SUPPLE_MIN, hardened = false)
        } else {
            NebrisState(spec = spec, suppleness = supplenessOf(), hardened = hardenedOf())
        }
        return state
    }
}
