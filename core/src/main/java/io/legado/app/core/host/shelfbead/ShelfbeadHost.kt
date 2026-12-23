package io.legado.app.core.host.shelfbead

/**
 * 串珠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠距 / 珠数钳制、
 * 均匀度折算与均匀判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beadPitch ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ② beadSize ∈ [1, 12]，越界事件钳回区间并计 clamped。
 * - ③ evenly = min(1, beadPitch×0.66 + beads×0.03)，钳到 [0, 1]。
 * - ④ Thread 后 evenly 严格大于 0.62 判 Even。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Loose / Threaded / Even / Reset 四态穷尽。
 */
class ShelfbeadHost(initial: BeadSpec) {

    private companion object {
        /** 珠距下限（判据①）。 */
        const val PITCH_MIN = 0f

        /** 珠距上限（判据①）。 */
        const val PITCH_MAX = 1f

        /** 珠数下限（判据②）。 */
        const val SIZE_MIN = 1

        /** 珠数上限（判据②）。 */
        const val SIZE_MAX = 12

        /** 珠距项权重（判据③）。 */
        const val PITCH_WEIGHT = 0.66f

        /** 已串珠数项权重（判据③）。 */
        const val BEAD_WEIGHT = 0.03f

        /** 均匀度上限（判据③）。 */
        const val EVENLY_MAX = 1f

        /** 均匀闸门：均匀度严格大于 0.62 判 Even（判据④）。 */
        const val EVEN_GATE = 0.62f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: BeadSpec = initial

    /** 当前珠距（已钳制）。 */
    private var pitch: Float = seed.beadPitch

    /** 当前单串珠数上限（已钳制）。 */
    private var size: Int = seed.beadSize

    /** 当前已串珠数，∈ [0, size]（判据③）。 */
    private var beads: Int = 0

    /** 当前均匀度（快照回读）。 */
    private var evenly: Float = derive(pitch, beads)

    /** 上一条原始珠距；判据⑤幂等比对。 */
    private var rawPitch: Float? = null

    /** 上一条原始珠数；判据⑤幂等比对。 */
    private var rawSize: Int? = null

    /** 宿主显式状态：Loose / Threaded / Even / Reset。 */
    var stage: BeadStage = BeadStage.Loose
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BeadMark = BeadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbeadStats = ShelfbeadStats.Empty
        private set

    /** 当前串珠快照（不可变，外部只读）。 */
    val state: BeadState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BeadEvent): BeadState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is BeadEvent.SetPitch -> onSetPitch(event.p)
            is BeadEvent.SetSize -> onSetSize(event.n)
            BeadEvent.Thread -> onThread()
            BeadEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): BeadState = BeadState(
        spec = BeadSpec(beadPitch = pitch, beadSize = size),
        evenly = evenly,
        beads = beads,
        stage = stage,
    )

    private fun onSetPitch(p: Float): BeadState {
        if (!p.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同珠距幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawPitch != null && rawPitch == p
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = BeadMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = p < PITCH_MIN || p > PITCH_MAX
        pitch = p.coerceIn(PITCH_MIN, PITCH_MAX)
        rawPitch = p
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = BeadMark.CLAMPED
        } else {
            lastMark = BeadMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onSetSize(n: Int): BeadState {
        // 判据⑤：连续同珠数幂等，早退不改状态。
        val idempotent = rawSize != null && rawSize == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = BeadMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < SIZE_MIN || n > SIZE_MAX
        size = n.coerceIn(SIZE_MIN, SIZE_MAX)
        rawSize = n
        // 已串珠数不得越过新上限（判据③）。
        beads = beads.coerceAtMost(size)
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = BeadMark.CLAMPED
        } else {
            lastMark = BeadMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onThread(): BeadState {
        // 判据⑤：珠数已封顶再穿串幂等，状态未改。
        if (beads >= size) {
            stats = stats.bump("idempotentCount")
            lastMark = BeadMark.IDEMPOTENT
            return snapshot()
        }
        beads = (beads + 1).coerceAtMost(size)
        recompute()
        // 判据④：均匀度过闸入 Even，否则落 Threaded。
        if (evenly > EVEN_GATE) {
            stage = BeadStage.Even
            lastMark = BeadMark.EVEN
            stats = stats.bump("evenCount")
        } else {
            stage = BeadStage.Threaded
            lastMark = BeadMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): BeadState {
        pitch = seed.beadPitch
        size = seed.beadSize
        beads = 0
        evenly = derive(pitch, beads)
        rawPitch = null
        rawSize = null
        stage = BeadStage.Reset
        lastMark = BeadMark.PLAIN
        return snapshot()
    }

    /** 判据③：evenly = min(1, pitch×0.66 + beads×0.03)；派生量只走本处。 */
    private fun recompute() {
        evenly = derive(pitch, beads)
    }

    private fun invalid(): BeadState {
        // 非有限输入进 INVALID 收口，不计 success / rejected。
        lastMark = BeadMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun derive(pitch: Float, beads: Int): Float =
        minOf(EVENLY_MAX, pitch * PITCH_WEIGHT + beads * BEAD_WEIGHT)
}
