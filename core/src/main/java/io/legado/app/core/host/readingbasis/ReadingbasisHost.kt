package io.legado.app.core.host.readingbasis

import io.legado.app.core.host.readingbasis.BasisSpec
import io.legado.app.core.host.readingbasis.BasisState
import io.legado.app.core.host.readingbasis.ReadingbasisEvent
import io.legado.app.core.host.readingbasis.ReadingbasisMark
import io.legado.app.core.host.readingbasis.ReadingbasisStage
import io.legado.app.core.host.readingbasis.ReadingbasisStats

/**
 * 台基状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，级数 / 基座宽钳制与矮趴判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① steps 钳到 [1, 9]，越界计 clamped。
 * - ② plinthMm 钳到 [200, 1500]，越界计 clamped。
 * - ③ stance = min(1, 级数/9×0.5 + 基座宽/1500×0.5)，钳到 [0,1]。
 * - ④ plinthMm > 1200 时 squat=true，计 squat（1200 不判）；矮趴判定需基座宽齐套，
 *   且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同一 (steps, plinthMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / squat）/ Empty（未设级数）/ Failed。
 * - ⑦ 未设级数时基座宽动作被拒，计 rejected。
 */
class ReadingbasisHost {

    private companion object {
        /** 级数下限（判据①）。 */
        const val STEP_MIN = 1

        /** 级数上限（判据①）。 */
        const val STEP_MAX = 9

        /** 基座宽下限 mm（判据②）。 */
        const val PLINTH_MIN = 200

        /** 基座宽上限 mm（判据②）。 */
        const val PLINTH_MAX = 1500

        /** 矮趴阈值：基座宽严格大于此值判 squat（判据④）。 */
        const val SQUAT_ABOVE = 1200

        /** 级数折合稳重度权重（判据③）。 */
        const val WEIGHT_STEP = 0.5f

        /** 基座宽折合稳重度权重（判据③）。 */
        const val WEIGHT_PLINTH = 0.5f

        /** 级数归一满量程（判据③）。 */
        const val STEP_FULL = 9f

        /** 基座宽归一满量程（判据③）。 */
        const val PLINTH_FULL = 1500f
    }

    /** 当前台基快照（不可变，外部只读）；未设级数时规格为下限值。 */
    var state: BasisState = BasisState(
        spec = BasisSpec(steps = STEP_MIN, plinthMm = PLINTH_MIN),
        stance = 0f,
        squat = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbasisStage = ReadingbasisStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbasisMark = ReadingbasisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbasisStats = ReadingbasisStats.Empty
        private set

    /** 级数是否已设置；未设置落 Empty（判据⑥）。 */
    private var stepsSet: Boolean = false

    /** 基座宽是否已设置；未设置前首条基座宽事件不算幂等（判据⑤）。 */
    private var plinthSet: Boolean = false

    /** 当前归一后的级数。 */
    private var steps: Int = STEP_MIN

    /** 当前归一后的基座宽 mm。 */
    private var plinth: Int = PLINTH_MIN

    /** 当前稳重度。 */
    private var stance: Float = 0f

    /** 当前是否矮趴。 */
    private var squat: Boolean = false

    /** 降级置位：发生过 clamped / squat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbasisEvent): BasisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbasisEvent.SetSteps -> onSetSteps(event.n)
            is ReadingbasisEvent.SetPlinth -> onSetPlinth(event.mm)
            ReadingbasisEvent.Reset -> onReset()
        }
    }

    private fun onSetSteps(n: Int): BasisState {
        if (stage == ReadingbasisStage.Failed) {
            return reject()
        }
        val clamped = n < STEP_MIN || n > STEP_MAX
        val stepClamped = n.coerceIn(STEP_MIN, STEP_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stepsSet && stepClamped == steps && plinth == this.plinth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbasisMark.IDEMPOTENT
            return publish()
        }

        steps = stepClamped
        stepsSet = true
        val wasSquat = squat
        recompute()
        // 判据④：次维（基座宽）未上报时不据默认零值判矮趴；齐套后按 false→true 跃迁落账一次。
        val squatNow = plinthSet && plinth > SQUAT_ABOVE
        squat = squatNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squatNow) {
            degraded = true
            if (!wasSquat) {
                stats = stats.copy(squatCount = stats.squatCount + 1)
            }
        }
        lastMark = when {
            squatNow -> ReadingbasisMark.SQUAT
            clamped -> ReadingbasisMark.CLAMPED
            else -> ReadingbasisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPlinth(mm: Int): BasisState {
        if (stage == ReadingbasisStage.Failed) {
            return reject()
        }
        // 判据⑦：未设级数时基座宽动作被拒，快照保持空态。
        if (!stepsSet) {
            return reject()
        }

        val clamped = mm < PLINTH_MIN || mm > PLINTH_MAX
        val plinthClamped = mm.coerceIn(PLINTH_MIN, PLINTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等；基座宽未设前首条事件不记幂等。
        if (plinthSet && plinthClamped == plinth && steps == this.steps) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbasisMark.IDEMPOTENT
            return publish()
        }

        plinth = plinthClamped
        plinthSet = true
        val wasSquat = squat
        recompute()
        val squatNow = plinth > SQUAT_ABOVE
        squat = squatNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squatNow) {
            degraded = true
            if (!wasSquat) {
                stats = stats.copy(squatCount = stats.squatCount + 1)
            }
        }
        lastMark = when {
            squatNow -> ReadingbasisMark.SQUAT
            clamped -> ReadingbasisMark.CLAMPED
            else -> ReadingbasisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 稳重度 = 级数/9×0.5 + 基座宽/1500×0.5，钳到 [0,1]（判据③）；矮趴判定在分发侧落账。 */
    private fun recompute() {
        val stepPart = steps.toFloat() / STEP_FULL * WEIGHT_STEP
        val plinthPart = plinth.toFloat() / PLINTH_FULL * WEIGHT_PLINTH
        stance = minOf(1f, stepPart + plinthPart).coerceIn(0f, 1f)
    }

    private fun onReset(): BasisState {
        stepsSet = false
        plinthSet = false
        steps = STEP_MIN
        plinth = PLINTH_MIN
        stance = 0f
        squat = false
        degraded = false
        stage = ReadingbasisStage.Empty
        reason = null
        lastMark = ReadingbasisMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbasisStage.Failed) {
            return
        }
        stage = when {
            !stepsSet -> ReadingbasisStage.Empty
            degraded -> ReadingbasisStage.Degraded
            else -> ReadingbasisStage.Ready
        }
    }

    private fun reject(): BasisState {
        lastMark = ReadingbasisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): BasisState {
        state = BasisState(
            spec = BasisSpec(steps = steps, plinthMm = plinth),
            stance = stance,
            squat = squat,
        )
        return state
    }
}
