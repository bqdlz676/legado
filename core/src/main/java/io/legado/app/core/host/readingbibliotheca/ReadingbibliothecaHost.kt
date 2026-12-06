package io.legado.app.core.host.readingbibliotheca

import kotlin.math.min

/**
 * 阅读书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊架 / 册数钳制、
 * 索书效率折算与混乱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfRunM 钳到 [10, 300]，越界计 clamped。
 * - ② catalogVolumeCount 钳到 [100, 20000]，越界计 clamped。
 * - ③ efficiency = min(1, 廊架/300×0.5 + 册数/20000×0.5)，钳到 [0, 1]。
 * - ④ catalogVolumeCount > 15000 时 disordered=true，计 disordered。
 * - ⑤ 同架同册幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / disordered）/ Empty（未设廊架）/ Failed。
 */
class ReadingbibliothecaHost {

    private companion object {
        /** 廊架总长下限（米，判据①）。 */
        const val RUN_MIN = 10

        /** 廊架总长上限（米，判据①）。 */
        const val RUN_MAX = 300

        /** 廊架折算基准：300m 时廊架项为 1（判据③）。 */
        const val RUN_BASE = 300f

        /** 廊架项权重（判据③）。 */
        const val RUN_WEIGHT = 0.5f

        /** 册数下限（判据②）。 */
        const val VOL_MIN = 100

        /** 册数上限（判据②）。 */
        const val VOL_MAX = 20000

        /** 册数折算基准：20000 册时册数项为 1（判据③）。 */
        const val VOL_BASE = 20000f

        /** 册数项权重（判据③）。 */
        const val VOL_WEIGHT = 0.5f

        /** 索书效率下限（判据③）。 */
        const val EFFICIENCY_MIN = 0f

        /** 索书效率上限（判据③）。 */
        const val EFFICIENCY_MAX = 1f

        /** 混乱闸门：册数严格大于 15000 才计入混乱（判据④）。 */
        const val DISORDER_GATE = 15000
    }

    /** 当前阅读书库快照（不可变，外部只读）。 */
    var state: BibliothecaState = BibliothecaState(
        spec = BibliothecaSpec(shelfRunM = RUN_MIN, catalogVolumeCount = VOL_MIN),
        efficiency = 0f,
        disordered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbibliothecaStage = ReadingbibliothecaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbibliothecaMark = ReadingbibliothecaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbibliothecaStats = ReadingbibliothecaStats.Empty
        private set

    /** 当前廊架总长（已钳制）。 */
    private var run: Int = RUN_MIN

    /** 当前目录册数（已钳制）。 */
    private var volumes: Int = VOL_MIN

    /** 是否已设廊架（判据⑥ Empty 口径）。 */
    private var runKnown: Boolean = false

    /** 是否已设册数；未设前不触发混乱标记，避免空数据误报。 */
    private var volumesKnown: Boolean = false

    /** 当前混乱标记（快照回读）。 */
    private var disordered: Boolean = false

    /** 当前索书效率（快照回读）。 */
    private var efficiency: Float = 0f

    /** 上一条原始廊架；用于判据⑤幂等比对。 */
    private var rawRun: Int? = null

    /** 上一条原始册数；用于判据⑤幂等比对。 */
    private var rawVolumes: Int? = null

    /** 降级置位：发生过 clamped / disordered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbibliothecaEvent): BibliothecaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbibliothecaEvent.SetRun -> onSetRun(event.n)
            is ReadingbibliothecaEvent.SetVolumes -> onSetVolumes(event.n)
            ReadingbibliothecaEvent.Reset -> onReset()
        }
    }

    private fun onSetRun(n: Int): BibliothecaState {
        if (stage == ReadingbibliothecaStage.Failed) {
            return reject()
        }
        runKnown = true

        // 判据⑤：连续同架同册幂等，早退不改状态，避免重复累加混乱 / 钳制计数。
        val idempotent = rawRun != null && rawRun == n && rawVolumes != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbibliothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RUN_MIN || n > RUN_MAX
        run = n.coerceIn(RUN_MIN, RUN_MAX)
        rawRun = n

        recomputeEfficiency()
        // 混乱由册数闸门判定：廊架事件只回读快照标记，不重复累计混乱计数，避免同态双计。
        disordered = volumesKnown && volumes > DISORDER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingbibliothecaMark.CLAMPED
        } else {
            lastMark = ReadingbibliothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVolumes(n: Int): BibliothecaState {
        if (stage == ReadingbibliothecaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊架时册数上报被拒，快照保持 Empty。
        if (!runKnown) {
            return reject()
        }
        volumesKnown = true

        // 判据⑤：连续同册同架幂等，早退不改状态。
        val idempotent = rawRun != null && rawVolumes != null && rawVolumes == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbibliothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < VOL_MIN || n > VOL_MAX
        volumes = n.coerceIn(VOL_MIN, VOL_MAX)
        rawVolumes = n

        recomputeEfficiency()
        disordered = volumes > DISORDER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbibliothecaMark.CLAMPED
            }
            disordered -> {
                degraded = true
                stats = stats.copy(disorderedCount = stats.disorderedCount + 1)
                lastMark = ReadingbibliothecaMark.DISORDERED
            }
            else -> lastMark = ReadingbibliothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：效率 = min(1, 廊架/300×0.5 + 册数/20000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeEfficiency() {
        val runPart = run.toFloat() / RUN_BASE * RUN_WEIGHT
        val volumePart = volumes.toFloat() / VOL_BASE * VOL_WEIGHT
        val rawEfficiency = runPart + volumePart
        efficiency = min(EFFICIENCY_MAX, rawEfficiency.coerceIn(EFFICIENCY_MIN, EFFICIENCY_MAX))
    }

    private fun onReset(): BibliothecaState {
        run = RUN_MIN
        volumes = VOL_MIN
        runKnown = false
        volumesKnown = false
        disordered = false
        efficiency = 0f
        rawRun = null
        rawVolumes = null
        degraded = false
        stage = ReadingbibliothecaStage.Empty
        reason = null
        lastMark = ReadingbibliothecaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbibliothecaStage.Failed) {
            return
        }
        stage = when {
            !runKnown -> ReadingbibliothecaStage.Empty
            degraded -> ReadingbibliothecaStage.Degraded
            else -> ReadingbibliothecaStage.Ready
        }
    }

    private fun reject(): BibliothecaState {
        lastMark = ReadingbibliothecaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingbibliothecaStage.Failed
        lastMark = ReadingbibliothecaMark.INVALID
    }

    private fun publish(): BibliothecaState {
        state = BibliothecaState(
            spec = BibliothecaSpec(shelfRunM = run, catalogVolumeCount = volumes),
            efficiency = efficiency,
            disordered = disordered,
        )
        return state
    }
}
