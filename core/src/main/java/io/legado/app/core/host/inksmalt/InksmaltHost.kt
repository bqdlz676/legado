package io.legado.app.core.host.inksmalt

import kotlin.math.abs
import kotlin.math.min

/**
 * 雪青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钴料量与烧成温钳制、
 * 明净折算与发紫判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cobaltG 钳到 [0, 50]，越界计 clamped。
 * - ② firingTempC 钳到 [600, 1200]，越界计 clamped。
 * - ③ clarity = min(1, 钴料/50×0.6 + (1 - |温-900|/600)×0.4)，钳到 [0, 1]。
 * - ④ 烧成温 > 1100 时 purpling=true，计 purpling。
 * - ⑤ 同钴同温重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / purpling）/ Empty（未设钴料）/ Failed。
 */
class InksmaltHost {

    private companion object {
        /** 钴料量下限 g（判据①）。 */
        const val COBALT_MIN = 0f

        /** 钴料量上限 g（判据①）。 */
        const val COBALT_MAX = 50f

        /** 烧成温下限 ℃（判据②）。 */
        const val TEMP_MIN = 600f

        /** 烧成温上限 ℃（判据②）。 */
        const val TEMP_MAX = 1200f

        /** 钴料折算分母：满明净对应钴料 50g（判据③）。 */
        const val COBALT_BASE = 50f

        /** 烧成温最优点：明净满额对应 900℃（判据③）。 */
        const val TEMP_SWEET = 900f

        /** 烧成温偏离半幅：偏离 600℃ 归 0（判据③）。 */
        const val TEMP_SPREAD = 600f

        /** 钴料权重（判据③）。 */
        const val COBALT_WEIGHT = 0.6f

        /** 温位权重（判据③）。 */
        const val TEMP_WEIGHT = 0.4f

        /** 明净归一上限（判据③）。 */
        const val CLARITY_MAX = 1f

        /** 发紫温闸：严格大于 1100℃ 才判发紫（判据④）。 */
        const val PURPLE_TEMP_GATE = 1100f
    }

    /** 当前雪青墨快照（不可变，外部只读）。 */
    var state: SmaltState = SmaltState(
        spec = SmaltSpec(cobaltG = COBALT_MIN, firingTempC = TEMP_MIN),
        clarity = 0f,
        purpling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksmaltStage = InksmaltStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksmaltMark = InksmaltMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksmaltStats = InksmaltStats.Empty
        private set

    /** 当前钴料量 g（已钳制）。 */
    private var cobalt: Float = COBALT_MIN

    /** 当前烧成温 ℃（已钳制）。 */
    private var temp: Float = TEMP_MIN

    /** 是否已设钴料量（判据⑥ Empty 口径）。 */
    private var cobaltKnown: Boolean = false

    /** 当前发紫标记（快照回读）。 */
    private var purpling: Boolean = false

    /** 当前幽蓝明净（快照回读）。 */
    private var clarity: Float = 0f

    /** 上一条原始钴料量；用于判据⑤幂等比对。 */
    private var rawCobalt: Float? = null

    /** 上一条原始烧成温；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 降级置位：发生过 clamped / purpling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksmaltEvent): SmaltState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksmaltEvent.SetCobalt -> onSetCobalt(event.c)
            is InksmaltEvent.SetTemp -> onSetTemp(event.t)
            InksmaltEvent.Reset -> onReset()
        }
    }

    private fun onSetCobalt(c: Float): SmaltState {
        if (stage == InksmaltStage.Failed) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("钴料量非有限值：$c")
            return state
        }

        val clamped = c < COBALT_MIN || c > COBALT_MAX
        cobalt = c.coerceIn(COBALT_MIN, COBALT_MAX)
        val idempotent = rawCobalt != null && rawTemp != null && rawCobalt == c && rawTemp == temp
        rawCobalt = c
        cobaltKnown = true

        recomputeClarity()
        purpling = isPurpling()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksmaltMark.CLAMPED
            }
            purpling -> {
                // 发紫归属温位维度：钴料事件只回读标记，不重复累计 purplingCount。
                degraded = true
                lastMark = InksmaltMark.PURPLING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InksmaltMark.IDEMPOTENT
            }
            else -> lastMark = InksmaltMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): SmaltState {
        if (stage == InksmaltStage.Failed) {
            return reject()
        }
        // 判据⑥：未设钴料时温位上报被拒，快照保持 Empty。
        if (!cobaltKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("烧成温非有限值：$t")
            return state
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        temp = t.coerceIn(TEMP_MIN, TEMP_MAX)
        val idempotent = rawCobalt != null && rawTemp != null && rawCobalt == cobalt && rawTemp == t
        rawTemp = t

        recomputeClarity()
        purpling = isPurpling()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksmaltMark.CLAMPED
            }
            purpling -> {
                degraded = true
                stats = stats.copy(purplingCount = stats.purplingCount + 1)
                lastMark = InksmaltMark.PURPLING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InksmaltMark.IDEMPOTENT
            }
            else -> lastMark = InksmaltMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): SmaltState {
        cobalt = COBALT_MIN
        temp = TEMP_MIN
        cobaltKnown = false
        purpling = false
        clarity = 0f
        rawCobalt = null
        rawTemp = null
        degraded = false
        stage = InksmaltStage.Empty
        reason = null
        lastMark = InksmaltMark.PLAIN
        return publish()
    }

    /** 判据③：明净 = min(1, 钴料/50×0.6 + (1-|温-900|/600)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeClarity() {
        val cobaltTerm = cobalt / COBALT_BASE * COBALT_WEIGHT
        val tempRatio = (1f - abs(temp - TEMP_SWEET) / TEMP_SPREAD).coerceIn(0f, CLARITY_MAX)
        val tempTerm = tempRatio * TEMP_WEIGHT
        clarity = min(CLARITY_MAX, (cobaltTerm + tempTerm).coerceIn(0f, CLARITY_MAX))
    }

    /** 判据④：钳制后烧成温严格大于 1100℃ 判发紫。 */
    private fun isPurpling(): Boolean {
        return temp > PURPLE_TEMP_GATE
    }

    private fun refreshStage() {
        if (stage == InksmaltStage.Failed) {
            return
        }
        stage = when {
            !cobaltKnown -> InksmaltStage.Empty
            degraded -> InksmaltStage.Degraded
            else -> InksmaltStage.Ready
        }
    }

    private fun reject(): SmaltState {
        lastMark = InksmaltMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InksmaltStage.Failed
        lastMark = InksmaltMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): SmaltState {
        state = SmaltState(
            spec = SmaltSpec(cobaltG = cobalt, firingTempC = temp),
            clarity = clarity,
            purpling = purpling,
        )
        return state
    }
}
