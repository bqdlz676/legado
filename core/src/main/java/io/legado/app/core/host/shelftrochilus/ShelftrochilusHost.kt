package io.legado.app.core.host.shelftrochilus

import kotlin.math.min

/**
 * 涡卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数 / 半径钳制、
 * 紧密度折算与散卷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① coilTurns 钳到 [1, 7]，越界计 clamped。
 * - ② innerRadiusMm 钳到 [2, 40]，越界计 clamped。
 * - ③ tightness = min(1, 圈数/7×0.55 + (40−半径)/38×0.45)，钳到 [0, 1]。
 * - ④ innerRadiusMm > 30mm 时 uncoiled=true，计 uncoiled；散卷判定需半径齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同圈数同半径幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / uncoiled）/ Empty（未设圈数）/ Failed。
 */
class ShelftrochilusHost {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val TURNS_MIN = 1

        /** 圈数上限（判据①）。 */
        const val TURNS_MAX = 7

        /** 圈数折算基准：7 圈时圈数项为 1（判据③）。 */
        const val TURNS_BASE = 7f

        /** 半径下限（判据②）。 */
        const val RADIUS_MIN = 2f

        /** 半径上限（判据②）。 */
        const val RADIUS_MAX = 40f

        /** 半径折算跨度：40−2=38（判据③）。 */
        const val RADIUS_SPAN = 38f

        /** 圈数项紧密度权重（判据③）。 */
        const val TURNS_WEIGHT = 0.55f

        /** 半径项紧密度权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.45f

        /** 紧密度下限（判据③）。 */
        const val TIGHT_MIN = 0f

        /** 紧密度上限（判据③）。 */
        const val TIGHT_MAX = 1f

        /** 散卷闸门：半径严格大于 30mm 才计入（判据④）。 */
        const val UNCOILED_GATE = 30f
    }

    /** 当前涡卷快照（不可变，外部只读）。 */
    var state: TrochilusState = TrochilusState(
        spec = TrochilusSpec(coilTurns = TURNS_MIN, innerRadiusMm = RADIUS_MIN),
        tightness = 0f,
        uncoiled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftrochilusStage = ShelftrochilusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftrochilusMark = ShelftrochilusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftrochilusStats = ShelftrochilusStats.Empty
        private set

    /** 当前圈数（已钳制）。 */
    private var turns: Int = TURNS_MIN

    /** 当前内旋半径（已钳制）。 */
    private var radius: Float = RADIUS_MIN

    /** 是否已设圈数（判据⑥ Empty 口径）。 */
    private var turnsKnown: Boolean = false

    /** 是否已设半径；未设前不触发散卷标记，避免空数据误报。 */
    private var radiusKnown: Boolean = false

    /** 当前散卷标记（快照回读）。 */
    private var uncoiled: Boolean = false

    /** 当前紧密度（快照回读）。 */
    private var tightness: Float = 0f

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 降级置位：发生过 clamped / uncoiled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftrochilusEvent): TrochilusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftrochilusEvent.SetTurns -> onSetTurns(event.n)
            is ShelftrochilusEvent.SetRadius -> onSetRadius(event.v)
            ShelftrochilusEvent.Reset -> onReset()
        }
    }

    private fun onSetTurns(n: Int): TrochilusState {
        if (stage == ShelftrochilusStage.Failed) {
            return reject()
        }
        turnsKnown = true

        // 判据⑤：连续同圈数同半径幂等，早退不改状态，避免重复累加散卷 / 钳制计数。
        val idempotent = rawTurns != null && rawTurns == n && rawRadius != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftrochilusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        rawTurns = n

        recomputeTightness()
        // 散卷由半径闸门判定：圈数事件只回读快照标记，不重复累计散卷计数，避免同态双计。
        uncoiled = radiusKnown && radius > UNCOILED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelftrochilusMark.CLAMPED
        } else {
            lastMark = ShelftrochilusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRadius(v: Float): TrochilusState {
        if (stage == ShelftrochilusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("内旋半径非有限值：$v")
            return state
        }
        // 判据⑥：未设圈数时半径上报被拒，快照保持 Empty。
        if (!turnsKnown) {
            return reject()
        }
        radiusKnown = true

        // 判据⑤：连续同半径同圈数幂等，早退不改状态。
        val idempotent = rawTurns != null && rawRadius != null && rawRadius == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftrochilusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RADIUS_MIN || v > RADIUS_MAX
        radius = v.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = v

        recomputeTightness()
        val wasUncoiled = uncoiled
        val uncoiledNow = radius > UNCOILED_GATE
        uncoiled = uncoiledNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftrochilusMark.CLAMPED
            }
            uncoiledNow -> {
                degraded = true
                if (!wasUncoiled) {
                    stats = stats.copy(uncoiledCount = stats.uncoiledCount + 1)
                }
                lastMark = ShelftrochilusMark.UNCOILED
            }
            else -> lastMark = ShelftrochilusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：紧密度 = min(1, 圈数/7×0.55 + (40−半径)/38×0.45)，再钳到 [0, 1]。 */
    private fun recomputeTightness() {
        val turnsPart = turns.toFloat() / TURNS_BASE * TURNS_WEIGHT
        val radiusPart = (RADIUS_MAX - radius) / RADIUS_SPAN * RADIUS_WEIGHT
        val rawTight = turnsPart + radiusPart
        tightness = min(TIGHT_MAX, rawTight.coerceIn(TIGHT_MIN, TIGHT_MAX))
    }

    private fun onReset(): TrochilusState {
        turns = TURNS_MIN
        radius = RADIUS_MIN
        turnsKnown = false
        radiusKnown = false
        uncoiled = false
        tightness = 0f
        rawTurns = null
        rawRadius = null
        degraded = false
        stage = ShelftrochilusStage.Empty
        reason = null
        lastMark = ShelftrochilusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelftrochilusStage.Failed) {
            return
        }
        stage = when {
            !turnsKnown -> ShelftrochilusStage.Empty
            degraded -> ShelftrochilusStage.Degraded
            else -> ShelftrochilusStage.Ready
        }
    }

    private fun reject(): TrochilusState {
        lastMark = ShelftrochilusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelftrochilusStage.Failed
        lastMark = ShelftrochilusMark.INVALID
    }

    private fun publish(): TrochilusState {
        state = TrochilusState(
            spec = TrochilusSpec(coilTurns = turns, innerRadiusMm = radius),
            tightness = tightness,
            uncoiled = uncoiled,
        )
        return state
    }
}
