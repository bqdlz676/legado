package io.legado.app.core.host.inkumber

import io.legado.app.core.host.inkumber.UmberSpec
import io.legado.app.core.host.inkumber.UmberState
import io.legado.app.core.host.inkumber.InkumberEvent
import io.legado.app.core.host.inkumber.InkumberMark
import io.legado.app.core.host.inkumber.InkumberStage
import io.legado.app.core.host.inkumber.InkumberStats
import kotlin.math.min

/**
 * 赭土状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铁比 / 温度钳制、
 * 沉稳折算与发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ironRatio 钳到 [0, 1]，越界计 clamped。
 * - ② calcineTempC 钳到 [100, 700]，越界计 clamped。
 * - ③ warmBrown = min(1, 铁比×0.65 + (700-温)/600×0.35)，钳到 [0, 1]。
 * - ④ calcineTempC > 550 时 ashen=true，计 ashen。
 * - ⑤ 同比同温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / ashen）/ Empty（未设铁比）/ Failed。
 */
class InkumberHost {

    private companion object {
        /** 铁比下限（判据①）。 */
        const val IRON_MIN = 0f

        /** 铁比上限（判据①）。 */
        const val IRON_MAX = 1f

        /** 铁比项权重（判据③）。 */
        const val IRON_WEIGHT = 0.65f

        /** 煅烧温度下限（判据②）。 */
        const val TEMP_MIN = 100

        /** 煅烧温度上限（判据②）。 */
        const val TEMP_MAX = 700

        /** 温度归一跨度：700 到 100 差 600（判据③）。 */
        const val TEMP_SPAN = 600f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.35f

        /** 沉稳归一下限（判据③）。 */
        const val BROWN_MIN = 0f

        /** 沉稳归一上限（判据③）。 */
        const val BROWN_MAX = 1f

        /** 发灰闸门：温度严格大于 550 摄氏度才判发灰（判据④）。 */
        const val ASHEN_GATE = 550
    }

    /** 当前赭土快照（不可变，外部只读）。 */
    var state: UmberState = UmberState(
        spec = UmberSpec(ironRatio = IRON_MIN, calcineTempC = TEMP_MIN),
        warmBrown = 0f,
        ashen = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkumberStage = InkumberStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkumberMark = InkumberMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkumberStats = InkumberStats.Empty
        private set

    /** 当前铁比（已钳制）。 */
    private var iron: Float = IRON_MIN

    /** 当前煅烧温度（已钳制）。 */
    private var temp: Int = TEMP_MIN

    /** 是否已设铁比（判据⑥ Empty 口径）。 */
    private var ironKnown: Boolean = false

    /** 是否已设温度；未设前不触发发灰标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前发灰标记（快照回读）。 */
    private var ashen: Boolean = false

    /** 当前暖褐沉稳度（快照回读）。 */
    private var warmBrown: Float = 0f

    /** 上一条原始铁比；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 上一条原始温度；用于判据⑤幂等比对。 */
    private var rawTemp: Int? = null

    /** 降级置位：发生过 clamped / ashen 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkumberEvent): UmberState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkumberEvent.SetIron -> onSetIron(event.v)
            is InkumberEvent.SetTemp -> onSetTemp(event.n)
            InkumberEvent.Reset -> onReset()
        }
    }

    private fun onSetIron(v: Float): UmberState {
        if (stage == InkumberStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铁比非有限值：$v")
            return state
        }
        ironKnown = true

        // 判据⑤：连续同比同温幂等，早退不改状态，避免重复累加发灰 / 钳制计数。
        val idempotent = rawIron != null && rawIron == v && rawTemp != null && rawTemp == temp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkumberMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < IRON_MIN || v > IRON_MAX
        iron = v.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = v
        rawTemp = temp

        recomputeWarmBrown()
        // 发灰由温度闸门判定；铁比事件只回读快照标记，不重复累计发灰计数，避免同态双计。
        ashen = ironKnown && temp > ASHEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkumberMark.CLAMPED
        } else {
            lastMark = InkumberMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(n: Int): UmberState {
        if (stage == InkumberStage.Failed) {
            return reject()
        }
        // 判据⑥：未设铁比时温度上报被拒，快照保持 Empty。
        if (!ironKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温同比幂等，早退不改状态。
        val idempotent = rawIron != null && rawTemp != null && rawTemp == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkumberMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TEMP_MIN || n > TEMP_MAX
        temp = n.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = n

        recomputeWarmBrown()
        ashen = temp > ASHEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkumberMark.CLAMPED
            }
            ashen -> {
                degraded = true
                stats = stats.copy(ashenCount = stats.ashenCount + 1)
                lastMark = InkumberMark.ASHEN
            }
            else -> lastMark = InkumberMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉稳 = min(1, 铁比×0.65 + (700-温)/600×0.35)，再钳到 [0, 1]。 */
    private fun recomputeWarmBrown() {
        val ironPart = iron * IRON_WEIGHT
        val tempPart = (TEMP_MAX.toFloat() - temp.toFloat()) / TEMP_SPAN * TEMP_WEIGHT
        val rawBrown = ironPart + tempPart
        warmBrown = min(BROWN_MAX, rawBrown.coerceIn(BROWN_MIN, BROWN_MAX))
    }

    private fun onReset(): UmberState {
        iron = IRON_MIN
        temp = TEMP_MIN
        ironKnown = false
        tempKnown = false
        ashen = false
        warmBrown = 0f
        rawIron = null
        rawTemp = null
        degraded = false
        stage = InkumberStage.Empty
        reason = null
        lastMark = InkumberMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkumberStage.Failed) {
            return
        }
        stage = when {
            !ironKnown -> InkumberStage.Empty
            degraded -> InkumberStage.Degraded
            else -> InkumberStage.Ready
        }
    }

    private fun reject(): UmberState {
        lastMark = InkumberMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkumberStage.Failed
        lastMark = InkumberMark.INVALID
    }

    private fun publish(): UmberState {
        state = UmberState(
            spec = UmberSpec(ironRatio = iron, calcineTempC = temp),
            warmBrown = warmBrown,
            ashen = ashen,
        )
        return state
    }
}
