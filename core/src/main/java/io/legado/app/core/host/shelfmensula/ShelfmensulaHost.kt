package io.legado.app.core.host.shelfmensula

import io.legado.app.core.host.shelfmensula.MensulaEvent
import io.legado.app.core.host.shelfmensula.MensulaSpec
import io.legado.app.core.host.shelfmensula.MensulaStage
import io.legado.app.core.host.shelfmensula.MensulaState
import io.legado.app.core.host.shelfmensula.MensulaVerdict
import kotlin.math.min

/**
 * 小几状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：搁置平稳度与摇晃判定）：
 * - 几面宽度钳到 [WIDTH_MIN, WIDTH_MAX]，腿距钳到 [LEG_MIN, LEG_MAX]，越界记 clamped；
 * - 平稳度 = min(1, 宽度/700×0.5 + 腿距/600×0.5)，再钳到 [0,1]；
 * - 腿距 < 宽度×0.4 判摇晃 wobbling；同 width+legs 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或摇晃）/ Empty（未设几面）/ Failed（输入非法）；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class ShelfmensulaHost {

    private companion object {
        const val WIDTH_MIN = 80f
        const val WIDTH_MAX = 700f
        const val LEG_MIN = 50f
        const val LEG_MAX = 600f
        const val WOBBLE_RATIO = 0.4f
        const val WIDTH_WEIGHT = 0.5f
        const val LEG_WEIGHT = 0.5f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: MensulaState = MensulaState(MensulaSpec(0f, 0f), stability = 0f, wobbling = false)
        private set

    /** 宿主显式四态。 */
    var stage: MensulaStage = MensulaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MensulaVerdict = MensulaVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmensulaStats = ShelfmensulaStats.Empty
        private set

    private var width: Float = 0f
    private var legSpan: Float = 0f
    private var widthSet: Boolean = false
    private var legSet: Boolean = false
    private var clampedSeen: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: MensulaEvent): MensulaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is MensulaEvent.SetWidth -> onSetWidth(event.v)
            is MensulaEvent.SetLegs -> onSetLegs(event.v)
            MensulaEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetWidth(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = MensulaStage.Failed
            reason = "top width non-finite"
            lastMark = MensulaVerdict.INVALID
            return
        }
        if (widthSet && width == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MensulaVerdict.IDLE
            return
        }
        val clampedWidth = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        val clamped = v != clampedWidth
        width = clampedWidth
        widthSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate(clamped)
    }

    private fun onSetLegs(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = MensulaStage.Failed
            reason = "leg span non-finite"
            lastMark = MensulaVerdict.INVALID
            return
        }
        if (legSet && legSpan == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MensulaVerdict.IDLE
            return
        }
        val clampedLegs = v.coerceIn(LEG_MIN, LEG_MAX)
        val clamped = v != clampedLegs
        legSpan = clampedLegs
        legSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate(clamped)
    }

    private fun onReset() {
        width = 0f
        legSpan = 0f
        widthSet = false
        legSet = false
        clampedSeen = false
        stage = MensulaStage.Empty
        reason = null
        lastMark = MensulaVerdict.PLAIN
        state = MensulaState(MensulaSpec(0f, 0f), stability = 0f, wobbling = false)
    }

    /** 规格齐套后落定快照；几面未设则回 Empty。 */
    private fun evaluate(clamped: Boolean) {
        if (!widthSet || !legSet) {
            stage = MensulaStage.Empty
            reason = null
            lastMark = MensulaVerdict.PLAIN
            state = MensulaState(MensulaSpec(width, legSpan), stability = 0f, wobbling = false)
            return
        }
        val wobbling = legSpan < width * WOBBLE_RATIO
        val raw = width / WIDTH_MAX * WIDTH_WEIGHT + legSpan / LEG_MAX * LEG_WEIGHT
        val stability = min(1f, raw).coerceIn(0f, 1f)
        val degraded = clampedSeen || wobbling
        stats = stats.copy(
            wobbleCount = stats.wobbleCount + if (wobbling) 1 else 0,
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) MensulaStage.Degraded else MensulaStage.Ready
        lastMark = when {
            clampedSeen -> MensulaVerdict.CLAMPED
            wobbling -> MensulaVerdict.WOBBLE
            else -> MensulaVerdict.PLAIN
        }
        reason = null
        state = MensulaState(MensulaSpec(width, legSpan), stability = stability, wobbling = wobbling)
    }
}
