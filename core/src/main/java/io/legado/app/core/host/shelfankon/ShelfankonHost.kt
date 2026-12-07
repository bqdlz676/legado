package io.legado.app.core.host.shelfankon

import kotlin.math.min

/**
 * 托角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，臂长 / 承重钳制、
 * 支撑效率折算与过载判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① armMm 钳到 [40, 320]，越界计 clamped。
 * - ② loadG 钳到 [0, 3000]，越界计 clamped。
 * - ③ support = min(1, 臂长/320×0.5 + (3000−承重)/3000×0.5)，再钳到 [0, 1]。
 * - ④ loadG > 2400 时 overloaded=true，计 overloaded。
 * - ⑤ 同臂长同承重幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overloaded）/ Empty（未设臂长）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfankonHost {

    private companion object {

        /** 臂长下限（毫米，判据①）。 */
        const val ARM_MIN = 40

        /** 臂长上限（毫米，判据①）。 */
        const val ARM_MAX = 320

        /** 承重下限（克，判据②）。 */
        const val LOAD_MIN = 0

        /** 承重上限（克，判据②）。 */
        const val LOAD_MAX = 3000

        /** 过载闸门：承重严格大于此值才计入过载（判据④）。 */
        const val OVERLOAD_GATE = 2400

        /** 臂长折合支撑效率权重（判据③）。 */
        const val WEIGHT_ARM = 0.5f

        /** 承重折合支撑效率权重（判据③）。 */
        const val WEIGHT_LOAD = 0.5f
    }

    /** 当前托角快照（不可变，外部只读）。 */
    var state: AnkonState = AnkonState(
        spec = AnkonSpec(armMm = ARM_MIN, loadG = LOAD_MIN),
        support = 0f,
        overloaded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: AnkonStage = AnkonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AnkonMark = AnkonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfankonStats = ShelfankonStats.Empty
        private set

    /** 当前臂长（已钳制）。 */
    private var arm: Int = ARM_MIN

    /** 当前承重（已钳制）。 */
    private var load: Int = LOAD_MIN

    /** 是否已设臂长（判据⑥ Empty 口径）。 */
    private var armKnown: Boolean = false

    /** 当前过载标记（快照回读）。 */
    private var overloaded: Boolean = false

    /** 当前支撑效率（快照回读）。 */
    private var support: Float = 0f

    /** 上一条原始臂长；用于判据⑤幂等比对。 */
    private var rawArm: Int? = null

    /** 上一条原始承重；用于判据⑤幂等比对。 */
    private var rawLoad: Int? = null

    /** 降级置位：发生过 clamped / overloaded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AnkonEvent): AnkonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is AnkonEvent.SetArm -> onSetArm(event.mm)
            is AnkonEvent.SetLoad -> onSetLoad(event.g)
            AnkonEvent.Reset -> onReset()
        }
    }

    private fun onSetArm(mm: Int): AnkonState {
        if (stage == AnkonStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同臂长同承重幂等，早退不改状态，避免重复累计过载 / 钳制计数。
        val idempotent = rawArm != null && rawArm == mm && rawLoad != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AnkonMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < ARM_MIN || mm > ARM_MAX
        arm = mm.coerceIn(ARM_MIN, ARM_MAX)
        rawArm = mm
        armKnown = true

        recomputeSupport()
        overloaded = load > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = AnkonMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = AnkonMark.OVERLOADED
            }
            else -> lastMark = AnkonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLoad(g: Int): AnkonState {
        if (stage == AnkonStage.Failed) {
            return reject()
        }
        // 判据⑥：未设臂长时承重上报被拒，快照保持 Empty。
        if (!armKnown) {
            return reject()
        }

        // 判据⑤：连续同承重同臂长幂等，早退不改状态。
        val idempotent = rawArm != null && rawLoad != null && rawLoad == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AnkonMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < LOAD_MIN || g > LOAD_MAX
        load = g.coerceIn(LOAD_MIN, LOAD_MAX)
        rawLoad = g

        recomputeSupport()
        overloaded = load > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = AnkonMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = AnkonMark.OVERLOADED
            }
            else -> lastMark = AnkonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：support = min(1, 臂长/320×0.5 + (3000−承重)/3000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSupport() {
        val armPart = arm.toFloat() / ARM_MAX.toFloat() * WEIGHT_ARM
        val loadPart = (LOAD_MAX - load).toFloat() / LOAD_MAX.toFloat() * WEIGHT_LOAD
        support = min(1f, armPart + loadPart).coerceIn(0f, 1f)
    }

    private fun onReset(): AnkonState {
        arm = ARM_MIN
        load = LOAD_MIN
        armKnown = false
        overloaded = false
        support = 0f
        rawArm = null
        rawLoad = null
        degraded = false
        stage = AnkonStage.Empty
        reason = null
        lastMark = AnkonMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == AnkonStage.Failed) {
            return
        }
        stage = when {
            !armKnown -> AnkonStage.Empty
            degraded -> AnkonStage.Degraded
            else -> AnkonStage.Ready
        }
    }

    private fun reject(): AnkonState {
        lastMark = AnkonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = AnkonStage.Failed
        lastMark = AnkonMark.INVALID
    }

    private fun publish(): AnkonState {
        state = AnkonState(
            spec = AnkonSpec(armMm = arm, loadG = load),
            support = support,
            overloaded = overloaded,
        )
        return state
    }
}
