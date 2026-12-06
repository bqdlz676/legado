package io.legado.app.core.host.readingperistyle

import io.legado.app.core.host.readingperistyle.PeristyleSpec
import io.legado.app.core.host.readingperistyle.PeristyleState
import io.legado.app.core.host.readingperistyle.ReadingperistyleEvent
import io.legado.app.core.host.readingperistyle.ReadingperistyleMark
import io.legado.app.core.host.readingperistyle.ReadingperistyleStage
import io.legado.app.core.host.readingperistyle.ReadingperistyleStats
import kotlin.math.min

/**
 * 阅读列柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 柱粗比钳制、
 * 节奏折算与遮景判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnCount 钳到 [6, 40]，越界计 clamped。
 * - ② columnSlenderness 钳到 [0, 1]，越界计 clamped。
 * - ③ rhythm = min(1, count/40 × 0.4 + slenderness × 0.6)，钳到 [0, 1]。
 * - ④ columnSlenderness < 0.2 时 blocksView=true，计 blocksView。
 * - ⑤ 同柱数同柱粗比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / blocksView）/ Empty（未设柱数）/ Failed。
 */
class ReadingperistyleHost {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COUNT_MIN = 6

        /** 柱数上限（判据①）。 */
        const val COUNT_MAX = 40

        /** 柱粗比下限（判据②）。 */
        const val SLIM_MIN = 0f

        /** 柱粗比上限（判据②）。 */
        const val SLIM_MAX = 1f

        /** 柱数满档基准：40 柱时柱数比为 1（判据③）。 */
        const val COUNT_BASE = 40f

        /** 柱数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.4f

        /** 柱粗比项权重（判据③）。 */
        const val SLIM_WEIGHT = 0.6f

        /** 节奏下限（判据③）。 */
        const val RHYTHM_MIN = 0f

        /** 节奏上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 遮景闸门：柱粗比严格小于 0.2（判据④）。 */
        const val BLOCK_GATE = 0.2f
    }

    /** 当前列柱廊快照（不可变，外部只读）。 */
    var state: PeristyleState = PeristyleState(
        spec = PeristyleSpec(columnCount = 6, columnSlenderness = 1f),
        rhythm = 0f,
        blocksView = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingperistyleStage = ReadingperistyleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingperistyleMark = ReadingperistyleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingperistyleStats = ReadingperistyleStats.Empty
        private set

    /** 当前柱数（已钳制）。 */
    private var count: Int = 6

    /** 当前柱粗比（已钳制）。 */
    private var slenderness: Float = 1f

    /** 是否已设柱数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 当前遮景标记（快照回读）。 */
    private var blocksView: Boolean = false

    /** 当前环廊节奏（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始柱数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始柱粗比；用于判据⑤幂等比对。 */
    private var rawSlim: Float? = null

    /** 降级置位：发生过 clamped / blocksView 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingperistyleEvent): PeristyleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingperistyleEvent.SetColumns -> onSetColumns(event.n)
            is ReadingperistyleEvent.SetSlenderness -> onSetSlenderness(event.s)
            ReadingperistyleEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): PeristyleState {
        if (stage == ReadingperistyleStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同柱数同柱粗比幂等，早退不改状态，避免重复累加遮景 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawSlim != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingperistyleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeRhythm()
        refreshBlocks()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingperistyleMark.CLAMPED
            }
            blocksView -> {
                degraded = true
                lastMark = ReadingperistyleMark.BLOCKS_VIEW
            }
            else -> lastMark = ReadingperistyleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSlenderness(s: Float): PeristyleState {
        if (stage == ReadingperistyleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱数时柱粗比上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("柱粗比非有限值：$s")
            return state
        }

        // 判据⑤：连续同柱粗比同柱数幂等，早退不改状态。
        val idempotent = rawCount != null && rawSlim != null && rawSlim == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingperistyleMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SLIM_MIN || s > SLIM_MAX
        slenderness = s.coerceIn(SLIM_MIN, SLIM_MAX)
        rawSlim = s

        recomputeRhythm()
        refreshBlocks()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingperistyleMark.CLAMPED
        } else if (blocksView) {
            lastMark = ReadingperistyleMark.BLOCKS_VIEW
        } else {
            lastMark = ReadingperistyleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：节奏 = min(1, count/40×0.4 + slenderness×0.6)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val slimPart = slenderness * SLIM_WEIGHT
        val rawRhythm = countPart + slimPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(RHYTHM_MIN, RHYTHM_MAX))
    }

    /** 判据④：柱粗比 < 0.2 判遮景；仅在 false→true 跃迁时落账，避免同态双计。 */
    private fun refreshBlocks() {
        val nextBlocks = slenderness < BLOCK_GATE
        if (nextBlocks && !blocksView) {
            degraded = true
            stats = stats.copy(blocksViewCount = stats.blocksViewCount + 1)
        }
        blocksView = nextBlocks
    }

    private fun onReset(): PeristyleState {
        count = COUNT_MIN
        slenderness = 1f
        countKnown = false
        blocksView = false
        rhythm = 0f
        rawCount = null
        rawSlim = null
        degraded = false
        stage = ReadingperistyleStage.Empty
        reason = null
        lastMark = ReadingperistyleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingperistyleStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ReadingperistyleStage.Empty
            degraded -> ReadingperistyleStage.Degraded
            else -> ReadingperistyleStage.Ready
        }
    }

    private fun reject(): PeristyleState {
        lastMark = ReadingperistyleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingperistyleStage.Failed
        lastMark = ReadingperistyleMark.INVALID
    }

    private fun publish(): PeristyleState {
        state = PeristyleState(
            spec = PeristyleSpec(columnCount = count, columnSlenderness = slenderness),
            rhythm = rhythm,
            blocksView = blocksView,
        )
        return state
    }
}
