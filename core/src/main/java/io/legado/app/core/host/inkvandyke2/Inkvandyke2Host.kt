package io.legado.app.core.host.inkvandyke2

import kotlin.math.min

/**
 * 凡戴克褐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，土份 / 油量钳制、
 * 透明感折算与发浊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① earthParts 钳到 [0, 16]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ translucency = min(1, 份/16×0.55 + 油量×0.45)，再钳到 [0, 1]。
 * - ④ oilRatio > 0.8f 时 muddy=true，计 muddy。
 * - ⑤ 同土份同油量幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / muddy）/ Empty（未设土份）/ Failed。
 */
class Inkvandyke2Host {

    private companion object {

        /** 土份下限（判据①）。 */
        const val EARTH_MIN = 0

        /** 土份上限（判据①）。 */
        const val EARTH_MAX = 16

        /** 土份折算基准：16 份时土份项为 1（判据③）。 */
        const val EARTH_BASE = 16f

        /** 土份项权重（判据③）。 */
        const val EARTH_WEIGHT = 0.55f

        /** 油量比下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油量比上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 油量项权重（判据③）。 */
        const val OIL_WEIGHT = 0.45f

        /** 发浊闸门：油量比严格大于 0.8 才计入发浊（判据④）。 */
        const val MUDDY_GATE = 0.8f

        /** 透明感下限（判据③）。 */
        const val TRANS_MIN = 0f

        /** 透明感上限（判据③）。 */
        const val TRANS_MAX = 1f
    }

    /** 当前褐墨快照（不可变，外部只读）。 */
    var state: Inkvandyke2State = Inkvandyke2State(
        spec = Inkvandyke2Spec(earthParts = EARTH_MIN, oilRatio = OIL_MIN),
        translucency = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkvandyke2Stage = Inkvandyke2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkvandyke2Mark = Inkvandyke2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkvandyke2Stats = Inkvandyke2Stats.Empty
        private set

    /** 当前土份（已钳制）。 */
    private var earth: Int = EARTH_MIN

    /** 当前油量比（已钳制）。 */
    private var oil: Float = OIL_MIN

    /** 是否已设土份（判据⑥ Empty 口径）。 */
    private var earthKnown: Boolean = false

    /** 当前发浊标记（快照回读）。 */
    private var muddy: Boolean = false

    /** 当前透明感（快照回读）。 */
    private var translucency: Float = 0f

    /** 上一条原始土份；用于判据⑤幂等比对。 */
    private var rawEarth: Int? = null

    /** 上一条原始油量；用于判据⑤幂等比对。 */
    private var rawOil: Float? = null

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkvandyke2Event): Inkvandyke2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkvandyke2Event.SetEarth -> onSetEarth(event.n)
            is Inkvandyke2Event.SetOil -> onSetOil(event.v)
            Inkvandyke2Event.Reset -> onReset()
        }
    }

    private fun onSetEarth(n: Int): Inkvandyke2State {
        if (stage == Inkvandyke2Stage.Failed) {
            return reject()
        }
        earthKnown = true

        // 判据⑤：连续同土份同油量幂等，早退不改状态，避免重复累计发浊 / 钳制计数。
        val idempotent = rawEarth != null && rawEarth == n && rawOil != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkvandyke2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < EARTH_MIN || n > EARTH_MAX
        earth = n.coerceIn(EARTH_MIN, EARTH_MAX)
        rawEarth = n

        recomputeTranslucency()
        // 发浊由油量闸门判定：土份事件只回读快照标记，不重复累计发浊计数，避免同态双计。
        muddy = oil > MUDDY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkvandyke2Mark.CLAMPED
            }
            muddy -> {
                degraded = true
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
                lastMark = Inkvandyke2Mark.MUDDY
            }
            else -> lastMark = Inkvandyke2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(v: Float): Inkvandyke2State {
        if (stage == Inkvandyke2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设土份时油量上报被拒，快照保持 Empty。
        if (!earthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("油量比非有限值：$v")
            return state
        }

        // 判据⑤：连续同油量同土份幂等，早退不改状态。
        val idempotent = rawEarth != null && rawOil != null && rawOil == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkvandyke2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < OIL_MIN || v > OIL_MAX
        oil = v.coerceIn(OIL_MIN, OIL_MAX)
        rawOil = v

        recomputeTranslucency()
        muddy = oil > MUDDY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkvandyke2Mark.CLAMPED
            }
            muddy -> {
                degraded = true
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
                lastMark = Inkvandyke2Mark.MUDDY
            }
            else -> lastMark = Inkvandyke2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：translucency = min(1, 份/16×0.55 + 油量×0.45)，再钳到 [0, 1]。 */
    private fun recomputeTranslucency() {
        val earthPart = earth.toFloat() / EARTH_BASE * EARTH_WEIGHT
        val oilPart = oil * OIL_WEIGHT
        val rawTranslucency = earthPart + oilPart
        translucency = min(TRANS_MAX, rawTranslucency.coerceIn(TRANS_MIN, TRANS_MAX))
    }

    private fun onReset(): Inkvandyke2State {
        earth = EARTH_MIN
        oil = OIL_MIN
        earthKnown = false
        muddy = false
        translucency = 0f
        rawEarth = null
        rawOil = null
        degraded = false
        stage = Inkvandyke2Stage.Empty
        reason = null
        lastMark = Inkvandyke2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkvandyke2Stage.Failed) {
            return
        }
        stage = when {
            !earthKnown -> Inkvandyke2Stage.Empty
            degraded -> Inkvandyke2Stage.Degraded
            else -> Inkvandyke2Stage.Ready
        }
    }

    private fun reject(): Inkvandyke2State {
        lastMark = Inkvandyke2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkvandyke2Stage.Failed
        lastMark = Inkvandyke2Mark.INVALID
    }

    private fun publish(): Inkvandyke2State {
        state = Inkvandyke2State(
            spec = Inkvandyke2Spec(earthParts = earth, oilRatio = oil),
            translucency = translucency,
            muddy = muddy,
        )
        return state
    }
}
