package io.legado.app.core.host.inkazurite

import kotlin.math.min

/**
 * 石青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉重 / 漂洗次数钳制、
 * 青碧纯度折算与返碱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① azuritePowderG 钳到 [0, 80]，越界计 clamped。
 * - ② washTimes 钳到 [0, 9]，越界计 clamped。
 * - ③ blueness = min(1, 粉重/80×0.5 + 漂洗/9.0×0.5)，钳到 [0, 1]。
 * - ④ washTimes ≤ 2 且 azuritePowderG > 40 时 efflorescent=true，计 efflorescent。
 * - ⑤ 同粉重同漂洗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / efflorescent）/ Empty（未设粉重）/ Failed。
 */
class InkazuriteHost {

    private companion object {
        /** 粉重下限（克，判据①）。 */
        const val POWDER_MIN = 0f

        /** 粉重上限（克，判据①）。 */
        const val POWDER_MAX = 80f

        /** 粉重折算基准：80g 时粉重项为 1（判据③）。 */
        const val POWDER_BASE = 80f

        /** 漂洗次数下限（判据②）。 */
        const val WASH_MIN = 0

        /** 漂洗次数上限（判据②）。 */
        const val WASH_MAX = 9

        /** 漂洗折算基准：9 次时漂洗项为 1（判据③）。 */
        const val WASH_BASE = 9.0f

        /** 粉重项权重（判据③）。 */
        const val POWDER_WEIGHT = 0.5f

        /** 漂洗项权重（判据③）。 */
        const val WASH_WEIGHT = 0.5f

        /** 青碧纯度下限（判据③）。 */
        const val BLUE_MIN = 0f

        /** 青碧纯度上限（判据③）。 */
        const val BLUE_MAX = 1f

        /** 返碱粉重闸门：粉重严格大于 40g 才计入（判据④）。 */
        const val POWDER_EFFLO_GATE = 40f

        /** 返碱漂洗闸门：漂洗次数 ≤ 2 才计入（判据④）。 */
        const val WASH_EFFLO_GATE = 2
    }

    /** 当前石青墨快照（不可变，外部只读）。 */
    var state: AzuriteState = AzuriteState(
        spec = AzuriteSpec(azuritePowderG = POWDER_MIN, washTimes = WASH_MIN),
        blueness = 0f,
        efflorescent = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkazuriteStage = InkazuriteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkazuriteMark = InkazuriteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkazuriteStats = InkazuriteStats.Empty
        private set

    /** 当前粉重（已钳制）。 */
    private var powder: Float = POWDER_MIN

    /** 当前漂洗次数（已钳制）。 */
    private var wash: Int = WASH_MIN

    /** 是否已设粉重（判据⑥ Empty 口径）。 */
    private var powderKnown: Boolean = false

    /** 是否已设漂洗次数；未设前不触发返碱标记，避免空数据误报。 */
    private var washKnown: Boolean = false

    /** 当前返碱标记（快照回读）。 */
    private var efflorescent: Boolean = false

    /** 当前青碧纯度（快照回读）。 */
    private var blueness: Float = 0f

    /** 上一条原始粉重；用于判据⑤幂等比对。 */
    private var rawPowder: Float? = null

    /** 上一条原始漂洗次数；用于判据⑤幂等比对。 */
    private var rawWash: Int? = null

    /** 降级置位：发生过 clamped / efflorescent 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkazuriteEvent): AzuriteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkazuriteEvent.SetPowder -> onSetPowder(event.p)
            is InkazuriteEvent.SetWash -> onSetWash(event.n)
            InkazuriteEvent.Reset -> onReset()
        }
    }

    private fun onSetPowder(p: Float): AzuriteState {
        if (stage == InkazuriteStage.Failed) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("粉重非有限值：$p")
            return state
        }
        powderKnown = true

        // 判据⑤：连续同粉重同漂洗幂等，早退不改状态，避免重复累加返碱 / 钳制计数。
        val idempotent = rawPowder != null && rawPowder == p && rawWash != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkazuriteMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < POWDER_MIN || p > POWDER_MAX
        powder = p.coerceIn(POWDER_MIN, POWDER_MAX)
        rawPowder = p

        recomputeBlueness()
        // 返碱由漂洗与粉重双闸门判定：粉重事件只回读快照标记，不重复累计返碱计数，避免同态双计。
        efflorescent = washKnown && wash <= WASH_EFFLO_GATE && powder > POWDER_EFFLO_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkazuriteMark.CLAMPED
        } else {
            lastMark = InkazuriteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWash(n: Int): AzuriteState {
        if (stage == InkazuriteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设粉重时漂洗上报被拒，快照保持 Empty。
        if (!powderKnown) {
            return reject()
        }
        washKnown = true

        // 判据⑤：连续同漂洗同粉重幂等，早退不改状态。
        val idempotent = rawPowder != null && rawWash != null && rawWash == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkazuriteMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WASH_MIN || n > WASH_MAX
        wash = n.coerceIn(WASH_MIN, WASH_MAX)
        rawWash = n

        recomputeBlueness()
        efflorescent = wash <= WASH_EFFLO_GATE && powder > POWDER_EFFLO_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkazuriteMark.CLAMPED
            }
            efflorescent -> {
                degraded = true
                stats = stats.copy(efflorescentCount = stats.efflorescentCount + 1)
                lastMark = InkazuriteMark.EFFLORESCENT
            }
            else -> lastMark = InkazuriteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：青碧纯度 = min(1, 粉重/80×0.5 + 漂洗/9.0×0.5)，再钳到 [0, 1]。 */
    private fun recomputeBlueness() {
        val powderPart = powder / POWDER_BASE * POWDER_WEIGHT
        val washPart = wash.toFloat() / WASH_BASE * WASH_WEIGHT
        val rawBlueness = powderPart + washPart
        blueness = min(BLUE_MAX, rawBlueness.coerceIn(BLUE_MIN, BLUE_MAX))
    }

    private fun onReset(): AzuriteState {
        powder = POWDER_MIN
        wash = WASH_MIN
        powderKnown = false
        washKnown = false
        efflorescent = false
        blueness = 0f
        rawPowder = null
        rawWash = null
        degraded = false
        stage = InkazuriteStage.Empty
        reason = null
        lastMark = InkazuriteMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkazuriteStage.Failed) {
            return
        }
        stage = when {
            !powderKnown -> InkazuriteStage.Empty
            degraded -> InkazuriteStage.Degraded
            else -> InkazuriteStage.Ready
        }
    }

    private fun reject(): AzuriteState {
        lastMark = InkazuriteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkazuriteStage.Failed
        lastMark = InkazuriteMark.INVALID
    }

    private fun publish(): AzuriteState {
        state = AzuriteState(
            spec = AzuriteSpec(azuritePowderG = powder, washTimes = wash),
            blueness = blueness,
            efflorescent = efflorescent,
        )
        return state
    }
}
