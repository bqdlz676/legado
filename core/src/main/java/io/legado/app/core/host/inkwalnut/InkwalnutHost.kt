package io.legado.app.core.host.inkwalnut

import kotlin.math.min

/**
 * 胡桃墨皮状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，果壳量 / 压榨力钳制、
 * 醇厚度折算与焦糊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hullWeightG 钳到 [0, 200]，越界计 clamped。
 * - ② pressForceN 钳到 [0, 500]，越界计 clamped。
 * - ③ mellowness = min(1, 果壳/200×0.6 + 压榨力/500×0.4)，钳到 [0, 1]。
 * - ④ pressForceN > 420 时 scorched=true，计 scorched。
 * - ⑤ 同壳同力幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / scorched）/ Empty（未设果壳）/ Failed。
 */
class InkwalnutHost {

    private companion object {
        /** 果壳量下限（克，判据①）。 */
        const val HULL_MIN = 0f

        /** 果壳量上限（克，判据①）。 */
        const val HULL_MAX = 200f

        /** 果壳量折算基准：200g 时果壳项为 1（判据③）。 */
        const val HULL_BASE = 200f

        /** 压榨力下限（牛，判据②）。 */
        const val FORCE_MIN = 0f

        /** 压榨力上限（牛，判据②）。 */
        const val FORCE_MAX = 500f

        /** 压榨力折算基准：500N 时压榨力项为 1（判据③）。 */
        const val FORCE_BASE = 500f

        /** 果壳项权重（判据③）。 */
        const val HULL_WEIGHT = 0.6f

        /** 压榨力项权重（判据③）。 */
        const val FORCE_WEIGHT = 0.4f

        /** 醇厚度下限（判据③）。 */
        const val MELLOW_MIN = 0f

        /** 醇厚度上限（判据③）。 */
        const val MELLOW_MAX = 1f

        /** 焦糊闸门：压榨力严格大于 420N 才计入（判据④）。 */
        const val SCORCH_GATE = 420f
    }

    /** 当前胡桃墨皮快照（不可变，外部只读）。 */
    var state: WalnutState = WalnutState(
        spec = WalnutSpec(hullWeightG = HULL_MIN, pressForceN = FORCE_MIN),
        mellowness = 0f,
        scorched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwalnutStage = InkwalnutStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwalnutMark = InkwalnutMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwalnutStats = InkwalnutStats.Empty
        private set

    /** 当前果壳量（已钳制）。 */
    private var hull: Float = HULL_MIN

    /** 当前压榨力（已钳制）。 */
    private var force: Float = FORCE_MIN

    /** 是否已设果壳量（判据⑥ Empty 口径）。 */
    private var hullKnown: Boolean = false

    /** 是否已设压榨力；未设前不触发焦糊标记，避免空数据误报。 */
    private var forceKnown: Boolean = false

    /** 当前焦糊标记（快照回读）。 */
    private var scorched: Boolean = false

    /** 当前醇厚度（快照回读）。 */
    private var mellowness: Float = 0f

    /** 上一条原始果壳量；用于判据⑤幂等比对。 */
    private var rawHull: Float? = null

    /** 上一条原始压榨力；用于判据⑤幂等比对。 */
    private var rawForce: Float? = null

    /** 降级置位：发生过 clamped / scorched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwalnutEvent): WalnutState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwalnutEvent.SetHull -> onSetHull(event.w)
            is InkwalnutEvent.SetForce -> onSetForce(event.f)
            InkwalnutEvent.Reset -> onReset()
        }
    }

    private fun onSetHull(w: Float): WalnutState {
        if (stage == InkwalnutStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("果壳量非有限值：$w")
            return state
        }
        hullKnown = true

        // 判据⑤：连续同壳同力幂等，早退不改状态，避免重复累加焦糊 / 钳制计数。
        val idempotent = rawHull != null && rawHull == w && rawForce != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwalnutMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < HULL_MIN || w > HULL_MAX
        hull = w.coerceIn(HULL_MIN, HULL_MAX)
        rawHull = w

        recomputeMellowness()
        // 焦糊由压榨力闸门判定：果壳事件只回读快照标记，不重复累计焦糊计数，避免同态双计。
        scorched = forceKnown && force > SCORCH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkwalnutMark.CLAMPED
        } else {
            lastMark = InkwalnutMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetForce(f: Float): WalnutState {
        if (stage == InkwalnutStage.Failed) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("压榨力非有限值：$f")
            return state
        }
        // 判据⑥：未设果壳时压榨力上报被拒，快照保持 Empty。
        if (!hullKnown) {
            return reject()
        }
        forceKnown = true

        // 判据⑤：连续同力同壳幂等，早退不改状态。
        val idempotent = rawHull != null && rawForce != null && rawForce == f
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwalnutMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < FORCE_MIN || f > FORCE_MAX
        force = f.coerceIn(FORCE_MIN, FORCE_MAX)
        rawForce = f

        recomputeMellowness()
        scorched = force > SCORCH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwalnutMark.CLAMPED
            }
            scorched -> {
                degraded = true
                stats = stats.copy(scorchedCount = stats.scorchedCount + 1)
                lastMark = InkwalnutMark.SCORCHED
            }
            else -> lastMark = InkwalnutMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：醇厚度 = min(1, 果壳/200×0.6 + 压榨力/500×0.4)，再钳到 [0, 1]。 */
    private fun recomputeMellowness() {
        val hullPart = hull / HULL_BASE * HULL_WEIGHT
        val forcePart = force / FORCE_BASE * FORCE_WEIGHT
        val rawMellow = hullPart + forcePart
        mellowness = min(MELLOW_MAX, rawMellow.coerceIn(MELLOW_MIN, MELLOW_MAX))
    }

    private fun onReset(): WalnutState {
        hull = HULL_MIN
        force = FORCE_MIN
        hullKnown = false
        forceKnown = false
        scorched = false
        mellowness = 0f
        rawHull = null
        rawForce = null
        degraded = false
        stage = InkwalnutStage.Empty
        reason = null
        lastMark = InkwalnutMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkwalnutStage.Failed) {
            return
        }
        stage = when {
            !hullKnown -> InkwalnutStage.Empty
            degraded -> InkwalnutStage.Degraded
            else -> InkwalnutStage.Ready
        }
    }

    private fun reject(): WalnutState {
        lastMark = InkwalnutMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkwalnutStage.Failed
        lastMark = InkwalnutMark.INVALID
    }

    private fun publish(): WalnutState {
        state = WalnutState(
            spec = WalnutSpec(hullWeightG = hull, pressForceN = force),
            mellowness = mellowness,
            scorched = scorched,
        )
        return state
    }
}
