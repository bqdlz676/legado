package io.legado.app.core.host.inksinopia

import kotlin.math.min

/**
 * 赭红墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿量钳制、
 * 砖红匀度折算与夹晶判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hematiteG 钳到 [0, 80]，越界计 clamped。
 * - ② grindingTurns 钳到 [0, 400]，越界计 clamped。
 * - ③ evenness = min(1, 矿量/80×0.4 + 圈数/400×0.6)，钳到 [0, 1]。
 * - ④ grindingTurns < 60 时 gritty=true，计 gritty。
 * - ⑤ 同矿量同圈数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / gritty）/ Empty（未设矿量）/ Failed。
 */
class InksinopiaHost {

    private companion object {
        /** 矿量下限（判据①）。 */
        const val HEM_MIN = 0f

        /** 矿量上限（判据①）。 */
        const val HEM_MAX = 80f

        /** 矿量折算基准：满匀度对应矿量 80g（判据③）。 */
        const val HEM_BASE = 80f

        /** 圈数下限（判据②）。 */
        const val TURNS_MIN = 0

        /** 圈数上限（判据②）。 */
        const val TURNS_MAX = 400

        /** 圈数折算基准：满匀度对应圈数 400（判据③）。 */
        const val TURNS_BASE = 400f

        /** 矿量项权重（判据③）。 */
        const val HEM_WEIGHT = 0.4f

        /** 圈数项权重（判据③）。 */
        const val TURNS_WEIGHT = 0.6f

        /** 匀度归一上限（判据③）。 */
        const val EVENNESS_MAX = 1f

        /** 夹晶闸门：圈数严格小于 60 判夹晶（判据④）。 */
        const val GRIT_GATE = 60
    }

    /** 当前赭墨快照（不可变，外部只读）。 */
    var state: SinopiaState = SinopiaState(
        spec = SinopiaSpec(hematiteG = 0f, grindingTurns = 0),
        evenness = 0f,
        gritty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksinopiaStage = InksinopiaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksinopiaMark = InksinopiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksinopiaStats = InksinopiaStats.Empty
        private set

    /** 当前矿量（已钳制）。 */
    private var hematite: Float = 0f

    /** 当前圈数（已钳制）。 */
    private var turns: Int = 0

    /** 是否已设矿量（判据⑥ Empty 口径）。 */
    private var hemKnown: Boolean = false

    /** 是否已设圈数；未设前不触发夹晶标记，避免空数据误报。 */
    private var turnsKnown: Boolean = false

    /** 当前夹晶标记（快照回读）。 */
    private var gritty: Boolean = false

    /** 当前砖红匀度（快照回读）。 */
    private var evenness: Float = 0f

    /** 上一条原始矿量；用于判据⑤幂等比对。 */
    private var rawHem: Float? = null

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 降级置位：发生过 clamped / gritty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksinopiaEvent): SinopiaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksinopiaEvent.SetHematite -> onSetHematite(event.g)
            is InksinopiaEvent.SetTurns -> onSetTurns(event.n)
            InksinopiaEvent.Reset -> onReset()
        }
    }

    private fun onSetHematite(g: Float): SinopiaState {
        if (stage == InksinopiaStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("矿量非有限值：$g")
            return state
        }
        hemKnown = true

        // 判据⑤：连续同矿量同圈数幂等，早退不改状态，避免重复累加夹晶 / 钳制计数。
        val idempotent = rawHem != null && rawHem == g && rawTurns != null && rawTurns == turns
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksinopiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < HEM_MIN || g > HEM_MAX
        hematite = g.coerceIn(HEM_MIN, HEM_MAX)
        rawHem = g
        rawTurns = turns

        recomputeEvenness()
        // 夹晶由圈数闸门判定：矿量事件只回读快照标记，不重复累计夹晶计数，避免同态双计。
        gritty = turnsKnown && turns < GRIT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InksinopiaMark.CLAMPED
        } else {
            lastMark = InksinopiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(n: Int): SinopiaState {
        if (stage == InksinopiaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设矿量时圈数上报被拒，快照保持 Empty。
        if (!hemKnown) {
            return reject()
        }
        turnsKnown = true

        // 判据⑤：连续同圈数同矿量幂等，早退不改状态。
        val idempotent = rawHem != null && rawTurns != null && rawTurns == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksinopiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        rawTurns = n

        recomputeEvenness()
        gritty = turns < GRIT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksinopiaMark.CLAMPED
            }
            gritty -> {
                degraded = true
                stats = stats.copy(grittyCount = stats.grittyCount + 1)
                lastMark = InksinopiaMark.GRITTY
            }
            else -> lastMark = InksinopiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：匀度 = min(1, 矿量/80×0.4 + 圈数/400×0.6)，再钳到 [0, 1]。 */
    private fun recomputeEvenness() {
        val hemPart = hematite / HEM_BASE * HEM_WEIGHT
        val turnsPart = turns.toFloat() / TURNS_BASE * TURNS_WEIGHT
        val rawEvenness = hemPart + turnsPart
        evenness = min(EVENNESS_MAX, rawEvenness.coerceIn(0f, EVENNESS_MAX))
    }

    private fun onReset(): SinopiaState {
        hematite = 0f
        turns = 0
        hemKnown = false
        turnsKnown = false
        gritty = false
        evenness = 0f
        rawHem = null
        rawTurns = null
        degraded = false
        stage = InksinopiaStage.Empty
        reason = null
        lastMark = InksinopiaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksinopiaStage.Failed) {
            return
        }
        stage = when {
            !hemKnown -> InksinopiaStage.Empty
            degraded -> InksinopiaStage.Degraded
            else -> InksinopiaStage.Ready
        }
    }

    private fun reject(): SinopiaState {
        lastMark = InksinopiaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksinopiaStage.Failed
        lastMark = InksinopiaMark.INVALID
    }

    private fun publish(): SinopiaState {
        state = SinopiaState(
            spec = SinopiaSpec(hematiteG = hematite, grindingTurns = turns),
            evenness = evenness,
            gritty = gritty,
        )
        return state
    }
}
