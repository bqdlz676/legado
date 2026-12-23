package io.legado.app.core.host.inknaplesyellow

import io.legado.app.core.host.inknaplesyellow.InknaplesyellowEvent
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowMark
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowStage
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowStats
import io.legado.app.core.host.inknaplesyellow.NaplesyellowSpec
import io.legado.app.core.host.inknaplesyellow.NaplesyellowState
import kotlin.math.min

/**
 * 拿浦黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 含锡钳制、
 * 暖黄明度折算与发黑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① purity 钳到 [0, 1]，越界计 clamped。
 * - ② tinRatio 钳到 [0, 0.4]，越界计 clamped。
 * - ③ brightness = min(1, 纯度×0.7 + 含锡/0.4×0.3)，钳到 [0, 1]。
 * - ④ tinRatio > 0.25 时 blackened=true，计 blackened。
 * - ⑤ 同纯同锡幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / blackened）/ Empty（未设纯度）/ Failed。
 */
class InknaplesyellowHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val PURITY_WEIGHT = 0.7f

        /** 含锡比下限（判据②）。 */
        const val TIN_MIN = 0f

        /** 含锡比上限（判据②）。 */
        const val TIN_MAX = 0.4f

        /** 含锡折算基准：0.4 时含锡项为 1（判据③）。 */
        const val TIN_BASE = 0.4f

        /** 含锡项权重（判据③）。 */
        const val TIN_WEIGHT = 0.3f

        /** 明度下限（判据③）。 */
        const val BRIGHT_MIN = 0f

        /** 明度上限（判据③）。 */
        const val BRIGHT_MAX = 1f

        /** 发黑闸门：含锡比严格大于 0.25 才计入发黑（判据④）。 */
        const val BLACKEN_GATE = 0.25f
    }

    /** 当前拿浦黄墨快照（不可变，外部只读）。 */
    var state: NaplesyellowState = NaplesyellowState(
        spec = NaplesyellowSpec(purity = PURITY_MIN, tinRatio = TIN_MIN),
        brightness = 0f,
        blackened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InknaplesyellowStage = InknaplesyellowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InknaplesyellowMark = InknaplesyellowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InknaplesyellowStats = InknaplesyellowStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前含锡比（已钳制）。 */
    private var tin: Float = TIN_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 是否已设含锡；未设前不触发发黑标记，避免空数据误报。 */
    private var tinKnown: Boolean = false

    /** 当前发黑标记（快照回读）。 */
    private var blackened: Boolean = false

    /** 当前暖黄明度（快照回读）。 */
    private var brightness: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始含锡比；用于判据⑤幂等比对。 */
    private var rawTin: Float? = null

    /** 降级置位：发生过 clamped / blackened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InknaplesyellowEvent): NaplesyellowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InknaplesyellowEvent.SetPurity -> onSetPurity(event.v)
            is InknaplesyellowEvent.SetTin -> onSetTin(event.v)
            InknaplesyellowEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(v: Float): NaplesyellowState {
        if (stage == InknaplesyellowStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("纯度非有限值：$v")
            return state
        }
        purityKnown = true

        // 判据⑤：连续同纯同锡幂等，早退不改状态，避免重复累加发黑 / 钳制计数。
        val idempotent = rawPurity != null && rawPurity == v && rawTin != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InknaplesyellowMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PURITY_MIN || v > PURITY_MAX
        purity = v.coerceIn(PURITY_MIN, PURITY_MAX)
        rawPurity = v

        recomputeBrightness()
        // 发黑由含锡闸门判定：纯度事件只回读快照标记，不重复累计发黑计数，避免同态双计。
        blackened = tinKnown && tin > BLACKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InknaplesyellowMark.CLAMPED
            }
            blackened -> {
                degraded = true
                stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
                lastMark = InknaplesyellowMark.BLACKENED
            }
            else -> lastMark = InknaplesyellowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTin(v: Float): NaplesyellowState {
        if (stage == InknaplesyellowStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时含锡上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("含锡比非有限值：$v")
            return state
        }
        tinKnown = true

        // 判据⑤：连续同锡同纯幂等，早退不改状态。
        val idempotent = rawPurity != null && rawTin != null && rawTin == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InknaplesyellowMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TIN_MIN || v > TIN_MAX
        tin = v.coerceIn(TIN_MIN, TIN_MAX)
        rawTin = v

        recomputeBrightness()
        blackened = tin > BLACKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InknaplesyellowMark.CLAMPED
            }
            blackened -> {
                degraded = true
                stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
                lastMark = InknaplesyellowMark.BLACKENED
            }
            else -> lastMark = InknaplesyellowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：明度 = min(1, 纯度×0.7 + 含锡/0.4×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBrightness() {
        val purityPart = purity * PURITY_WEIGHT
        val tinPart = tin / TIN_BASE * TIN_WEIGHT
        val rawBrightness = purityPart + tinPart
        brightness = min(BRIGHT_MAX, rawBrightness.coerceIn(BRIGHT_MIN, BRIGHT_MAX))
    }

    private fun onReset(): NaplesyellowState {
        purity = PURITY_MIN
        tin = TIN_MIN
        purityKnown = false
        tinKnown = false
        blackened = false
        brightness = 0f
        rawPurity = null
        rawTin = null
        degraded = false
        stage = InknaplesyellowStage.Empty
        reason = null
        lastMark = InknaplesyellowMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InknaplesyellowStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InknaplesyellowStage.Empty
            degraded -> InknaplesyellowStage.Degraded
            else -> InknaplesyellowStage.Ready
        }
    }

    private fun reject(): NaplesyellowState {
        lastMark = InknaplesyellowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InknaplesyellowStage.Failed
        lastMark = InknaplesyellowMark.INVALID
    }

    private fun publish(): NaplesyellowState {
        state = NaplesyellowState(
            spec = NaplesyellowSpec(purity = purity, tinRatio = tin),
            brightness = brightness,
            blackened = blackened,
        )
        return state
    }
}
