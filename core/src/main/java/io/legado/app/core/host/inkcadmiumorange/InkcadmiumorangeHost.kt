package io.legado.app.core.host.inkcadmiumorange

import kotlin.math.min

/**
 * 镉橙状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，红 / 黄占比钳制、
 * 热度折算与发浊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① redShare 钳到 [0, 1]，越界计 clamped。
 * - ② yellowShare 钳到 [0, 1]，越界计 clamped。
 * - ③ heat = min(1, 红×0.5 + 黄×0.5)，钳到 [0, 1]。
 * - ④ yellowShare > redShare×2 时 muddy=true，计 muddy。
 * - ⑤ 同红同黄幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / muddy）/ Empty（未设镉红）/ Failed。
 */
class InkcadmiumorangeHost {

    private companion object {
        /** 占比下限（判据①②）。 */
        const val SHARE_MIN = 0f

        /** 占比上限（判据①②）。 */
        const val SHARE_MAX = 1f

        /** 红项权重（判据③）。 */
        const val RED_WEIGHT = 0.5f

        /** 黄项权重（判据③）。 */
        const val YELLOW_WEIGHT = 0.5f

        /** 热度下限（判据③）。 */
        const val HEAT_MIN = 0f

        /** 热度上限（判据③）。 */
        const val HEAT_MAX = 1f

        /** 发浊倍数：黄严格大于红的两倍才计入（判据④）。 */
        const val MUDDY_RATIO = 2f
    }

    /** 当前镉橙快照（不可变，外部只读）。 */
    var state: CadmiumorangeState = CadmiumorangeState(
        spec = CadmiumorangeSpec(redShare = SHARE_MIN, yellowShare = SHARE_MIN),
        heat = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CadmiumorangeStage = CadmiumorangeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CadmiumorangeMark = CadmiumorangeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcadmiumorangeStats = InkcadmiumorangeStats.Empty
        private set

    /** 当前镉红占比（已钳制）。 */
    private var red: Float = SHARE_MIN

    /** 当前镉黄占比（已钳制）。 */
    private var yellow: Float = SHARE_MIN

    /** 是否已设镉红（判据⑥ Empty 口径）。 */
    private var redKnown: Boolean = false

    /** 是否已设镉黄；未设前不触发发浊标记，避免空数据误报。 */
    private var yellowKnown: Boolean = false

    /** 当前发浊标记（快照回读）。 */
    private var muddy: Boolean = false

    /** 当前热度（快照回读）。 */
    private var heat: Float = 0f

    /** 上一条原始红占比；用于判据⑤幂等比对。 */
    private var rawRed: Float? = null

    /** 上一条原始黄占比；用于判据⑤幂等比对。 */
    private var rawYellow: Float? = null

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CadmiumorangeEvent): CadmiumorangeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CadmiumorangeEvent.SetRed -> onSetRed(event.v)
            is CadmiumorangeEvent.SetYellow -> onSetYellow(event.v)
            CadmiumorangeEvent.Reset -> onReset()
        }
    }

    private fun onSetRed(v: Float): CadmiumorangeState {
        if (stage == CadmiumorangeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("镉红占比非有限值：$v")
            return state
        }
        redKnown = true

        // 判据⑤：连续同红同黄幂等，早退不改状态，避免重复累加发浊 / 钳制计数。
        val idempotent = rawRed != null && rawRed == v && rawYellow != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CadmiumorangeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SHARE_MIN || v > SHARE_MAX
        red = v.coerceIn(SHARE_MIN, SHARE_MAX)
        rawRed = v

        recomputeHeat()
        // 发浊由黄 / 红倍数判定：红事件只回读快照标记，不重复累计发浊计数，避免同态双计。
        muddy = yellowKnown && yellow > red * MUDDY_RATIO
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = CadmiumorangeMark.CLAMPED
        } else {
            lastMark = CadmiumorangeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetYellow(v: Float): CadmiumorangeState {
        if (stage == CadmiumorangeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("镉黄占比非有限值：$v")
            return state
        }
        // 判据⑥：未设镉红时黄占比上报被拒，快照保持 Empty。
        if (!redKnown) {
            return reject()
        }
        yellowKnown = true

        // 判据⑤：连续同黄同红幂等，早退不改状态。
        val idempotent = rawRed != null && rawYellow != null && rawYellow == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CadmiumorangeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SHARE_MIN || v > SHARE_MAX
        yellow = v.coerceIn(SHARE_MIN, SHARE_MAX)
        rawYellow = v

        recomputeHeat()
        val wasMuddy = muddy
        val muddyNow = yellow > red * MUDDY_RATIO
        muddy = muddyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = CadmiumorangeMark.CLAMPED
            }
            muddyNow -> {
                degraded = true
                if (!wasMuddy) {
                    stats = stats.copy(muddyCount = stats.muddyCount + 1)
                }
                lastMark = CadmiumorangeMark.MUDDY
            }
            else -> lastMark = CadmiumorangeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：热度 = min(1, 红×0.5 + 黄×0.5)，再钳到 [0, 1]。 */
    private fun recomputeHeat() {
        val redPart = red * RED_WEIGHT
        val yellowPart = yellow * YELLOW_WEIGHT
        val rawHeat = redPart + yellowPart
        heat = min(HEAT_MAX, rawHeat.coerceIn(HEAT_MIN, HEAT_MAX))
    }

    private fun onReset(): CadmiumorangeState {
        red = SHARE_MIN
        yellow = SHARE_MIN
        redKnown = false
        yellowKnown = false
        muddy = false
        heat = 0f
        rawRed = null
        rawYellow = null
        degraded = false
        stage = CadmiumorangeStage.Empty
        reason = null
        lastMark = CadmiumorangeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == CadmiumorangeStage.Failed) {
            return
        }
        stage = when {
            !redKnown -> CadmiumorangeStage.Empty
            degraded -> CadmiumorangeStage.Degraded
            else -> CadmiumorangeStage.Ready
        }
    }

    private fun reject(): CadmiumorangeState {
        lastMark = CadmiumorangeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = CadmiumorangeStage.Failed
        lastMark = CadmiumorangeMark.INVALID
    }

    private fun publish(): CadmiumorangeState {
        state = CadmiumorangeState(
            spec = CadmiumorangeSpec(redShare = red, yellowShare = yellow),
            heat = heat,
            muddy = muddy,
        )
        return state
    }
}
