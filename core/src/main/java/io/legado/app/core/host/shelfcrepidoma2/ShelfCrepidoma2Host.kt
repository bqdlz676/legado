package io.legado.app.core.host.shelfcrepidoma2

import io.legado.app.core.host.shelfcrepidoma2.Crepidoma2Spec
import io.legado.app.core.host.shelfcrepidoma2.Crepidoma2State
import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Event
import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Mark
import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Stage
import io.legado.app.core.host.shelfcrepidoma2.ShelfCrepidoma2Stats

/**
 * 台基座（crepidoma2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，级数 / 台座宽钳制与埋没判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① steps 钳到 [1, 7]，越界计 clamped。
 * - ② platformMm 钳到 [150, 900]，越界计 clamped。
 * - ③ podium = min(1, 级数/7×0.45 + 台座宽/900×0.55)，钳到 [0,1]。
 * - ④ platformMm < 250 时 buried=true，计 buried（250 不判）。
 * - ⑤ 未设级数时台座宽动作被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（有 clamped / buried）/ Empty（未设级数）/ Failed。
 *
 * 二阶口径：buried 由第二字段台座宽决定；首字段刚设、台座宽仍是默认值时不回读埋没，
 * 只在台座宽 setter 成功后置位（防 W586 式误判）。
 */
class ShelfCrepidoma2Host {

    private companion object {
        /** 级数下限（判据①）。 */
        const val STEPS_MIN = 1

        /** 级数上限（判据①）。 */
        const val STEPS_MAX = 7

        /** 台座宽下限（判据②）。 */
        const val PLATFORM_MIN = 150

        /** 台座宽上限（判据②）。 */
        const val PLATFORM_MAX = 900

        /** 埋没阈值：台座宽严格小于此值判 buried（判据④）。 */
        const val BURIED_BELOW = 250

        /** 级数折合基座感权重（判据③）。 */
        const val WEIGHT_STEPS = 0.45f

        /** 台座宽折合基座感权重（判据③）。 */
        const val WEIGHT_PLATFORM = 0.55f

        /** 级数归一满量程（判据③）。 */
        const val STEPS_FULL = 7f

        /** 台座宽归一满量程（判据③）。 */
        const val PLATFORM_FULL = 900f
    }

    /** 当前台基快照（不可变，外部只读）；未设级数时规格为钳制下限。 */
    var state: Crepidoma2State = Crepidoma2State(
        spec = Crepidoma2Spec(steps = STEPS_MIN, platformMm = PLATFORM_MIN),
        podium = 0f,
        buried = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfcrepidoma2Stage = Shelfcrepidoma2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfcrepidoma2Mark = Shelfcrepidoma2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfCrepidoma2Stats = ShelfCrepidoma2Stats.Empty
        private set

    /** 级数是否已设置；未设置落 Empty（判据⑥）。 */
    private var stepsSet: Boolean = false

    /** 当前归一后的级数。 */
    private var steps: Int = STEPS_MIN

    /** 台座宽是否已设置；未设置不回读埋没（二阶口径）。 */
    private var platformSet: Boolean = false

    /** 当前归一后的台座宽（毫米）。 */
    private var platform: Int = PLATFORM_MIN

    /** 当前基座感。 */
    private var podium: Float = 0f

    /** 当前是否埋没。 */
    private var buried: Boolean = false

    /** 降级置位：发生过 clamped / buried 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：级数/台座宽钳制、基座感折算与埋没判定只此一处改内部规格，
     * 外部不就地改级数台座宽，保证 Ready/Degraded/Empty/Failed 四态迁移与折算口径一致。
     */
    fun dispatch(event: Shelfcrepidoma2Event): Crepidoma2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfcrepidoma2Event.SetSteps -> onSetSteps(event.n)
            is Shelfcrepidoma2Event.SetPlatform -> onSetPlatform(event.mm)
            Shelfcrepidoma2Event.Reset -> onReset()
        }
    }

    private fun onSetSteps(n: Int): Crepidoma2State {
        if (stage == Shelfcrepidoma2Stage.Failed) {
            return reject()
        }
        val clamped = n < STEPS_MIN || n > STEPS_MAX
        val stepsClamped = n.coerceIn(STEPS_MIN, STEPS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stepsSet && stepsClamped == steps && platform == this.platform) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcrepidoma2Mark.IDEMPOTENT
            return publish()
        }

        steps = stepsClamped
        stepsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (buried) {
            degraded = true
            stats = stats.copy(buriedCount = stats.buriedCount + 1)
        }
        lastMark = when {
            buried -> Shelfcrepidoma2Mark.BURIED
            clamped -> Shelfcrepidoma2Mark.CLAMPED
            else -> Shelfcrepidoma2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPlatform(mm: Int): Crepidoma2State {
        if (stage == Shelfcrepidoma2Stage.Failed) {
            return reject()
        }
        // 判据⑤：未设级数时台座宽动作被拒，快照保持空态。
        if (!stepsSet) {
            return reject()
        }
        val clamped = mm < PLATFORM_MIN || mm > PLATFORM_MAX
        val platformClamped = mm.coerceIn(PLATFORM_MIN, PLATFORM_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (stepsSet && platformClamped == platform && steps == this.steps) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcrepidoma2Mark.IDEMPOTENT
            return publish()
        }

        platform = platformClamped
        platformSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (buried) {
            degraded = true
            stats = stats.copy(buriedCount = stats.buriedCount + 1)
        }
        lastMark = when {
            buried -> Shelfcrepidoma2Mark.BURIED
            clamped -> Shelfcrepidoma2Mark.CLAMPED
            else -> Shelfcrepidoma2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 基座感 = 级数/7×0.45 + 台座宽/900×0.55，钳到 [0,1]；埋没 = 台座宽已设且 < 250（判据③④）。 */
    private fun recompute() {
        val stepsPart = steps.toFloat() / STEPS_FULL * WEIGHT_STEPS
        val platformPart = platform.toFloat() / PLATFORM_FULL * WEIGHT_PLATFORM
        podium = minOf(1f, stepsPart + platformPart).coerceIn(0f, 1f)
        buried = platformSet && platform < BURIED_BELOW
    }

    private fun onReset(): Crepidoma2State {
        stepsSet = false
        platformSet = false
        steps = STEPS_MIN
        platform = PLATFORM_MIN
        podium = 0f
        buried = false
        degraded = false
        stage = Shelfcrepidoma2Stage.Empty
        reason = null
        lastMark = Shelfcrepidoma2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfcrepidoma2Stage.Failed) {
            return
        }
        stage = when {
            !stepsSet -> Shelfcrepidoma2Stage.Empty
            degraded -> Shelfcrepidoma2Stage.Degraded
            else -> Shelfcrepidoma2Stage.Ready
        }
    }

    private fun reject(): Crepidoma2State {
        lastMark = Shelfcrepidoma2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Crepidoma2State {
        state = Crepidoma2State(
            spec = Crepidoma2Spec(steps = steps, platformMm = platform),
            podium = podium,
            buried = buried,
        )
        return state
    }
}
