package io.legado.app.core.host.inkplate

import io.legado.app.core.host.inkplate.InkplateEvent
import io.legado.app.core.host.inkplate.InkplateMark
import io.legado.app.core.host.inkplate.InkplateStage
import io.legado.app.core.host.inkplate.InkplateStats
import io.legado.app.core.host.inkplate.PlateSpec
import io.legado.app.core.host.inkplate.PlateState
import kotlin.math.min

/**
 * 雕版墨版状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，版数钳制、
 * 磨损折算与补版判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① plateCount 钳到 [1, 500]，越界计 clamped。
 * - ② printRuns 钳到 [0, 20000]，越界计 clamped。
 * - ③ wear = min(1, printRuns/(plateCount×4000))，钳到 [0, 1]。
 * - ④ wear > 0.8 时 needsRecut=true，计 needsRecut。
 * - ⑤ 同 plate+runs 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needsRecut）/ Empty（未设版数）/ Failed。
 */
class InkplateHost {

    private companion object {
        /** 版数下限（判据①）。 */
        const val PLATE_MIN = 1

        /** 版数上限（判据①）。 */
        const val PLATE_MAX = 500

        /** 印次下限（判据②）。 */
        const val RUNS_MIN = 0

        /** 印次上限（判据②）。 */
        const val RUNS_MAX = 20000

        /** 每版满磨损印次：4000 印（判据③）。 */
        const val RUNS_PER_PLATE = 4000f

        /** 磨损归一上限（判据③）。 */
        const val WEAR_MAX = 1f

        /** 补版阈值：磨损严格大于该值判需补版（判据④）。 */
        const val RECUT_THRESHOLD = 0.8f
    }

    /** 当前墨版快照（不可变，外部只读）。 */
    var state: PlateState = PlateState(
        spec = PlateSpec(plateCount = 0, printRuns = 0),
        wear = 0f,
        needsRecut = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkplateStage = InkplateStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkplateMark = InkplateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkplateStats = InkplateStats.Empty
        private set

    /** 当前版数（已钳制）。 */
    private var plateCount: Int = 0

    /** 当前印次（已钳制）。 */
    private var printRuns: Int = 0

    /** 是否已设版数（判据⑥ Empty 口径）。 */
    private var plateKnown: Boolean = false

    /** 当前需补版标记（快照回读）。 */
    private var needsRecut: Boolean = false

    /** 上一帧补版状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasNeedsRecut: Boolean = false

    /** 当前磨损度（快照回读）。 */
    private var wear: Float = 0f

    /** 上一条原始版数；用于判据⑤幂等比对。 */
    private var rawPlate: Int? = null

    /** 上一条原始印次；用于判据⑤幂等比对。 */
    private var rawRuns: Int? = null

    /** 降级置位：发生过 clamped / needsRecut 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkplateEvent): PlateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkplateEvent.SetPlate -> onSetPlate(event.n)
            is InkplateEvent.SetRuns -> onSetRuns(event.n)
            InkplateEvent.Reset -> onReset()
        }
    }

    private fun onSetPlate(n: Int): PlateState {
        if (stage == InkplateStage.Failed) {
            return reject()
        }
        plateKnown = true

        // 判据⑤：连续同版数同印次幂等，早退不改状态，避免重复累加补版 / 钳制计数。
        val idempotent = rawPlate != null && rawPlate == n && rawRuns != null && rawRuns == printRuns
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkplateMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PLATE_MIN || n > PLATE_MAX
        plateCount = n.coerceIn(PLATE_MIN, PLATE_MAX)
        rawPlate = n
        rawRuns = printRuns

        recomputeWear()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkplateMark.CLAMPED
            }
            needsRecut -> lastMark = InkplateMark.NEEDS_RECUT
            else -> lastMark = InkplateMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRuns(n: Int): PlateState {
        if (stage == InkplateStage.Failed) {
            return reject()
        }
        // 判据⑥：未设版数时印次上报被拒，快照保持 Empty。
        if (!plateKnown) {
            return reject()
        }

        // 判据⑤：连续同印次同版数幂等，早退不改状态。
        val idempotent = rawPlate != null && rawRuns != null && rawRuns == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkplateMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RUNS_MIN || n > RUNS_MAX
        printRuns = n.coerceIn(RUNS_MIN, RUNS_MAX)
        rawRuns = n

        recomputeWear()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkplateMark.CLAMPED
            }
            needsRecut -> lastMark = InkplateMark.NEEDS_RECUT
            else -> lastMark = InkplateMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PlateState {
        plateCount = 0
        printRuns = 0
        plateKnown = false
        needsRecut = false
        wasNeedsRecut = false
        wear = 0f
        rawPlate = null
        rawRuns = null
        degraded = false
        stage = InkplateStage.Empty
        lastMark = InkplateMark.PLAIN
        return publish()
    }

    /** 判据③：wear = min(1, printRuns/(plateCount×4000))，再钳到 [0, 1]；版数钳后 ≥1，不除零。 */
    private fun recomputeWear() {
        val denom = plateCount.toFloat() * RUNS_PER_PLATE
        val rawWear = printRuns.toFloat() / denom
        wear = min(WEAR_MAX, rawWear.coerceIn(0f, WEAR_MAX))
        val nextRecut = wear > RECUT_THRESHOLD
        // 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。
        if (nextRecut && !wasNeedsRecut) {
            degraded = true
            stats = stats.copy(recutCount = stats.recutCount + 1)
        }
        wasNeedsRecut = nextRecut
        needsRecut = nextRecut
    }

    private fun refreshStage() {
        if (stage == InkplateStage.Failed) {
            return
        }
        stage = when {
            !plateKnown -> InkplateStage.Empty
            degraded -> InkplateStage.Degraded
            else -> InkplateStage.Ready
        }
    }

    private fun reject(): PlateState {
        lastMark = InkplateMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PlateState {
        state = PlateState(
            spec = PlateSpec(plateCount = plateCount, printRuns = printRuns),
            wear = wear,
            needsRecut = needsRecut,
        )
        return state
    }
}
