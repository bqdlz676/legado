package io.legado.app.core.host.shelfpalmette

import kotlin.math.min

/**
 * 书架棕叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶瓣数与展开角
 * 钳制、放射层次折算与折瓣判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① leafCount 钳到 [3, 15]，越界计 clamped。
 * - ② spreadDeg 钳到 [30, 180]，越界计 clamped。
 * - ③ radiance = min(1, 叶瓣/15×0.5 + 展开角/180×0.5)，钳到 [0, 1]。
 * - ④ leafCount < 5 时 folded=true，计 folded。
 * - ⑤ 同叶瓣同展开角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / folded）/ Empty（未设叶瓣）/ Failed。
 */
class ShelfpalmetteHost {

    private companion object {
        /** 叶瓣数下限（判据①）。 */
        const val LEAF_MIN = 3

        /** 叶瓣数上限（判据①）。 */
        const val LEAF_MAX = 15

        /** 展开角下限（判据②）。 */
        const val SPREAD_MIN = 30f

        /** 展开角上限（判据②）。 */
        const val SPREAD_MAX = 180f

        /** 叶瓣折算分母：满层次对应叶瓣 15（判据③）。 */
        const val LEAF_BASE = 15f

        /** 展开角折算分母：满层次对应展开角 180（判据③）。 */
        const val SPREAD_BASE = 180f

        /** 叶瓣权重（判据③）。 */
        const val LEAF_WEIGHT = 0.5f

        /** 展开角权重（判据③）。 */
        const val SPREAD_WEIGHT = 0.5f

        /** 放射层次归一上限（判据③）。 */
        const val RADIANCE_MAX = 1f

        /** 折瓣阈值：叶瓣数严格小于该值判折瓣（判据④）。 */
        const val FOLD_GATE = 5
    }

    /** 当前棕叶饰快照（不可变，外部只读）。 */
    var state: PalmetteState = PalmetteState(
        spec = PalmetteSpec(leafCount = LEAF_MIN, spreadDeg = SPREAD_MIN),
        radiance = 0f,
        folded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfpalmetteStage = ShelfpalmetteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfpalmetteMark = ShelfpalmetteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpalmetteStats = ShelfpalmetteStats.Empty
        private set

    /** 当前叶瓣数（已钳制）。 */
    private var leaves: Int = LEAF_MIN

    /** 当前展开角（已钳制）。 */
    private var spread: Float = SPREAD_MIN

    /** 是否已设叶瓣数（判据⑥ Empty 口径）。 */
    private var leavesKnown: Boolean = false

    /** 当前折瓣标记（快照回读）。 */
    private var folded: Boolean = false

    /** 当前放射层次（快照回读）。 */
    private var radiance: Float = 0f

    /** 上一条原始叶瓣数；用于判据⑤幂等比对。 */
    private var rawLeaves: Int? = null

    /** 上一条原始展开角；用于判据⑤幂等比对。 */
    private var rawSpread: Float? = null

    /** 降级置位：发生过 clamped / folded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfpalmetteEvent): PalmetteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfpalmetteEvent.SetLeaves -> onSetLeaves(event.n)
            is ShelfpalmetteEvent.SetSpread -> onSetSpread(event.a)
            ShelfpalmetteEvent.Reset -> onReset()
        }
    }

    private fun onSetLeaves(n: Int): PalmetteState {
        if (stage == ShelfpalmetteStage.Failed) {
            return reject()
        }
        leavesKnown = true

        val clamped = n < LEAF_MIN || n > LEAF_MAX
        leaves = n.coerceIn(LEAF_MIN, LEAF_MAX)
        // 判据⑤：另一维度未设时按本维度重复口径计幂等；已设则须两维都与上次原始入参一致。
        val idempotent = rawLeaves != null && rawLeaves == n && (rawSpread == null || rawSpread == spread)
        rawLeaves = n

        recomputeRadiance()
        folded = leaves < FOLD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpalmetteMark.CLAMPED
            }
            folded -> {
                // 折瓣归属叶瓣维度：折瓣计数只在叶瓣事件落账，展开角事件仅回读快照标记。
                degraded = true
                stats = stats.copy(foldedCount = stats.foldedCount + 1)
                lastMark = ShelfpalmetteMark.FOLDED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfpalmetteMark.IDEMPOTENT
            }
            else -> lastMark = ShelfpalmetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpread(a: Float): PalmetteState {
        if (stage == ShelfpalmetteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设叶瓣时展开角上报被拒，快照保持 Empty。
        if (!leavesKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("展开角非有限值：$a")
            return state
        }

        val clamped = a < SPREAD_MIN || a > SPREAD_MAX
        spread = a.coerceIn(SPREAD_MIN, SPREAD_MAX)
        val idempotent = rawSpread != null && rawSpread == a && (rawLeaves == null || rawLeaves == leaves)
        rawSpread = a

        recomputeRadiance()
        folded = leaves < FOLD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpalmetteMark.CLAMPED
            }
            folded -> {
                // 折瓣归属叶瓣维度：展开角事件只回读标记，不重复累计 foldedCount。
                degraded = true
                lastMark = ShelfpalmetteMark.FOLDED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfpalmetteMark.IDEMPOTENT
            }
            else -> lastMark = ShelfpalmetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalmetteState {
        leaves = LEAF_MIN
        spread = SPREAD_MIN
        leavesKnown = false
        folded = false
        radiance = 0f
        rawLeaves = null
        rawSpread = null
        degraded = false
        stage = ShelfpalmetteStage.Empty
        reason = null
        lastMark = ShelfpalmetteMark.PLAIN
        return publish()
    }

    /** 判据③：放射层次 = min(1, 叶瓣/15×0.5 + 展开角/180×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRadiance() {
        val leafRatio = leaves.toFloat() / LEAF_BASE
        val spreadRatio = spread / SPREAD_BASE
        val raw = leafRatio * LEAF_WEIGHT + spreadRatio * SPREAD_WEIGHT
        radiance = min(RADIANCE_MAX, raw.coerceIn(0f, RADIANCE_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfpalmetteStage.Failed) {
            return
        }
        stage = when {
            !leavesKnown -> ShelfpalmetteStage.Empty
            degraded -> ShelfpalmetteStage.Degraded
            else -> ShelfpalmetteStage.Ready
        }
    }

    private fun reject(): PalmetteState {
        lastMark = ShelfpalmetteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfpalmetteStage.Failed
        lastMark = ShelfpalmetteMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): PalmetteState {
        state = PalmetteState(
            spec = PalmetteSpec(leafCount = leaves, spreadDeg = spread),
            radiance = radiance,
            folded = folded,
        )
        return state
    }
}
