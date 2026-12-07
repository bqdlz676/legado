package io.legado.app.core.host.inkdragonblood2

import kotlin.math.min

/**
 * 龙血褐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，树脂份 / 酒精比钳制、
 * 深沉度折算与发浑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① resinParts 钳到 [0, 20]，越界计 clamped。
 * - ② spiritRatio 钳到 [0, 1]，越界计 clamped；NaN / 无穷大落 Failed。
 * - ③ depth = min(1, 份/20×0.7 + 酒精×0.3)，再钳到 [0, 1]。
 * - ④ spiritRatio > 0.8f 时 cloudy=true，计 cloudy。
 * - ⑤ 同份同比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cloudy）/ Empty（未设树脂份）/ Failed。
 */
class Inkdragonblood2Host {

    private companion object {

        /** 树脂份下限（判据①）。 */
        const val RESIN_MIN = 0

        /** 树脂份上限（判据①）。 */
        const val RESIN_MAX = 20

        /** 酒精比下限（判据②）。 */
        const val SPIRIT_MIN = 0f

        /** 酒精比上限（判据②）。 */
        const val SPIRIT_MAX = 1f

        /** 发浑闸门：酒精比严格大于此值才计入发浑（判据④）。 */
        const val CLOUDY_GATE = 0.8f

        /** 树脂份折合深沉度权重（判据③）。 */
        const val WEIGHT_RESIN = 0.7f

        /** 酒精比折合深沉度权重（判据③）。 */
        const val WEIGHT_SPIRIT = 0.3f
    }

    /** 当前龙血褐快照（不可变，外部只读）。 */
    var state: Inkdragonblood2State = Inkdragonblood2State(
        spec = Inkdragonblood2Spec(resinParts = RESIN_MIN, spiritRatio = SPIRIT_MIN),
        depth = 0f,
        cloudy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkdragonblood2Stage = Inkdragonblood2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkdragonblood2Mark = Inkdragonblood2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkdragonblood2Stats = Inkdragonblood2Stats.Empty
        private set

    /** 当前树脂份（已钳制）。 */
    private var resin: Int = RESIN_MIN

    /** 当前酒精比（已钳制）。 */
    private var spirit: Float = SPIRIT_MIN

    /** 是否已设树脂份（判据⑥ Empty 口径）。 */
    private var resinKnown: Boolean = false

    /** 当前发浑标记（快照回读）。 */
    private var cloudy: Boolean = false

    /** 当前深沉度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始树脂份；用于判据⑤幂等比对。 */
    private var rawResin: Int? = null

    /** 上一条原始酒精比；用于判据⑤幂等比对。 */
    private var rawSpirit: Float? = null

    /** 降级置位：发生过 clamped / cloudy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkdragonblood2Event): Inkdragonblood2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkdragonblood2Event.SetResin -> onSetResin(event.n)
            is Inkdragonblood2Event.SetSpirit -> onSetSpirit(event.v)
            Inkdragonblood2Event.Reset -> onReset()
        }
    }

    private fun onSetResin(n: Int): Inkdragonblood2State {
        if (stage == Inkdragonblood2Stage.Failed) {
            return reject()
        }

        // 判据⑤：连续同份同比幂等，早退不改状态，避免重复累计发浑 / 钳制计数。
        val idempotent = rawResin != null && rawResin == n && rawSpirit != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkdragonblood2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RESIN_MIN || n > RESIN_MAX
        resin = n.coerceIn(RESIN_MIN, RESIN_MAX)
        rawResin = n
        resinKnown = true

        recomputeDepth()
        cloudy = spirit > CLOUDY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkdragonblood2Mark.CLAMPED
            }
            cloudy -> {
                degraded = true
                stats = stats.copy(cloudyCount = stats.cloudyCount + 1)
                lastMark = Inkdragonblood2Mark.CLOUDY
            }
            else -> lastMark = Inkdragonblood2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpirit(v: Float): Inkdragonblood2State {
        if (stage == Inkdragonblood2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设树脂份时酒精比上报被拒，快照保持 Empty。
        if (!resinKnown) {
            return reject()
        }
        // 判据②：非有限浮点值直接落 Failed，不进入钳制 / 幂等路径。
        if (v.isNaN() || v.isInfinite()) {
            fail("酒精比含非有限浮点值：$v")
            return state
        }

        // 判据⑤：连续同比同份幂等，早退不改状态。
        val idempotent = rawResin != null && rawSpirit != null && rawSpirit == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkdragonblood2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SPIRIT_MIN || v > SPIRIT_MAX
        spirit = v.coerceIn(SPIRIT_MIN, SPIRIT_MAX)
        rawSpirit = v

        recomputeDepth()
        cloudy = spirit > CLOUDY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkdragonblood2Mark.CLAMPED
            }
            cloudy -> {
                degraded = true
                stats = stats.copy(cloudyCount = stats.cloudyCount + 1)
                lastMark = Inkdragonblood2Mark.CLOUDY
            }
            else -> lastMark = Inkdragonblood2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：depth = min(1, 份/20×0.7 + 酒精×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val resinPart = resin.toFloat() / RESIN_MAX.toFloat() * WEIGHT_RESIN
        val spiritPart = spirit * WEIGHT_SPIRIT
        depth = min(1f, resinPart + spiritPart).coerceIn(0f, 1f)
    }

    private fun onReset(): Inkdragonblood2State {
        resin = RESIN_MIN
        spirit = SPIRIT_MIN
        resinKnown = false
        cloudy = false
        depth = 0f
        rawResin = null
        rawSpirit = null
        degraded = false
        stage = Inkdragonblood2Stage.Empty
        reason = null
        lastMark = Inkdragonblood2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkdragonblood2Stage.Failed) {
            return
        }
        stage = when {
            !resinKnown -> Inkdragonblood2Stage.Empty
            degraded -> Inkdragonblood2Stage.Degraded
            else -> Inkdragonblood2Stage.Ready
        }
    }

    private fun reject(): Inkdragonblood2State {
        lastMark = Inkdragonblood2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkdragonblood2Stage.Failed
        lastMark = Inkdragonblood2Mark.INVALID
    }

    private fun publish(): Inkdragonblood2State {
        state = Inkdragonblood2State(
            spec = Inkdragonblood2Spec(resinParts = resin, spiritRatio = spirit),
            depth = depth,
            cloudy = cloudy,
        )
        return state
    }
}
