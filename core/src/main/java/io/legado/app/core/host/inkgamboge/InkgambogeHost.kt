package io.legado.app.core.host.inkgamboge

import kotlin.math.abs
import kotlin.math.min

/**
 * 藤黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，脂量钳制、
 * 透亮折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gambogeResinG 钳到 [0, 50]，越界计 clamped。
 * - ② waterTempC 钳到 [10, 100]，越界计 clamped。
 * - ③ brightness = min(1, 脂量/50×0.6 + (1 − |水温−55|/100)×0.4)，钳到 [0, 1]。
 * - ④ waterTempC > 85 时 dulled=true，计 dulled。
 * - ⑤ 同脂量同水温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dulled）/ Empty（未设脂量）/ Failed。
 */
class InkgambogeHost {

    private companion object {
        /** 脂量下限（判据①）。 */
        const val RESIN_MIN = 0f

        /** 脂量上限（判据①）。 */
        const val RESIN_MAX = 50f

        /** 水温下限（判据②）。 */
        const val TEMP_MIN = 10f

        /** 水温上限（判据②）。 */
        const val TEMP_MAX = 100f

        /** 脂量折算分母：满透亮对应 50g 脂量（判据③）。 */
        const val RESIN_BASE = 50f

        /** 脂量权重（判据③）。 */
        const val RESIN_WEIGHT = 0.6f

        /** 水温权重（判据③）。 */
        const val TEMP_WEIGHT = 0.4f

        /** 水温理想值：偏离该值越远透亮越低（判据③）。 */
        const val TEMP_IDEAL = 55f

        /** 水温折算满幅：偏离 100℃ 视为水温项归零（判据③）。 */
        const val TEMP_SPREAD = 100f

        /** 透亮归一上限（判据③）。 */
        const val BRIGHTNESS_MAX = 1f

        /** 发暗阈值：水温严格高于该值判发暗（判据④）。 */
        const val DULL_THRESHOLD = 85f
    }

    /** 当前藤黄墨快照（不可变，外部只读）。 */
    var state: GambogeState = GambogeState(
        spec = GambogeSpec(gambogeResinG = 0f, waterTempC = 0f),
        brightness = 0f,
        dulled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgambogeStage = InkgambogeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgambogeMark = InkgambogeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgambogeStats = InkgambogeStats.Empty
        private set

    /** 当前脂量（已钳制）。 */
    private var resinG: Float = 0f

    /** 当前水温（已钳制）。 */
    private var tempC: Float = 0f

    /** 是否已设脂量（判据⑥ Empty 口径）。 */
    private var resinKnown: Boolean = false

    /** 是否已设水温；未上报前发暗标记不触发，避免 0 水温误报。 */
    private var tempKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var dulled: Boolean = false

    /** 当前透亮值（快照回读）。 */
    private var brightness: Float = 0f

    /** 上一条原始脂量；用于判据⑤幂等比对。 */
    private var rawResin: Float? = null

    /** 上一条原始水温；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 降级置位：发生过 clamped / dulled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgambogeEvent): GambogeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgambogeEvent.SetResin -> onSetResin(event.g)
            is InkgambogeEvent.SetTemp -> onSetTemp(event.t)
            InkgambogeEvent.Reset -> onReset()
        }
    }

    private fun onSetResin(g: Float): GambogeState {
        if (stage == InkgambogeStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("藤黄脂量非有限值：$g")
            return state
        }
        resinKnown = true

        // 判据⑤：连续同脂量同水温幂等，早退不改状态，避免重复累加发暗 / 钳制计数。
        val idempotent = rawResin != null && rawResin == g && rawTemp != null && rawTemp == tempC
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgambogeMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < RESIN_MIN || g > RESIN_MAX
        resinG = g.coerceIn(RESIN_MIN, RESIN_MAX)
        rawResin = g
        rawTemp = tempC

        recomputeBrightness()
        dulled = tempKnown && tempC > DULL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgambogeMark.CLAMPED
            }
            dulled -> {
                degraded = true
                stats = stats.copy(dulledCount = stats.dulledCount + 1)
                lastMark = InkgambogeMark.DULLED
            }
            else -> lastMark = InkgambogeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): GambogeState {
        if (stage == InkgambogeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设脂量时水温上报被拒，快照保持 Empty。
        if (!resinKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("水温非有限值：$t")
            return state
        }

        // 判据⑤：连续同水温同脂量幂等，早退不改状态。
        val idempotent = rawResin != null && rawTemp != null && rawTemp == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgambogeMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        tempC = t.coerceIn(TEMP_MIN, TEMP_MAX)
        tempKnown = true
        rawTemp = t

        recomputeBrightness()
        dulled = tempC > DULL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgambogeMark.CLAMPED
            }
            dulled -> {
                degraded = true
                stats = stats.copy(dulledCount = stats.dulledCount + 1)
                lastMark = InkgambogeMark.DULLED
            }
            else -> lastMark = InkgambogeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GambogeState {
        resinG = 0f
        tempC = 0f
        resinKnown = false
        tempKnown = false
        dulled = false
        brightness = 0f
        rawResin = null
        rawTemp = null
        degraded = false
        stage = InkgambogeStage.Empty
        reason = null
        lastMark = InkgambogeMark.PLAIN
        return publish()
    }

    /** 判据③：透亮 = min(1, 脂量/50×0.6 + (1 − |水温−55|/100)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeBrightness() {
        val resinRatio = resinG / RESIN_BASE
        val tempGap = abs(tempC - TEMP_IDEAL) / TEMP_SPREAD
        val raw = resinRatio * RESIN_WEIGHT + (1f - tempGap) * TEMP_WEIGHT
        brightness = min(BRIGHTNESS_MAX, raw.coerceIn(0f, BRIGHTNESS_MAX))
    }

    private fun refreshStage() {
        if (stage == InkgambogeStage.Failed) {
            return
        }
        stage = when {
            !resinKnown -> InkgambogeStage.Empty
            degraded -> InkgambogeStage.Degraded
            else -> InkgambogeStage.Ready
        }
    }

    private fun reject(): GambogeState {
        lastMark = InkgambogeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // INVALID 收口独立于拒数：非有限输入进 Failed，不计 rejectedCount，待 Reset 或接线侧复位。
        reason = reasonText
        stage = InkgambogeStage.Failed
        lastMark = InkgambogeMark.INVALID
    }

    private fun publish(): GambogeState {
        state = GambogeState(
            spec = GambogeSpec(gambogeResinG = resinG, waterTempC = tempC),
            brightness = brightness,
            dulled = dulled,
        )
        return state
    }
}
