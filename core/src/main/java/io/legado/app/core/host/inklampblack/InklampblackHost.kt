package io.legado.app.core.host.inklampblack

import io.legado.app.core.host.inklampblack.InklampblackEvent
import io.legado.app.core.host.inklampblack.InklampblackMark
import io.legado.app.core.host.inklampblack.InklampblackStage
import io.legado.app.core.host.inklampblack.InklampblackStats
import io.legado.app.core.host.inklampblack.LampblackSpec
import io.legado.app.core.host.inklampblack.LampblackState
import kotlin.math.min

/**
 * 灯黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烟炱 / 灯芯钳制、
 * 黑度折算与泛蓝判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sootGrams 钳到 [0, 50]，越界计 clamped。
 * - ② wickCount 钳到 [1, 12]，越界计 clamped。
 * - ③ blackness = min(1, 炱/50×0.7 + 芯/12×0.3)，钳到 [0, 1]。
 * - ④ sootGrams < 5f 时 blueCast=true，计 blueCast。
 * - ⑤ 同炱同芯幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / blueCast）/ Empty（未设烟炱）/ Failed。
 */
class InklampblackHost {

    private companion object {
        /** 烟炱量下限（判据①）。 */
        const val SOOT_MIN = 0f

        /** 烟炱量上限（判据①）。 */
        const val SOOT_MAX = 50f

        /** 烟炱折算分母：50 克时烟炱项满额（判据③）。 */
        const val SOOT_DENOM = 50f

        /** 烟炱项权重（判据③）。 */
        const val SOOT_WEIGHT = 0.7f

        /** 灯芯数下限（判据②）。 */
        const val WICK_MIN = 1

        /** 灯芯数上限（判据②）。 */
        const val WICK_MAX = 12

        /** 灯芯折算分母：12 芯时灯芯项满额（判据③）。 */
        const val WICK_DENOM = 12f

        /** 灯芯项权重（判据③）。 */
        const val WICK_WEIGHT = 0.3f

        /** 黑度归一下限（判据③）。 */
        const val BLACK_MIN = 0f

        /** 黑度归一上限（判据③）。 */
        const val BLACK_MAX = 1f

        /** 泛蓝闸门：烟炱量严格小于 5 克才判泛蓝（判据④）。 */
        const val BLUE_GATE = 5f
    }

    /** 当前灯黑快照（不可变，外部只读）。 */
    var state: LampblackState = LampblackState(
        spec = LampblackSpec(sootGrams = SOOT_MIN, wickCount = WICK_MIN),
        blackness = 0f,
        blueCast = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InklampblackStage = InklampblackStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InklampblackMark = InklampblackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InklampblackStats = InklampblackStats.Empty
        private set

    /** 当前烟炱量（已钳制）。 */
    private var soot: Float = SOOT_MIN

    /** 当前灯芯数（已钳制）。 */
    private var wick: Int = WICK_MIN

    /** 是否已设烟炱（判据⑥ Empty 口径）。 */
    private var sootKnown: Boolean = false

    /** 是否已设灯芯；未设前不触发泛蓝标记，避免空数据误报。 */
    private var wickKnown: Boolean = false

    /** 当前泛蓝标记（快照回读）。 */
    private var blueCast: Boolean = false

    /** 当前黑度（快照回读）。 */
    private var blackness: Float = 0f

    /** 上一条原始烟炱量；用于判据⑤幂等比对。 */
    private var rawSoot: Float? = null

    /** 上一条原始灯芯数；用于判据⑤幂等比对。 */
    private var rawWick: Int? = null

    /** 降级置位：发生过 clamped / blueCast 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InklampblackEvent): LampblackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InklampblackEvent.SetSoot -> onSetSoot(event.v)
            is InklampblackEvent.SetWicks -> onSetWicks(event.n)
            InklampblackEvent.Reset -> onReset()
        }
    }

    private fun onSetSoot(v: Float): LampblackState {
        if (stage == InklampblackStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("烟炱量非有限值：$v")
            return state
        }
        sootKnown = true

        // 判据⑤：连续同炱同芯幂等，早退不改状态，避免重复累加泛蓝 / 钳制计数。
        val idempotent = rawSoot != null && rawSoot == v && rawWick != null && rawWick == wick
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklampblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SOOT_MIN || v > SOOT_MAX
        soot = v.coerceIn(SOOT_MIN, SOOT_MAX)
        rawSoot = v
        rawWick = wick

        recomputeBlackness()
        // 泛蓝由烟炱闸门判定；灯芯事件只回读快照标记，不重复累计泛蓝计数，避免同态双计。
        blueCast = soot < BLUE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InklampblackMark.CLAMPED
            }
            blueCast -> {
                degraded = true
                stats = stats.copy(blueCastCount = stats.blueCastCount + 1)
                lastMark = InklampblackMark.BLUE
            }
            else -> lastMark = InklampblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWicks(n: Int): LampblackState {
        if (stage == InklampblackStage.Failed) {
            return reject()
        }
        // 判据⑥：未设烟炱时灯芯上报被拒，快照保持 Empty。
        if (!sootKnown) {
            return reject()
        }
        wickKnown = true

        // 判据⑤：连续同芯同炱幂等，早退不改状态。
        val idempotent = rawSoot != null && rawWick != null && rawWick == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklampblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WICK_MIN || n > WICK_MAX
        wick = n.coerceIn(WICK_MIN, WICK_MAX)
        rawWick = n

        recomputeBlackness()
        blueCast = sootKnown && soot < BLUE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InklampblackMark.CLAMPED
        } else if (blueCast) {
            lastMark = InklampblackMark.BLUE
        } else {
            lastMark = InklampblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：黑度 = min(1, 炱/50×0.7 + 芯/12×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBlackness() {
        val sootPart = soot / SOOT_DENOM * SOOT_WEIGHT
        val wickPart = wick.toFloat() / WICK_DENOM * WICK_WEIGHT
        val rawBlackness = sootPart + wickPart
        blackness = min(BLACK_MAX, rawBlackness.coerceIn(BLACK_MIN, BLACK_MAX))
    }

    private fun onReset(): LampblackState {
        soot = SOOT_MIN
        wick = WICK_MIN
        sootKnown = false
        wickKnown = false
        blueCast = false
        blackness = 0f
        rawSoot = null
        rawWick = null
        degraded = false
        stage = InklampblackStage.Empty
        reason = null
        lastMark = InklampblackMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InklampblackStage.Failed) {
            return
        }
        stage = when {
            !sootKnown -> InklampblackStage.Empty
            degraded -> InklampblackStage.Degraded
            else -> InklampblackStage.Ready
        }
    }

    private fun reject(): LampblackState {
        lastMark = InklampblackMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InklampblackStage.Failed
        lastMark = InklampblackMark.INVALID
    }

    private fun publish(): LampblackState {
        state = LampblackState(
            spec = LampblackSpec(sootGrams = soot, wickCount = wick),
            blackness = blackness,
            blueCast = blueCast,
        )
        return state
    }
}
