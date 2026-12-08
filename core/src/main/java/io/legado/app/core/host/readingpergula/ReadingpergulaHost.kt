package io.legado.app.core.host.readingpergula

import io.legado.app.core.host.readingpergula.PergulaSpec
import io.legado.app.core.host.readingpergula.PergulaState
import io.legado.app.core.host.readingpergula.ReadingpergulaEvent
import io.legado.app.core.host.readingpergula.ReadingpergulaMark
import io.legado.app.core.host.readingpergula.ReadingpergulaStage
import io.legado.app.core.host.readingpergula.ReadingpergulaStats

/**
 * 阅读前廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊柱与跨距
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① colonnade 钳到 [2, 40]，越界计 clamped。
 * - ② eaveSpanM 钳到 [0.5, 6]，越界计 clamped。
 * - ③ shade = min(1, 廊柱/40 × 0.45 + 跨距/6 × 0.55)，钳到 [0, 1]。
 * - ④ eaveSpanM < 1.5 时 leaking=true，计 leaking。
 * - ⑤ 连续相同廊柱 + 跨距幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / leaking）/ Empty（未设廊柱）/ Failed。
 */
class ReadingpergulaHost {

    private companion object {
        /** 廊柱数下限（判据①）。 */
        const val COL_MIN = 2

        /** 廊柱数上限（判据①）。 */
        const val COL_MAX = 40

        /** 跨距下限（判据②）。 */
        const val SPAN_MIN = 0.5f

        /** 跨距上限（判据②）。 */
        const val SPAN_MAX = 6f

        /** 廊柱满档基准（判据③）。 */
        const val COL_FULL = 40f

        /** 跨距满档基准（判据③）。 */
        const val SPAN_FULL = 6f

        /** 廊柱折算权重（判据③）。 */
        const val COL_WEIGHT = 0.45f

        /** 跨距折算权重（判据③）。 */
        const val SPAN_WEIGHT = 0.55f

        /** 漏光阈值：跨距严格小于此值判漏光（判据④）。 */
        const val LEAK_THRESHOLD = 1.5f

        /** 适读度下限（判据③）。 */
        const val SHADE_MIN = 0f

        /** 适读度上限（判据③）。 */
        const val SHADE_MAX = 1f
    }

    /** 当前前廊快照（不可变，外部只读）。 */
    var state: PergulaState = PergulaState(
        spec = PergulaSpec(colonnade = COL_MIN, eaveSpanM = SPAN_MIN),
        shade = SHADE_MIN,
        leaking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpergulaStage = ReadingpergulaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpergulaMark = ReadingpergulaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpergulaStats = ReadingpergulaStats.Empty
        private set

    /** 当前廊柱数（钳制后）。 */
    private var colonnade: Int = COL_MIN

    /** 当前檐口跨距（钳制后）。 */
    private var eaveSpanM: Float = SPAN_MIN

    /** 是否已携入廊柱信息（判据⑥ Empty 口径）。 */
    private var colonnadeKnown: Boolean = false

    /** 是否已设跨距；未设前不触发漏光标记，避免空数据误报。 */
    private var spanKnown: Boolean = false

    /** 当前是否漏光（判据④）。 */
    private var leaking: Boolean = false

    /** 当前遮阳适读度（判据③）。 */
    private var shade: Float = SHADE_MIN

    /** 上一条原始廊柱数；用于判据⑤幂等比对。 */
    private var lastRawColonnade: Int? = null

    /** 上一条原始跨距；用于判据⑤幂等比对。 */
    private var lastRawSpan: Float? = null

    /** 降级置位：发生过 clamped / leaking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpergulaEvent): PergulaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpergulaEvent.SetColonnade -> onSetColonnade(event.n)
            is ReadingpergulaEvent.SetSpan -> onSetSpan(event.v)
            is ReadingpergulaEvent.Reset -> onReset()
        }
    }

    private fun onSetColonnade(n: Int): PergulaState {
        if (stage == ReadingpergulaStage.Failed) {
            return reject()
        }
        // 首条携入廊柱信息的事件落地后，廊况视为已知。
        colonnadeKnown = true

        // 判据⑤：连续相同廊柱幂等，不改状态。
        if (lastRawColonnade != null && lastRawColonnade == n) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpergulaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        colonnade = n.coerceIn(COL_MIN, COL_MAX)
        lastRawColonnade = n
        lastRawSpan = eaveSpanM

        applyDerived()
        // 漏光归属跨距维度：廊柱事件只回读快照标记，不重复累计漏光计数，避免同态双计。
        leaking = spanKnown && eaveSpanM < LEAK_THRESHOLD

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ReadingpergulaMark.CLAMPED
            leaking -> ReadingpergulaMark.LEAKING
            else -> ReadingpergulaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(v: Float): PergulaState {
        if (stage == ReadingpergulaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("檐口跨距非有限值：$v")
            return state
        }
        // 判据⑥：未设廊柱时跨距动作被拒，快照保持空态。
        if (!colonnadeKnown) {
            return reject()
        }

        // 判据⑤：连续相同跨距幂等，不改状态。
        if (lastRawSpan != null && lastRawSpan == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpergulaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SPAN_MIN || v > SPAN_MAX
        eaveSpanM = v.coerceIn(SPAN_MIN, SPAN_MAX)
        spanKnown = true
        lastRawSpan = v
        lastRawColonnade = colonnade

        applyDerived()
        leaking = eaveSpanM < LEAK_THRESHOLD

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaking) {
            degraded = true
            stats = stats.copy(leakingCount = stats.leakingCount + 1)
        }
        lastMark = when {
            clamped -> ReadingpergulaMark.CLAMPED
            leaking -> ReadingpergulaMark.LEAKING
            else -> ReadingpergulaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 由钳制后的廊柱数 / 跨距重算漏光与适读度（判据③④）。 */
    private fun applyDerived() {
        leaking = eaveSpanM < LEAK_THRESHOLD
        val colPart = colonnade.toFloat() / COL_FULL * COL_WEIGHT
        val spanPart = eaveSpanM / SPAN_FULL * SPAN_WEIGHT
        shade = minOf(SHADE_MAX, colPart + spanPart).coerceIn(SHADE_MIN, SHADE_MAX)
    }

    private fun onReset(): PergulaState {
        colonnade = COL_MIN
        eaveSpanM = SPAN_MIN
        colonnadeKnown = false
        spanKnown = false
        leaking = false
        shade = SHADE_MIN
        lastRawColonnade = null
        lastRawSpan = null
        degraded = false
        stage = ReadingpergulaStage.Empty
        reason = null
        lastMark = ReadingpergulaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpergulaStage.Failed) {
            return
        }
        stage = when {
            !colonnadeKnown -> ReadingpergulaStage.Empty
            degraded -> ReadingpergulaStage.Degraded
            else -> ReadingpergulaStage.Ready
        }
    }

    private fun reject(): PergulaState {
        lastMark = ReadingpergulaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingpergulaStage.Failed
        lastMark = ReadingpergulaMark.INVALID
    }

    private fun publish(): PergulaState {
        state = PergulaState(
            spec = PergulaSpec(colonnade = colonnade, eaveSpanM = eaveSpanM),
            shade = shade,
            leaking = leaking,
        )
        return state
    }
}
