package io.legado.app.core.host.shelfbroach

import io.legado.app.core.host.shelfbroach.BroachSpec
import io.legado.app.core.host.shelfbroach.BroachState
import io.legado.app.core.host.shelfbroach.ShelfbroachEvent
import io.legado.app.core.host.shelfbroach.ShelfbroachMark
import io.legado.app.core.host.shelfbroach.ShelfbroachStage
import io.legado.app.core.host.shelfbroach.ShelfbroachStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 书架尖锥顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锥角 / 出挑钳制、
 * 锐利感折算与易折判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① coneAngleDeg 钳到 [30, 120]，越界计 clamped。
 * - ② overhangMm 钳到 [0, 80]，越界计 clamped。
 * - ③ sharpness = min(1, (1 − |锥角−60|/120)×0.6 + 出挑/80×0.4)，钳到 [0, 1]。
 * - ④ 出挑 > 60mm 且锥角 < 45° 时 fragile=true，计 fragile。
 * - ⑤ 同角同挑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / fragile）/ Empty（两维齐套前）/ Failed。
 */
class ShelfbroachHost {

    private companion object {
        /** 锥角下限（度，判据①）。 */
        const val ANGLE_MIN = 30f

        /** 锥角上限（度，判据①）。 */
        const val ANGLE_MAX = 120f

        /** 出挑下限 mm（判据②）。 */
        const val OVERHANG_MIN = 0f

        /** 出挑上限 mm（判据②）。 */
        const val OVERHANG_MAX = 80f

        /** 锥角折算中位值：60° 时角项最锐（判据③）。 */
        const val ANGLE_CENTER = 60f

        /** 锥角偏差分母：|锥角−60|/120（判据③）。 */
        const val ANGLE_DEVIATION_BASE = 120f

        /** 出挑折算基准：80mm 时挑项为 1（判据③）。 */
        const val OVERHANG_BASE = 80f

        /** 锥角项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.6f

        /** 出挑项权重（判据③）。 */
        const val OVERHANG_WEIGHT = 0.4f

        /** 锐利感下限（判据③）。 */
        const val SHARPNESS_MIN = 0f

        /** 锐利感上限（判据③）。 */
        const val SHARPNESS_MAX = 1f

        /** 易折挑长闸门：出挑严格大于 60mm 才计入（判据④）。 */
        const val FRAGILE_OVERHANG_GATE = 60f

        /** 易折锥角闸门：锥角严格小于 45° 才计入（判据④）。 */
        const val FRAGILE_ANGLE_GATE = 45f
    }

