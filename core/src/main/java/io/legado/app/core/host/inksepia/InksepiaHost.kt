package io.legado.app.core.host.inksepia

import io.legado.app.core.host.inksepia.InksepiaEvent
import io.legado.app.core.host.inksepia.InksepiaMark
import io.legado.app.core.host.inksepia.InksepiaStage
import io.legado.app.core.host.inksepia.InksepiaStats
import io.legado.app.core.host.inksepia.SepiaSpec
import io.legado.app.core.host.inksepia.SepiaState
import kotlin.math.abs
import kotlin.math.min

/**
 * 墨褐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨量 / 温度钳制、
 * 褐调稳度折算与褪色判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sepiaMl 钳到 [0, 50]，越界计 clamped。
 * - ② storeTempC 钳到 [-10, 40]，越界计 clamped。
 * - ③ stability = min(1, 墨量/50×0.5 + (1 − |保存温−18|/40)×0.5)，钳到 [0, 1]。
 * - ④ storeTempC > 32 时 faded=true，计 faded。
 * - ⑤ 同墨同温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / faded）/ Empty（未设墨量）/ Failed。
 */
class InksepiaHost {

    private companion object {
        /** 墨量下限（毫升，判据①）。 */
        const val SEPIA_MIN = 0f

        /** 墨量上限（毫升，判据①）。 */
        const val SEPIA_MAX = 50f

        /** 墨量折算基准：50ml 时墨量项为 1（判据③）。 */
        const val SEPIA_BASE = 50f

        /** 温度下限（摄氏度，判据②）。 */
        const val TEMP_MIN = -10f

        /** 温度上限（摄氏度，判据②）。 */
        const val TEMP_MAX = 40f

        /** 温度理想值（摄氏度，判据③：偏离 18℃ 越远温度项越低）。 */
        const val TEMP_IDEAL = 18f

        /** 温度折算跨度：偏离 40℃ 时温度项归一到 0（判据③）。 */
        const val TEMP_SPAN = 40f

        /** 褐调稳度下限（判据③）。 */
        const val STAB_MIN = 0f

        /** 褐调稳度上限（判据③）。 */
        const val STAB_MAX = 1f

        /** 墨量项权重（判据③）。 */
        const val SEPIA_WEIGHT = 0.5f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.5f

        /** 褪色闸门：保存温度严格大于 32℃ 才判褪色（判据④）。 */
        const val FADED_GATE = 32f
    }

    /** 当前墨褐快照（不可变，外部只读）。 */
    var state: SepiaState = SepiaState(
        spec = SepiaSpec(sepiaMl = SEPIA_MIN, storeTempC = TEMP_MIN),
        stability = 0f,
        faded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksepiaStage = InksepiaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksepiaMark = InksepiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksepiaStats = InksepiaStats.Empty
        private set

    /** 当前墨量（已钳制）。 */
    private var sepia: Float = SEPIA_MIN

    /** 当前保存温度（已钳制）。 */
    private var temp: Float = TEMP_MIN

    /** 是否已设墨量（判据⑥ Empty 口径）。 */
    private var sepiaKnown: Boolean = false

    /** 是否已设温度；未设前不触发褪色标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前褪色标记（快照回读）。 */
    private var faded: Boolean = false

    /** 当前褐调稳度（快照回读）。 */
    private var stability: Float = 0f

    /** 上一条原始墨量；用于判据⑤幂等比对。 */
    private var rawSepia: Float? = null

    /** 上一条原始温度；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 降级置位：发生过 clamped / faded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksepiaEvent): SepiaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksepiaEvent.SetSepia -> onSetSepia(event.v)
            is InksepiaEvent.SetTemp -> onSetTemp(event.t)
            InksepiaEvent.Reset -> onReset()
        }
    }

    private fun onSetSepia(v: Float): SepiaState {
        if (stage == InksepiaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("乌贼墨量非有限值：$v")
            return state
        }
        sepiaKnown = true

        // 判据⑤：连续同墨同温幂等，早退不改状态，避免重复累加褪色 / 钳制计数。
        val idempotent = rawSepia != null && rawSepia == v && rawTemp != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksepiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SEPIA_MIN || v > SEPIA_MAX
        sepia = v.coerceIn(SEPIA_MIN, SEPIA_MAX)
        rawSepia = v

        recomputeStability()
        // 褪色由温度闸门共同判定：墨量事件只回读快照标记，不重复累计褪色计数，避免同态双计。
        faded = tempKnown && temp > FADED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InksepiaMark.CLAMPED
        } else {
            lastMark = InksepiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): SepiaState {
        if (stage == InksepiaStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("保存温度非有限值：$t")
            return state
        }
        // 判据⑥：未设墨量时温度上报被拒，快照保持 Empty。
        if (!sepiaKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温同墨幂等，早退不改状态。
        val idempotent = rawSepia != null && rawTemp != null && rawTemp == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksepiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        temp = t.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = t

        recomputeStability()
        faded = temp > FADED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksepiaMark.CLAMPED
            }
            faded -> {
                degraded = true
                stats = stats.copy(fadedCount = stats.fadedCount + 1)
                lastMark = InksepiaMark.FADED
            }
            else -> lastMark = InksepiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：褐调稳度 = min(1, 墨量/50×0.5 + (1 − |保存温−18|/40)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeStability() {
        val sepiaPart = sepia / SEPIA_BASE * SEPIA_WEIGHT
        val tempPart = (1f - abs(temp - TEMP_IDEAL) / TEMP_SPAN) * TEMP_WEIGHT
        val rawStab = sepiaPart + tempPart
        stability = min(STAB_MAX, rawStab.coerceIn(STAB_MIN, STAB_MAX))
    }

    private fun onReset(): SepiaState {
        sepia = SEPIA_MIN
        temp = TEMP_MIN
        sepiaKnown = false
        tempKnown = false
        faded = false
        stability = 0f
        rawSepia = null
        rawTemp = null
        degraded = false
        stage = InksepiaStage.Empty
        reason = null
        lastMark = InksepiaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksepiaStage.Failed) {
            return
        }
        stage = when {
            !sepiaKnown -> InksepiaStage.Empty
            degraded -> InksepiaStage.Degraded
            else -> InksepiaStage.Ready
        }
    }

    private fun reject(): SepiaState {
        lastMark = InksepiaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksepiaStage.Failed
        lastMark = InksepiaMark.INVALID
    }

    private fun publish(): SepiaState {
        state = SepiaState(
            spec = SepiaSpec(sepiaMl = sepia, storeTempC = temp),
            stability = stability,
            faded = faded,
        )
        return state
    }
}
