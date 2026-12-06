package io.legado.app.core.host.inkochre

import kotlin.math.min

/**
 * 赭石墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁钳制、
 * 暖调强度折算与发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ironRatio 钳到 [0, 1]，越界计 clamped。
 * - ② calcineTempC 钳到 [0, 900]，越界计 clamped。
 * - ③ warmth = min(1, 含铁×0.6 + 温度/900×0.4)，钳到 [0, 1]。
 * - ④ calcineTempC > 700 时 dulled=true，计 dulled。
 * - ⑤ 同含铁同温度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dulled）/ Empty（未设含铁）/ Failed。
 */
class InkochreHost {

    private companion object {
        /** 含铁量比下限（判据①）。 */
        const val IRON_MIN = 0f

        /** 含铁量比上限（判据①）。 */
        const val IRON_MAX = 1f

        /** 煅烧温度下限（判据②）。 */
        const val TEMP_MIN = 0

        /** 煅烧温度上限（判据②）。 */
        const val TEMP_MAX = 900

        /** 含铁项权重（判据③）。 */
        const val IRON_WEIGHT = 0.6f

        /** 温度折算分母：满暖调对应温度 900℃（判据③）。 */
        const val TEMP_BASE = 900f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.4f

        /** 暖调强度归一上限（判据③）。 */
        const val WARMTH_MAX = 1f

        /** 发灰闸门：温度严格大于该值判发灰（判据④）。 */
        const val DULL_GATE = 700
    }

    /** 当前赭石墨快照（不可变，外部只读）。 */
    var state: OchreState = OchreState(
        spec = OchreSpec(ironRatio = 0f, calcineTempC = 0),
        warmth = 0f,
        dulled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkochreStage = InkochreStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkochreMark = InkochreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkochreStats = InkochreStats.Empty
        private set

    /** 当前含铁量比（已钳制）。 */
    private var iron: Float = 0f

    /** 当前煅烧温度（已钳制）。 */
    private var temp: Int = 0

    /** 是否已设含铁（判据⑥ Empty 口径）。 */
    private var ironKnown: Boolean = false

    /** 当前发灰标记（快照回读）。 */
    private var dulled: Boolean = false

    /** 当前暖调强度（快照回读）。 */
    private var warmth: Float = 0f

    /** 上一条原始含铁量比；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 上一条原始温度；用于判据⑤幂等比对。 */
    private var rawTemp: Int? = null

    /** 降级置位：发生过 clamped / dulled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkochreEvent): OchreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkochreEvent.SetIron -> onSetIron(event.v)
            is InkochreEvent.SetTemp -> onSetTemp(event.t)
            InkochreEvent.Reset -> onReset()
        }
    }

    private fun onSetIron(v: Float): OchreState {
        if (stage == InkochreStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("含铁量比非有限值：$v")
            return state
        }
        ironKnown = true

        // 判据⑤：连续同含铁同温度幂等，早退不改状态，避免重复累加发灰 / 钳制计数。
        val idempotent = rawIron != null && rawIron == v && rawTemp != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkochreMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < IRON_MIN || v > IRON_MAX
        iron = v.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = v
        rawTemp = temp

        recomputeWarmth()
        dulled = temp > DULL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkochreMark.CLAMPED
            }
            dulled -> {
                degraded = true
                stats = stats.copy(dulledCount = stats.dulledCount + 1)
                lastMark = InkochreMark.DULLED
            }
            else -> lastMark = InkochreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Int): OchreState {
        if (stage == InkochreStage.Failed) {
            return reject()
        }
        // 判据⑥：未设含铁时温度上报被拒，快照保持 Empty。
        if (!ironKnown) {
            return reject()
        }

        // 判据⑤：连续同温度同含铁幂等，早退不改状态。
        val idempotent = rawIron != null && rawTemp != null && rawTemp == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkochreMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        temp = t.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = t

        recomputeWarmth()
        dulled = temp > DULL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkochreMark.CLAMPED
            }
            dulled -> {
                degraded = true
                stats = stats.copy(dulledCount = stats.dulledCount + 1)
                lastMark = InkochreMark.DULLED
            }
            else -> lastMark = InkochreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：暖调强度 = min(1, 含铁×0.6 + 温度/900×0.4)，再钳到 [0, 1]。 */
    private fun recomputeWarmth() {
        val ironPart = iron * IRON_WEIGHT
        val tempPart = temp.toFloat() / TEMP_BASE * TEMP_WEIGHT
        val rawWarmth = ironPart + tempPart
        warmth = min(WARMTH_MAX, rawWarmth.coerceIn(0f, WARMTH_MAX))
    }

    private fun onReset(): OchreState {
        iron = 0f
        temp = 0
        ironKnown = false
        dulled = false
        warmth = 0f
        rawIron = null
        rawTemp = null
        degraded = false
        stage = InkochreStage.Empty
        reason = null
        lastMark = InkochreMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkochreStage.Failed) {
            return
        }
        stage = when {
            !ironKnown -> InkochreStage.Empty
            degraded -> InkochreStage.Degraded
            else -> InkochreStage.Ready
        }
    }

    private fun reject(): OchreState {
        lastMark = InkochreMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkochreStage.Failed
        lastMark = InkochreMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): OchreState {
        state = OchreState(
            spec = OchreSpec(ironRatio = iron, calcineTempC = temp),
            warmth = warmth,
            dulled = dulled,
        )
        return state
    }
}
