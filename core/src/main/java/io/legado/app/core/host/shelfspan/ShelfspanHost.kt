package io.legado.app.core.host.shelfspan

import io.legado.app.core.host.shelfspan.ShelfspanEvent
import io.legado.app.core.host.shelfspan.ShelfspanMark
import io.legado.app.core.host.shelfspan.ShelfspanStage
import io.legado.app.core.host.shelfspan.ShelfspanStats
import io.legado.app.core.host.shelfspan.SpanSpec
import io.legado.app.core.host.shelfspan.SpanState
import kotlin.math.min

/**
 * 书架层板跨距状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，跨距钳制、
 * 挠度折算与中撑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① spanMm 钳到 [200, 1200]，越界计 clamped。
 * - ② loadKg 钳到 [0, 60]，越界计 clamped。
 * - ③ deflection = min(1, loadKg/40 × (spanMm/900) × (spanMm/900))，钳到 [0, 1]。
 * - ④ deflection > 0.6 时 needProp=true，计 needProp。
 * - ⑤ 同 span+load 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needProp）/ Empty（未设跨距）/ Failed。
 */
class ShelfspanHost {

    private companion object {
        /** 跨距下限（判据①）。 */
        const val SPAN_MIN = 200f

        /** 跨距上限（判据①）。 */
        const val SPAN_MAX = 1200f

        /** 载重下限（判据②）。 */
        const val LOAD_MIN = 0f

        /** 载重上限（判据②）。 */
        const val LOAD_MAX = 60f

        /** 载重折算分母：满挠度对应载重 40kg（判据③）。 */
        const val LOAD_DIV = 40f

        /** 跨距基准：900mm 时跨距比为 1（判据③）。 */
        const val SPAN_BASE = 900f

        /** 挠度归一上限（判据③）。 */
        const val DEF_MAX = 1f

        /** 中撑阈值：挠度严格大于该值判需中撑（判据④）。 */
        const val PROP_THRESHOLD = 0.6f
    }

    /** 当前跨距快照（不可变，外部只读）。 */
    var state: SpanState = SpanState(
        spec = SpanSpec(spanMm = 0f, loadKg = 0f),
        deflection = 0f,
        needProp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfspanStage = ShelfspanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfspanMark = ShelfspanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfspanStats = ShelfspanStats.Empty
        private set

    /** 当前跨距（已钳制）。 */
    private var spanMm: Float = 0f

    /** 当前载重（已钳制）。 */
    private var loadKg: Float = 0f

    /** 是否已设跨距（判据⑥ Empty 口径）。 */
    private var spanKnown: Boolean = false

    /** 当前需中撑标记（快照回读）。 */
    private var needProp: Boolean = false

    /** 当前挠度（快照回读）。 */
    private var deflection: Float = 0f

    /** 上一条原始跨距；用于判据⑤幂等比对。 */
    private var rawSpan: Float? = null

    /** 上一条原始载重；用于判据⑤幂等比对。 */
    private var rawLoad: Float? = null

    /** 降级置位：发生过 clamped / needProp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧中撑状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasNeedProp: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfspanEvent): SpanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfspanEvent.SetSpan -> onSetSpan(event.mm)
            is ShelfspanEvent.SetLoad -> onSetLoad(event.kg)
            ShelfspanEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(mm: Float): SpanState {
        if (stage == ShelfspanStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("跨距非有限值：$mm")
            return state
        }
        spanKnown = true

        // 判据⑤：连续同跨距同载重幂等，早退不改状态，避免重复累加中撑 / 钳制计数。
        val idempotent = rawSpan != null && rawSpan == mm && rawLoad != null && rawLoad == loadKg
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspanMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < SPAN_MIN || mm > SPAN_MAX
        spanMm = mm.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = mm
        rawLoad = loadKg

        recomputeDeflection()
        needProp = deflection > PROP_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfspanMark.CLAMPED
            }
            evaluateProp() -> lastMark = ShelfspanMark.NEED_PROP
            else -> lastMark = ShelfspanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLoad(kg: Float): SpanState {
        if (stage == ShelfspanStage.Failed) {
            return reject()
        }
        // 判据⑥：未设跨距时载重上报被拒，快照保持 Empty。
        if (!spanKnown) {
            return reject()
        }
        if (kg.isNaN() || kg.isInfinite()) {
            fail("载重非有限值：$kg")
            return state
        }

        // 判据⑤：连续同载重同跨距幂等，早退不改状态。
        val idempotent = rawSpan != null && rawLoad != null && rawLoad == kg
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspanMark.IDEMPOTENT
            return publish()
        }

        val clamped = kg < LOAD_MIN || kg > LOAD_MAX
        loadKg = kg.coerceIn(LOAD_MIN, LOAD_MAX)
        rawLoad = kg

        recomputeDeflection()
        needProp = deflection > PROP_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfspanMark.CLAMPED
            }
            evaluateProp() -> lastMark = ShelfspanMark.NEED_PROP
            else -> lastMark = ShelfspanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SpanState {
        spanMm = 0f
        loadKg = 0f
        spanKnown = false
        needProp = false
        deflection = 0f
        rawSpan = null
        rawLoad = null
        wasNeedProp = false
        degraded = false
        stage = ShelfspanStage.Empty
        reason = null
        lastMark = ShelfspanMark.PLAIN
        return publish()
    }

    /** 判据③：挠度 = min(1, loadKg/40 × (spanMm/900)²)，再钳到 [0, 1]。 */
    private fun recomputeDeflection() {
        val spanRatio = spanMm / SPAN_BASE
        val rawDeflection = loadKg / LOAD_DIV * spanRatio * spanRatio
        deflection = min(DEF_MAX, rawDeflection.coerceIn(0f, DEF_MAX))
    }

    /** 合取从属标记：false→true 边沿才累计中撑计数，两个 setter 共用本段判定，同记录不双计。 */
    private fun evaluateProp(): Boolean {
        val nextProp = deflection > PROP_THRESHOLD
        if (nextProp && !wasNeedProp) {
            degraded = true
            stats = stats.copy(propCount = stats.propCount + 1)
        }
        wasNeedProp = nextProp
        return nextProp
    }

    private fun refreshStage() {
        if (stage == ShelfspanStage.Failed) {
            return
        }
        stage = when {
            !spanKnown -> ShelfspanStage.Empty
            degraded -> ShelfspanStage.Degraded
            else -> ShelfspanStage.Ready
        }
    }

    private fun reject(): SpanState {
        lastMark = ShelfspanMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfspanStage.Failed
        lastMark = ShelfspanMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SpanState {
        state = SpanState(
            spec = SpanSpec(spanMm = spanMm, loadKg = loadKg),
            deflection = deflection,
            needProp = needProp,
        )
        return state
    }
}
