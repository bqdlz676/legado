package io.legado.app.core.host.inkvandyke

import io.legado.app.core.host.inkvandyke.VandykeSpec
import io.legado.app.core.host.inkvandyke.VandykeState
import io.legado.app.core.host.inkvandyke.InkvandykeEvent
import io.legado.app.core.host.inkvandyke.InkvandykeMark
import io.legado.app.core.host.inkvandyke.InkvandykeStage
import io.legado.app.core.host.inkvandyke.InkvandykeStats
import kotlin.math.min

/**
 * 凡戴克棕墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浸提时长 / 铁盐比例钳制、
 * 沉着度折算与泛绿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① peatHours 钳到 [0, 72]，越界计 clamped。
 * - ② ironSaltRatio 钳到 [0, 0.5]，越界计 clamped。
 * - ③ depth = min(1, 时长/72×0.5 + 铁盐/0.5×0.5)，钳到 [0, 1]。
 * - ④ ironSaltRatio > 0.3f 时 greened=true，计 greened。
 * - ⑤ 同时同铁盐幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / greened）/ Empty（未设浸提）/ Failed。
 */
class InkvandykeHost {

    private companion object {
        /** 浸提时长下限（小时，判据①）。 */
        const val PEAT_MIN = 0

        /** 浸提时长上限（小时，判据①）。 */
        const val PEAT_MAX = 72

        /** 时长折算基准：72 小时时时长项为 1（判据③）。 */
        const val PEAT_BASE = 72f

        /** 时长项权重（判据③）。 */
        const val PEAT_WEIGHT = 0.5f

        /** 铁盐比例下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁盐比例上限（判据②）。 */
        const val IRON_MAX = 0.5f

        /** 铁盐折算基准：0.5 时铁盐项为 1（判据③）。 */
        const val IRON_BASE = 0.5f

        /** 铁盐项权重（判据③）。 */
        const val IRON_WEIGHT = 0.5f

        /** 沉着度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 沉着度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 泛绿闸门：铁盐比例严格大于 0.3 才计入泛绿（判据④）。 */
        const val GREEN_GATE = 0.3f
    }

    /** 当前棕墨快照（不可变，外部只读）。 */
    var state: VandykeState = VandykeState(
        spec = VandykeSpec(peatHours = PEAT_MIN, ironSaltRatio = IRON_MIN),
        depth = 0f,
        greened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkvandykeStage = InkvandykeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkvandykeMark = InkvandykeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkvandykeStats = InkvandykeStats.Empty
        private set

    /** 当前浸提时长（已钳制）。 */
    private var peat: Int = PEAT_MIN

    /** 当前铁盐比例（已钳制）。 */
    private var iron: Float = IRON_MIN

    /** 是否已设浸提时长（判据⑥ Empty 口径）。 */
    private var peatKnown: Boolean = false

    /** 当前泛绿标记（快照回读）。 */
    private var greened: Boolean = false

    /** 当前沉着度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawPeat: Int? = null

    /** 上一条原始铁盐；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 降级置位：发生过 clamped / greened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkvandykeEvent): VandykeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkvandykeEvent.SetPeat -> onSetPeat(event.h)
            is InkvandykeEvent.SetIronSalt -> onSetIronSalt(event.v)
            InkvandykeEvent.Reset -> onReset()
        }
    }

    private fun onSetPeat(h: Int): VandykeState {
        if (stage == InkvandykeStage.Failed) {
            return reject()
        }
        peatKnown = true

        // 判据⑤：连续同时同铁盐幂等，早退不改状态，避免重复累加泛绿 / 钳制计数。
        val idempotent = rawPeat != null && rawPeat == h && rawIron != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkvandykeMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < PEAT_MIN || h > PEAT_MAX
        peat = h.coerceIn(PEAT_MIN, PEAT_MAX)
        rawPeat = h

        recomputeDepth()
        // 泛绿由铁盐闸门判定：时长事件只回读快照标记，不重复累计泛绿计数，避免同态双计。
        greened = iron > GREEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkvandykeMark.CLAMPED
            }
            greened -> {
                degraded = true
                stats = stats.copy(greenedCount = stats.greenedCount + 1)
                lastMark = InkvandykeMark.GREENED
            }
            else -> lastMark = InkvandykeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIronSalt(v: Float): VandykeState {
        if (stage == InkvandykeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铁盐比例非有限值：$v")
            return state
        }
        // 判据⑥：未设浸提时长时铁盐上报被拒，快照保持 Empty。
        if (!peatKnown) {
            return reject()
        }

        // 判据⑤：连续同铁盐同时长幂等，早退不改状态。
        val idempotent = rawPeat != null && rawIron != null && rawIron == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkvandykeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < IRON_MIN || v > IRON_MAX
        iron = v.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = v

        recomputeDepth()
        greened = iron > GREEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkvandykeMark.CLAMPED
            }
            greened -> {
                degraded = true
                stats = stats.copy(greenedCount = stats.greenedCount + 1)
                lastMark = InkvandykeMark.GREENED
            }
            else -> lastMark = InkvandykeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉着度 = min(1, 时长/72×0.5 + 铁盐/0.5×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val peatPart = peat.toFloat() / PEAT_BASE * PEAT_WEIGHT
        val ironPart = iron / IRON_BASE * IRON_WEIGHT
        val rawDepth = peatPart + ironPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): VandykeState {
        peat = PEAT_MIN
        iron = IRON_MIN
        peatKnown = false
        greened = false
        depth = 0f
        rawPeat = null
        rawIron = null
        degraded = false
        stage = InkvandykeStage.Empty
        reason = null
        lastMark = InkvandykeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkvandykeStage.Failed) {
            return
        }
        stage = when {
            !peatKnown -> InkvandykeStage.Empty
            degraded -> InkvandykeStage.Degraded
            else -> InkvandykeStage.Ready
        }
    }

    private fun reject(): VandykeState {
        lastMark = InkvandykeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkvandykeStage.Failed
        lastMark = InkvandykeMark.INVALID
    }

    private fun publish(): VandykeState {
        state = VandykeState(
            spec = VandykeSpec(peatHours = peat, ironSaltRatio = iron),
            depth = depth,
            greened = greened,
        )
        return state
    }
}