    /** 当前尖锥快照（不可变，外部只读）。 */
    var state: BroachState = BroachState(
        spec = BroachSpec(coneAngleDeg = ANGLE_MIN, overhangMm = OVERHANG_MIN),
        sharpness = 0f,
        fragile = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbroachStage = ShelfbroachStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbroachMark = ShelfbroachMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbroachStats = ShelfbroachStats.Empty
        private set

    /** 当前锥角（已钳制）。 */
    private var angle: Float = ANGLE_MIN

    /** 当前出挑长（已钳制）。 */
    private var overhang: Float = OVERHANG_MIN

    /** 是否已设锥角（判据⑥ 齐套口径）。 */
    private var angleKnown: Boolean = false

    /** 是否已设出挑；未设前不触发易折标记，避免空数据误报。 */
    private var overhangKnown: Boolean = false

    /** 当前易折标记（快照回读）。 */
    private var fragile: Boolean = false

    /** 当前锐利感（快照回读）。 */
    private var sharpness: Float = 0f

    /** 上一条原始锥角；用于判据⑤幂等比对。 */
    private var rawAngle: Float? = null

    /** 上一条原始出挑；用于判据⑤幂等比对。 */
    private var rawOverhang: Float? = null

    /** 降级置位：发生过 clamped / fragile 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbroachEvent): BroachState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbroachEvent.SetAngle -> onSetAngle(event.a)
            is ShelfbroachEvent.SetOverhang -> onSetOverhang(event.o)
            ShelfbroachEvent.Reset -> onReset()
        }
    }

    private fun onSetAngle(a: Float): BroachState {
        if (stage == ShelfbroachStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (a.isNaN() || a.isInfinite()) {
            fail("锥角非有限值：$a")
            return state
        }
        angleKnown = true

        // 判据⑤：连续同角同挑幂等，早退不改状态，避免重复累加易折 / 钳制计数。
        val idempotent = rawAngle != null && rawAngle == a && rawOverhang != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbroachMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ANGLE_MIN || a > ANGLE_MAX
        angle = a.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = a

        recomputeSharpness()
        // 易折由挑长闸门共同判定：锥角事件只回读快照标记，不重复累计易折计数，避免同态双计。
        fragile = overhangKnown && overhang > FRAGILE_OVERHANG_GATE && angle < FRAGILE_ANGLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfbroachMark.CLAMPED
        } else {
            lastMark = ShelfbroachMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOverhang(o: Float): BroachState {
        if (stage == ShelfbroachStage.Failed) {
            return reject()
        }
        // 判据⑥：未设锥角时出挑上报被拒，快照保持空态。
        if (!angleKnown) {
            return reject()
        }
        if (o.isNaN() || o.isInfinite()) {
            fail("出挑长非有限值：$o")
            return state
        }
        overhangKnown = true

        // 判据⑤：连续同挑同角幂等，早退不改状态。
        val idempotent = rawAngle != null && rawOverhang != null && rawOverhang == o
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbroachMark.IDEMPOTENT
            return publish()
        }

        val clamped = o < OVERHANG_MIN || o > OVERHANG_MAX
        overhang = o.coerceIn(OVERHANG_MIN, OVERHANG_MAX)
        rawOverhang = o

        recomputeSharpness()
        fragile = overhang > FRAGILE_OVERHANG_GATE && angle < FRAGILE_ANGLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbroachMark.CLAMPED
            }
            fragile -> {
                degraded = true
                stats = stats.copy(fragileCount = stats.fragileCount + 1)
                lastMark = ShelfbroachMark.FRAGILE
            }
            else -> lastMark = ShelfbroachMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：锐利感 = min(1, (1 − |锥角−60|/120)×0.6 + 出挑/80×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSharpness() {
        val angleDeviation = abs(angle - ANGLE_CENTER) / ANGLE_DEVIATION_BASE
        val anglePart = (1f - angleDeviation) * ANGLE_WEIGHT
        val overhangPart = overhang / OVERHANG_BASE * OVERHANG_WEIGHT
        val rawSharpness = anglePart + overhangPart
        sharpness = min(SHARPNESS_MAX, rawSharpness.coerceIn(SHARPNESS_MIN, SHARPNESS_MAX))
    }

    private fun onReset(): BroachState {
        angle = ANGLE_MIN
        overhang = OVERHANG_MIN
        angleKnown = false
        overhangKnown = false
        fragile = false
        sharpness = 0f
        rawAngle = null
        rawOverhang = null
        degraded = false
        stage = ShelfbroachStage.Empty
        reason = null
        lastMark = ShelfbroachMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbroachStage.Failed) {
            return
        }
        // 空态由两维已设标志（齐套）判定；齐套前钳制 / 坏标记置位不把阶段顶成 Degraded。
        stage = when {
            !angleKnown || !overhangKnown -> ShelfbroachStage.Empty
            degraded -> ShelfbroachStage.Degraded
            else -> ShelfbroachStage.Ready
        }
    }

    private fun reject(): BroachState {
        lastMark = ShelfbroachMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfbroachStage.Failed
        lastMark = ShelfbroachMark.INVALID
    }

    private fun publish(): BroachState {
        state = BroachState(
            spec = BroachSpec(coneAngleDeg = angle, overhangMm = overhang),
            sharpness = sharpness,
            fragile = fragile,
        )
        return state
    }
}
