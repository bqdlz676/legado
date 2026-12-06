package io.legado.app.core.host.inkdragonblood

import io.legado.app.core.host.inkdragonblood.DragonbloodSpec
import io.legado.app.core.host.inkdragonblood.DragonbloodState
import io.legado.app.core.host.inkdragonblood.InkdragonbloodEvent
import io.legado.app.core.host.inkdragonblood.InkdragonbloodMark
import io.legado.app.core.host.inkdragonblood.InkdragonbloodStage
import io.legado.app.core.host.inkdragonblood.InkdragonbloodStats
import kotlin.math.min

/**
 * 龙血竭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 温度钳制、
 * 沉稳折算与结疤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① resinPurity 钳到 [0, 1]，越界计 clamped。
 * - ② millTempC 钳到 [10, 80]，越界计 clamped。
 * - ③ crimson = min(1, 纯度×0.75 + (80-温)/70×0.25)，钳到 [0, 1]。
 * - ④ millTempC > 70 时 scarred=true，计 scarred。
 * - ⑤ 同比同温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / scarred）/ Empty（未设纯度）/ Failed。
 */
class InkdragonbloodHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val PURITY_WEIGHT = 0.75f

        /** 研磨温度下限（判据②）。 */
        const val TEMP_MIN = 10

        /** 研磨温度上限（判据②）。 */
        const val TEMP_MAX = 80

        /** 温度归一跨度：80 到 10 差 70（判据③）。 */
        const val TEMP_SPAN = 70f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.25f

        /** 沉稳归一下限（判据③）。 */
        const val CRIMSON_MIN = 0f

        /** 沉稳归一上限（判据③）。 */
        const val CRIMSON_MAX = 1f

        /** 结疤闸门：温度严格大于 70 摄氏度才判结疤（判据④）。 */
        const val SCARRED_GATE = 70
    }

    /** 当前龙血竭快照（不可变，外部只读）。 */
    var state: DragonbloodState = DragonbloodState(
        spec = DragonbloodSpec(resinPurity = PURITY_MIN, millTempC = TEMP_MIN),
        crimson = 0f,
        scarred = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkdragonbloodStage = InkdragonbloodStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkdragonbloodMark = InkdragonbloodMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkdragonbloodStats = InkdragonbloodStats.Empty
        private set

    /** 当前树脂纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前研磨温度（已钳制）。 */
    private var temp: Int = TEMP_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 是否已设温度；未设前不触发结疤标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前结疤标记（快照回读）。 */
    private var scarred: Boolean = false

    /** 当前殷红沉稳度（快照回读）。 */
    private var crimson: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始温度；用于判据⑤幂等比对。 */
    private var rawTemp: Int? = null

    /** 降级置位：发生过 clamped / scarred 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkdragonbloodEvent): DragonbloodState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkdragonbloodEvent.SetPurity -> onSetPurity(event.v)
            is InkdragonbloodEvent.SetTemp -> onSetTemp(event.n)
            InkdragonbloodEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(v: Float): DragonbloodState {
        if (stage == InkdragonbloodStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("树脂纯度非有限值：$v")
            return state
        }
        purityKnown = true

        // 判据⑤：连续同比同温幂等，早退不改状态，避免重复累加结疤 / 钳制计数。
        val idempotent = rawPurity != null && rawPurity == v && rawTemp != null && rawTemp == temp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkdragonbloodMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PURITY_MIN || v > PURITY_MAX
        purity = v.coerceIn(PURITY_MIN, PURITY_MAX)
        rawPurity = v
        rawTemp = temp

        recomputeCrimson()
        // 结疤由温度闸门判定；纯度事件只回读快照标记，不重复累计结疤计数，避免同态双计。
        scarred = purityKnown && temp > SCARRED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkdragonbloodMark.CLAMPED
        } else {
            lastMark = InkdragonbloodMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(n: Int): DragonbloodState {
        if (stage == InkdragonbloodStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时温度上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温同比幂等，早退不改状态。
        val idempotent = rawPurity != null && rawTemp != null && rawTemp == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkdragonbloodMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TEMP_MIN || n > TEMP_MAX
        temp = n.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = n

        recomputeCrimson()
        scarred = temp > SCARRED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkdragonbloodMark.CLAMPED
            }
            scarred -> {
                degraded = true
                stats = stats.copy(scarredCount = stats.scarredCount + 1)
                lastMark = InkdragonbloodMark.SCARRED
            }
            else -> lastMark = InkdragonbloodMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉稳 = min(1, 纯度×0.75 + (80-温)/70×0.25)，再钳到 [0, 1]。 */
    private fun recomputeCrimson() {
        val purityPart = purity * PURITY_WEIGHT
        val tempPart = (TEMP_MAX.toFloat() - temp.toFloat()) / TEMP_SPAN * TEMP_WEIGHT
        val rawCrimson = purityPart + tempPart
        crimson = min(CRIMSON_MAX, rawCrimson.coerceIn(CRIMSON_MIN, CRIMSON_MAX))
    }

    private fun onReset(): DragonbloodState {
        purity = PURITY_MIN
        temp = TEMP_MIN
        purityKnown = false
        tempKnown = false
        scarred = false
        crimson = 0f
        rawPurity = null
        rawTemp = null
        degraded = false
        stage = InkdragonbloodStage.Empty
        reason = null
        lastMark = InkdragonbloodMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkdragonbloodStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InkdragonbloodStage.Empty
            degraded -> InkdragonbloodStage.Degraded
            else -> InkdragonbloodStage.Ready
        }
    }

    private fun reject(): DragonbloodState {
        lastMark = InkdragonbloodMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkdragonbloodStage.Failed
        lastMark = InkdragonbloodMark.INVALID
    }

    private fun publish(): DragonbloodState {
        state = DragonbloodState(
            spec = DragonbloodSpec(resinPurity = purity, millTempC = temp),
            crimson = crimson,
            scarred = scarred,
        )
        return state
    }
}
