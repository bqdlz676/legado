package io.legado.app.core.host.readingporch

import kotlin.math.min

/**
 * 阅读外廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱距与檐挑深钳制、
 * 遮阳折算与眩雨判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnSpanMm 钳到 [600, 3000]，越界计 clamped。
 * - ② eaveOverhangMm 钳到 [200, 1600]，越界计 clamped。
 * - ③ shade = min(1, 柱距/3000×0.4 + 檐挑/1600×0.6)，钳到 [0, 1]。
 * - ④ 檐挑深 < 400 时 rainDrift=true，计 rainDrift。
 * - ⑤ 同距同挑重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / rainDrift）/ Empty（未设柱距）/ Failed。
 */
class ReadingporchHost {

    private companion object {
        /** 柱距下限 mm（判据①）。 */
        const val SPAN_MIN = 600f

        /** 柱距上限 mm（判据①）。 */
        const val SPAN_MAX = 3000f

        /** 檐挑深下限 mm（判据②）。 */
        const val OVERHANG_MIN = 200f

        /** 檐挑深上限 mm（判据②）。 */
        const val OVERHANG_MAX = 1600f

        /** 柱距折算分母：满遮阳对应柱距 3000mm（判据③）。 */
        const val SPAN_BASE = 3000f

        /** 檐挑折算分母：满遮阳对应檐挑 1600mm（判据③）。 */
        const val OVERHANG_BASE = 1600f

        /** 柱距权重（判据③）。 */
        const val SPAN_WEIGHT = 0.4f

        /** 檐挑权重（判据③）。 */
        const val OVERHANG_WEIGHT = 0.6f

        /** 遮阳归一上限（判据③）。 */
        const val SHADE_MAX = 1f

        /** 眩雨檐挑闸门：严格小于 400mm 才判眩雨（判据④）。 */
        const val DRIFT_OVERHANG_GATE = 400f
    }

    /** 当前外廊快照（不可变，外部只读）。 */
    var state: PorchState = PorchState(
        spec = PorchSpec(columnSpanMm = SPAN_MIN, eaveOverhangMm = OVERHANG_MIN),
        shade = 0f,
        rainDrift = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingporchStage = ReadingporchStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingporchMark = ReadingporchMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingporchStats = ReadingporchStats.Empty
        private set

    /** 当前柱距 mm（已钳制）。 */
    private var span: Float = SPAN_MIN

    /** 当前檐挑深 mm（已钳制）。 */
    private var overhang: Float = OVERHANG_MIN

    /** 是否已设柱距（判据⑥ Empty 口径）。 */
    private var spanKnown: Boolean = false

    /** 是否已设檐挑；眩雨判定需两维齐套（判据④）。 */
    private var overhangSet: Boolean = false

    /** 当前眩雨标记（快照回读）。 */
    private var rainDrift: Boolean = false

    /** 当前遮阳书读光（快照回读）。 */
    private var shade: Float = 0f

    /** 上一条原始柱距；用于判据⑤幂等比对。 */
    private var rawSpan: Float? = null

    /** 上一条原始檐挑深；用于判据⑤幂等比对。 */
    private var rawOverhang: Float? = null

    /** 降级置位：发生过 clamped / rainDrift 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingporchEvent): PorchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingporchEvent.SetSpan -> onSetSpan(event.s)
            is ReadingporchEvent.SetOverhang -> onSetOverhang(event.o)
            ReadingporchEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(s: Float): PorchState {
        if (stage == ReadingporchStage.Failed) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("柱距非有限值：$s")
            return state
        }

        val clamped = s < SPAN_MIN || s > SPAN_MAX
        span = s.coerceIn(SPAN_MIN, SPAN_MAX)
        val idempotent = rawSpan != null && rawOverhang != null && rawSpan == s && rawOverhang == overhang
        rawSpan = s
        spanKnown = true

        recomputeShade()
        // 判据④：次维檐挑未上报时不据默认零值判眩雨；齐套后按 false→true 跃迁落账一次。
        val wasRainDrift = rainDrift
        val rainDriftNow = overhangSet && isRainDrift()
        rainDrift = rainDriftNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingporchMark.CLAMPED
            }
            rainDriftNow -> {
                // 眩雨归属檐挑维度：柱距事件只回读标记，不重复累计 rainDriftCount。
                degraded = true
                lastMark = ReadingporchMark.RAIN_DRIFT
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingporchMark.IDEMPOTENT
            }
            else -> lastMark = ReadingporchMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetOverhang(o: Float): PorchState {
        if (stage == ReadingporchStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱距时檐挑上报被拒，快照保持 Empty。
        if (!spanKnown) {
            return reject()
        }
        if (o.isNaN() || o.isInfinite()) {
            fail("檐挑深非有限值：$o")
            return state
        }

        val clamped = o < OVERHANG_MIN || o > OVERHANG_MAX
        overhang = o.coerceIn(OVERHANG_MIN, OVERHANG_MAX)
        val idempotent = rawSpan != null && rawOverhang != null && rawSpan == span && rawOverhang == o
        rawOverhang = o
        overhangSet = true

        recomputeShade()
        val wasRainDrift = rainDrift
        val rainDriftNow = isRainDrift()
        rainDrift = rainDriftNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingporchMark.CLAMPED
            }
            rainDriftNow -> {
                degraded = true
                if (!wasRainDrift) {
                    stats = stats.copy(rainDriftCount = stats.rainDriftCount + 1)
                }
                lastMark = ReadingporchMark.RAIN_DRIFT
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingporchMark.IDEMPOTENT
            }
            else -> lastMark = ReadingporchMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): PorchState {
        span = SPAN_MIN
        overhang = OVERHANG_MIN
        spanKnown = false
        overhangSet = false
        rainDrift = false
        shade = 0f
        rawSpan = null
        rawOverhang = null
        degraded = false
        stage = ReadingporchStage.Empty
        reason = null
        lastMark = ReadingporchMark.PLAIN
        return publish()
    }

    /** 判据③：遮阳 = min(1, 柱距/3000×0.4 + 檐挑/1600×0.6)，再钳到 [0, 1]。 */
    private fun recomputeShade() {
        val spanTerm = span / SPAN_BASE * SPAN_WEIGHT
        val overhangTerm = overhang / OVERHANG_BASE * OVERHANG_WEIGHT
        shade = min(SHADE_MAX, (spanTerm + overhangTerm).coerceIn(0f, SHADE_MAX))
    }

    /** 判据④：钳制后檐挑深严格小于 400mm 判眩雨。 */
    private fun isRainDrift(): Boolean {
        return overhang < DRIFT_OVERHANG_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingporchStage.Failed) {
            return
        }
        stage = when {
            !spanKnown -> ReadingporchStage.Empty
            degraded -> ReadingporchStage.Degraded
            else -> ReadingporchStage.Ready
        }
    }

    private fun reject(): PorchState {
        lastMark = ReadingporchMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingporchStage.Failed
        lastMark = ReadingporchMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): PorchState {
        state = PorchState(
            spec = PorchSpec(columnSpanMm = span, eaveOverhangMm = overhang),
            shade = shade,
            rainDrift = rainDrift,
        )
        return state
    }
}
