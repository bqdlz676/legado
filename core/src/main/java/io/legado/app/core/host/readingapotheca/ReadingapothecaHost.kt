package io.legado.app.core.host.readingapotheca

import kotlin.math.min

/**
 * 阅读货栈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格层 / 箱笼钳制、
 * 存取通顺折算与积尘判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① binTiers 钳到 [1, 10]，越界计 clamped。
 * - ② chestCount 钳到 [0, 200]，越界计 clamped。
 * - ③ access = min(1, (10-层)/9×0.5 + (200-笼)/200×0.5)，钳到 [0, 1]。
 * - ④ chestCount > 150 时 dusty=true，计 dusty。
 * - ⑤ 同层同笼幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dusty）/ Empty（未设格层）/ Failed。
 */
class ReadingapothecaHost {

    private companion object {
        /** 格层下限（判据①）。 */
        const val TIER_MIN = 1

        /** 格层上限（判据①）。 */
        const val TIER_MAX = 10

        /** 格层折算基准：顶层 10 层时格层项为 0（判据③）。 */
        const val TIER_BASE = 10f

        /** 格层归一跨度：10 层到 1 层差 9（判据③）。 */
        const val TIER_SPAN = 9f

        /** 格层项权重（判据③）。 */
        const val TIER_WEIGHT = 0.5f

        /** 箱笼下限（判据②）。 */
        const val CHEST_MIN = 0

        /** 箱笼上限（判据②）。 */
        const val CHEST_MAX = 200

        /** 箱笼折算基准：200 笼时箱笼项为 0（判据③）。 */
        const val CHEST_BASE = 200f

        /** 箱笼项权重（判据③）。 */
        const val CHEST_WEIGHT = 0.5f

        /** 存取通顺下限（判据③）。 */
        const val ACCESS_MIN = 0f

        /** 存取通顺上限（判据③）。 */
        const val ACCESS_MAX = 1f

        /** 积尘闸门：箱笼数严格大于 150 才判积尘（判据④）。 */
        const val DUSTY_GATE = 150
    }

    /** 当前阅读货栈快照（不可变，外部只读）。 */
    var state: ApothecaState = ApothecaState(
        spec = ApothecaSpec(binTiers = TIER_MIN, chestCount = CHEST_MIN),
        access = 0f,
        dusty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingapothecaStage = ReadingapothecaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingapothecaMark = ReadingapothecaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingapothecaStats = ReadingapothecaStats.Empty
        private set

    /** 当前储物格层（已钳制）。 */
    private var tiers: Int = TIER_MIN

    /** 当前箱笼数（已钳制）。 */
    private var chests: Int = CHEST_MIN

    /** 是否已设格层（判据⑥ Empty 口径）。 */
    private var tiersKnown: Boolean = false

    /** 是否已设箱笼；未设前不触发积尘标记，避免空数据误报。 */
    private var chestsKnown: Boolean = false

    /** 当前积尘标记（快照回读）。 */
    private var dusty: Boolean = false

    /** 当前存取通顺度（快照回读）。 */
    private var access: Float = 0f

    /** 上一条原始格层；用于判据⑤幂等比对。 */
    private var rawTiers: Int? = null

    /** 上一条原始箱笼；用于判据⑤幂等比对。 */
    private var rawChests: Int? = null

    /** 降级置位：发生过 clamped / dusty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingapothecaEvent): ApothecaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingapothecaEvent.SetTiers -> onSetTiers(event.n)
            is ReadingapothecaEvent.SetChests -> onSetChests(event.n)
            ReadingapothecaEvent.Reset -> onReset()
        }
    }

    private fun onSetTiers(n: Int): ApothecaState {
        if (stage == ReadingapothecaStage.Failed) {
            return reject()
        }
        tiersKnown = true

        // 判据⑤：连续同层同笼幂等，早退不改状态，避免重复累加积尘 / 钳制计数。
        val idempotent = rawTiers != null && rawTiers == n && rawChests != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingapothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TIER_MIN || n > TIER_MAX
        tiers = n.coerceIn(TIER_MIN, TIER_MAX)
        rawTiers = n

        recomputeAccess()
        // 积尘由箱笼闸门判定：格层事件只回读快照标记，不重复累计积尘计数，避免同态双计。
        dusty = chestsKnown && chests > DUSTY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingapothecaMark.CLAMPED
        } else {
            lastMark = ReadingapothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetChests(n: Int): ApothecaState {
        if (stage == ReadingapothecaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格层时箱笼上报被拒，快照保持 Empty。
        if (!tiersKnown) {
            return reject()
        }
        chestsKnown = true

        // 判据⑤：连续同笼同层幂等，早退不改状态。
        val idempotent = rawTiers != null && rawChests != null && rawChests == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingapothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CHEST_MIN || n > CHEST_MAX
        chests = n.coerceIn(CHEST_MIN, CHEST_MAX)
        rawChests = n

        recomputeAccess()
        dusty = chests > DUSTY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingapothecaMark.CLAMPED
            }
            dusty -> {
                degraded = true
                stats = stats.copy(dustyCount = stats.dustyCount + 1)
                lastMark = ReadingapothecaMark.DUSTY
            }
            else -> lastMark = ReadingapothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：通顺 = min(1, (10-层)/9×0.5 + (200-笼)/200×0.5)，再钳到 [0, 1]。 */
    private fun recomputeAccess() {
        val tierPart = (TIER_BASE - tiers.toFloat()) / TIER_SPAN * TIER_WEIGHT
        val chestPart = (CHEST_BASE - chests.toFloat()) / CHEST_BASE * CHEST_WEIGHT
        val rawAccess = tierPart + chestPart
        access = min(ACCESS_MAX, rawAccess.coerceIn(ACCESS_MIN, ACCESS_MAX))
    }

    private fun onReset(): ApothecaState {
        tiers = TIER_MIN
        chests = CHEST_MIN
        tiersKnown = false
        chestsKnown = false
        dusty = false
        access = 0f
        rawTiers = null
        rawChests = null
        degraded = false
        stage = ReadingapothecaStage.Empty
        reason = null
        lastMark = ReadingapothecaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingapothecaStage.Failed) {
            return
        }
        stage = when {
            !tiersKnown -> ReadingapothecaStage.Empty
            degraded -> ReadingapothecaStage.Degraded
            else -> ReadingapothecaStage.Ready
        }
    }

    private fun reject(): ApothecaState {
        lastMark = ReadingapothecaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingapothecaStage.Failed
        lastMark = ReadingapothecaMark.INVALID
    }

    private fun publish(): ApothecaState {
        state = ApothecaState(
            spec = ApothecaSpec(binTiers = tiers, chestCount = chests),
            access = access,
            dusty = dusty,
        )
        return state
    }
}
