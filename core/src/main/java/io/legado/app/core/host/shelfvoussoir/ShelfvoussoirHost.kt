package io.legado.app.core.host.shelfvoussoir

import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirEvent
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirMark
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirStage
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirStats
import io.legado.app.core.host.shelfvoussoir.VoussoirSpec
import io.legado.app.core.host.shelfvoussoir.VoussoirState
import kotlin.math.min

/**
 * 楔拱石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，楔数 / 灰缝钳制、
 * 密实度折算与错缝判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① voussoirCount 钳到 [3, 31]，越界计 clamped。
 * - ② jointMm 钳到 [1, 20]，越界计 clamped。
 * - ③ tightness = min(1, 楔数/31×0.6 + (1 − 灰缝/20)×0.4)，钳到 [0, 1]。
 * - ④ jointMm > 12 时 misaligned=true，计 misaligned。
 * - ⑤ 同楔同缝幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / misaligned）/ Empty（未设楔数）/ Failed。
 */
class ShelfvoussoirHost {

    private companion object {
        /** 楔数下限（判据①）。 */
        const val COUNT_MIN = 3

        /** 楔数上限（判据①）。 */
        const val COUNT_MAX = 31

        /** 楔数折算基准：31 楔时楔项为 1（判据③）。 */
        const val COUNT_BASE = 31

        /** 灰缝下限（毫米，判据②）。 */
        const val JOINT_MIN = 1f

        /** 灰缝上限（毫米，判据②）。 */
        const val JOINT_MAX = 20f

        /** 灰缝折算基准：20mm 时灰缝项归一到 0（判据③）。 */
        const val JOINT_BASE = 20f

        /** 楔项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.6f

        /** 灰缝项权重（判据③）。 */
        const val JOINT_WEIGHT = 0.4f

        /** 密实度下限（判据③）。 */
        const val TIGHT_MIN = 0f

        /** 密实度上限（判据③）。 */
        const val TIGHT_MAX = 1f

        /** 错缝闸门：灰缝厚严格大于 12mm 才判错缝（判据④）。 */
        const val MISALIGN_GATE = 12f
    }

    /** 当前楔拱石快照（不可变，外部只读）。 */
    var state: VoussoirState = VoussoirState(
        spec = VoussoirSpec(voussoirCount = COUNT_MIN, jointMm = JOINT_MIN),
        tightness = 0f,
        misaligned = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvoussoirStage = ShelfvoussoirStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvoussoirMark = ShelfvoussoirMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvoussoirStats = ShelfvoussoirStats.Empty
        private set

    /** 当前楔数（已钳制）。 */
    private var count: Int = COUNT_MIN

    /** 当前灰缝厚（已钳制）。 */
    private var joint: Float = JOINT_MIN

    /** 是否已设楔数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设灰缝；未设前不触发错缝标记，避免空数据误报。 */
    private var jointKnown: Boolean = false

    /** 当前错缝标记（快照回读）。 */
    private var misaligned: Boolean = false

    /** 当前密实度（快照回读）。 */
    private var tightness: Float = 0f

    /** 上一条原始楔数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始灰缝厚；用于判据⑤幂等比对。 */
    private var rawJoint: Float? = null

    /** 降级置位：发生过 clamped / misaligned 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfvoussoirEvent): VoussoirState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfvoussoirEvent.SetCount -> onSetCount(event.n)
            is ShelfvoussoirEvent.SetJoint -> onSetJoint(event.j)
            ShelfvoussoirEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): VoussoirState {
        if (stage == ShelfvoussoirStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同楔同缝幂等，早退不改状态，避免重复累加错缝 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawJoint != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvoussoirMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeTightness()
        // 错缝由灰缝闸门共同判定：楔数事件只回读快照标记，不重复累计错缝计数，避免同态双计。
        misaligned = jointKnown && joint > MISALIGN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfvoussoirMark.CLAMPED
        } else {
            lastMark = ShelfvoussoirMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetJoint(j: Float): VoussoirState {
        if (stage == ShelfvoussoirStage.Failed) {
            return reject()
        }
        if (j.isNaN() || j.isInfinite()) {
            fail("灰缝厚非有限值：$j")
            return state
        }
        // 判据⑥：未设楔数时灰缝上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        jointKnown = true

        // 判据⑤：连续同缝同楔幂等，早退不改状态。
        val idempotent = rawCount != null && rawJoint != null && rawJoint == j
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvoussoirMark.IDEMPOTENT
            return publish()
        }

        val clamped = j < JOINT_MIN || j > JOINT_MAX
        joint = j.coerceIn(JOINT_MIN, JOINT_MAX)
        rawJoint = j

        recomputeTightness()
        misaligned = joint > MISALIGN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfvoussoirMark.CLAMPED
            }
            misaligned -> {
                degraded = true
                stats = stats.copy(misalignedCount = stats.misalignedCount + 1)
                lastMark = ShelfvoussoirMark.MISALIGNED
            }
            else -> lastMark = ShelfvoussoirMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：密实度 = min(1, 楔数/31×0.6 + (1 − 灰缝/20)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeTightness() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val jointPart = (1f - joint / JOINT_BASE) * JOINT_WEIGHT
        val rawTight = countPart + jointPart
        tightness = min(TIGHT_MAX, rawTight.coerceIn(TIGHT_MIN, TIGHT_MAX))
    }

    private fun onReset(): VoussoirState {
        count = COUNT_MIN
        joint = JOINT_MIN
        countKnown = false
        jointKnown = false
        misaligned = false
        tightness = 0f
        rawCount = null
        rawJoint = null
        degraded = false
        stage = ShelfvoussoirStage.Empty
        reason = null
        lastMark = ShelfvoussoirMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfvoussoirStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfvoussoirStage.Empty
            degraded -> ShelfvoussoirStage.Degraded
            else -> ShelfvoussoirStage.Ready
        }
    }

    private fun reject(): VoussoirState {
        lastMark = ShelfvoussoirMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfvoussoirStage.Failed
        lastMark = ShelfvoussoirMark.INVALID
    }

    private fun publish(): VoussoirState {
        state = VoussoirState(
            spec = VoussoirSpec(voussoirCount = count, jointMm = joint),
            tightness = tightness,
            misaligned = misaligned,
        )
        return state
    }
}
