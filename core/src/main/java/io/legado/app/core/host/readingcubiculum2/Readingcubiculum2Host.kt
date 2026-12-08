package io.legado.app.core.host.readingcubiculum2

import kotlin.math.min

/**
 * 阅览室卧读间状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，入住 / 离开封顶落地、
 * 暗度折算与满员判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cotCount ∈ [1, 20]，规格构造时校验。
 * - ② lampWarmth ∈ [0, 1]，调光事件越界钳回区间并计 clamped。
 * - ③ sleepers ∈ [0, cotCount]：Occupy +1 封顶，Leave -1 落地 0。
 * - ④ sleepers >= cotCount 判 Full。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Vacant / Resting / Full / Closed 四态穷尽。
 */
class Readingcubiculum2Host(initial: CubiculumSpec) {

    private companion object {
        /** 灯光暖度下限（判据②）。 */
        const val WARMTH_MIN = 0f

        /** 灯光暖度上限（判据②）。 */
        const val WARMTH_MAX = 1f

        /** 灯光暖度项权重（暗度折算）。 */
        const val WARMTH_WEIGHT = 0.7f

        /** 在卧人数项权重（暗度折算）。 */
        const val SLEEPER_WEIGHT = 0.02f

        /** 暗度上限。 */
        const val DIM_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: CubiculumSpec = initial

    /** 当前榻位数（只读口径来自种子）。 */
    private val cotCount: Int = seed.cotCount

    /** 当前灯光暖度（已钳制）。 */
    private var warmth: Float = seed.lampWarmth

    /** 当前在卧人数，∈ [0, cotCount]（判据③）。 */
    private var sleepers: Int = 0

    /** 当前暗度（快照回读）。 */
    private var dim: Float = derive(warmth, sleepers)

    /** 上一条原始灯光暖度；判据⑤幂等比对。 */
    private var rawWarmth: Float? = null

    /** 宿主显式状态：Vacant / Resting / Full / Closed。 */
    var stage: CubiculumStage = CubiculumStage.Vacant
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CubiculumMark = CubiculumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingcubiculum2Stats = Readingcubiculum2Stats.Empty
        private set

    /** 当前卧读间快照（不可变，外部只读）。 */
    val state: CubiculumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CubiculumEvent): CubiculumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            CubiculumEvent.Occupy -> onOccupy()
            CubiculumEvent.Leave -> onLeave()
            is CubiculumEvent.Dim -> onDim(event.l)
            CubiculumEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): CubiculumState = CubiculumState(
        spec = CubiculumSpec(cotCount = cotCount, lampWarmth = warmth),
        sleepers = sleepers,
        dim = dim,
        stage = stage,
    )

    private fun onOccupy(): CubiculumState {
        // 判据⑤：满员后再入住幂等，状态未改（判据③封顶）。
        if (sleepers >= cotCount) {
            stats = stats.bump("idempotentCount")
            lastMark = CubiculumMark.IDEMPOTENT
            return snapshot()
        }
        sleepers = (sleepers + 1).coerceAtMost(cotCount)
        recompute()
        refreshStageAfterOccupancy()
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onLeave(): CubiculumState {
        // 判据⑤：空房后再离开幂等，状态未改（判据③落地 0）。
        if (sleepers <= 0) {
            stats = stats.bump("idempotentCount")
            lastMark = CubiculumMark.IDEMPOTENT
            return snapshot()
        }
        sleepers = (sleepers - 1).coerceAtLeast(0)
        recompute()
        refreshStageAfterOccupancy()
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onDim(l: Float): CubiculumState {
        if (!l.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同暖度幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawWarmth != null && rawWarmth == l
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CubiculumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = l < WARMTH_MIN || l > WARMTH_MAX
        warmth = l.coerceIn(WARMTH_MIN, WARMTH_MAX)
        rawWarmth = l
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CubiculumMark.CLAMPED
        } else {
            lastMark = CubiculumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): CubiculumState {
        warmth = seed.lampWarmth
        sleepers = 0
        dim = derive(warmth, sleepers)
        rawWarmth = null
        stage = CubiculumStage.Closed
        lastMark = CubiculumMark.PLAIN
        return snapshot()
    }

    /** 暗度 = min(1, warmth×0.7 + sleepers×0.02)；派生量只走本处。 */
    private fun recompute() {
        dim = derive(warmth, sleepers)
    }

    /** 判据④：满员入 Full，有人留 Resting，空房回 Vacant。 */
    private fun refreshStageAfterOccupancy() {
        when {
            sleepers >= cotCount -> {
                stage = CubiculumStage.Full
                lastMark = CubiculumMark.FULL
                stats = stats.bump("fullCount")
            }
            sleepers > 0 -> stage = CubiculumStage.Resting
            else -> stage = CubiculumStage.Vacant
        }
    }

    private fun invalid(): CubiculumState {
        // 非有限输入进 INVALID 收口，不计 success / rejected。
        lastMark = CubiculumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun derive(warmth: Float, sleepers: Int): Float =
        min(DIM_MAX, warmth * WARMTH_WEIGHT + sleepers * SLEEPER_WEIGHT)
}
