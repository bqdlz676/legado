package io.legado.app.core.host.readingpronaos

import kotlin.math.min

/**
 * 前殿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门数 / 进深钳制、
 * 通行力折算与拥堵判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① doorways 钳到 [1, 12]，越界计 clamped。
 * - ② forecourtDepthM 钳到 [1, 20]，越界计 clamped。
 * - ③ throughput = min(1, 门数/12×0.55 + 进深/20×0.45)，钳到 [0, 1]。
 * - ④ doorways < 2 时 congested=true，计 congested。
 * - ⑤ 同门同进深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / congested）/ Empty（未设门数）/ Failed。
 */
class ReadingpronaosHost {

    private companion object {
        /** 门数下限（判据①）。 */
        const val DOORS_MIN = 1

        /** 门数上限（判据①）。 */
        const val DOORS_MAX = 12

        /** 门数折算基准：12 门时门数项为 1（判据③）。 */
        const val DOORS_BASE = 12f

        /** 进深下限（米，判据②）。 */
        const val DEPTH_MIN = 1f

        /** 进深上限（米，判据②）。 */
        const val DEPTH_MAX = 20f

        /** 进深折算基准：20m 时进深项为 1（判据③）。 */
        const val DEPTH_BASE = 20f

        /** 门数项权重（判据③）。 */
        const val DOORS_WEIGHT = 0.55f

        /** 进深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.45f

        /** 通行力下限（判据③）。 */
        const val THROUGHPUT_MIN = 0f

        /** 通行力上限（判据③）。 */
        const val THROUGHPUT_MAX = 1f

        /** 拥堵闸门：门数严格小于 2 才计入（判据④）。 */
        const val CONGEST_GATE = 2
    }

    /** 当前前殿快照（不可变，外部只读）。 */
    var state: PronaosState = PronaosState(
        spec = PronaosSpec(doorways = DOORS_MIN, forecourtDepthM = DEPTH_MIN),
        throughput = 0f,
        congested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PronaosStage = PronaosStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PronaosMark = PronaosMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpronaosStats = ReadingpronaosStats.Empty
        private set

    /** 当前门数（已钳制）。 */
    private var doors: Int = DOORS_MIN

    /** 当前进深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设门数（判据⑥ Empty 口径）。 */
    private var doorsKnown: Boolean = false

    /** 是否已设进深；未设前不触发拥堵标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前拥堵标记（快照回读）。 */
    private var congested: Boolean = false

    /** 当前通行力（快照回读）。 */
    private var throughput: Float = 0f

    /** 上一条原始门数；用于判据⑤幂等比对。 */
    private var rawDoors: Int? = null

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / congested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PronaosEvent): PronaosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PronaosEvent.SetDoors -> onSetDoors(event.n)
            is PronaosEvent.SetDepth -> onSetDepth(event.v)
            PronaosEvent.Reset -> onReset()
        }
    }

    private fun onSetDoors(n: Int): PronaosState {
        if (stage == PronaosStage.Failed) {
            return reject()
        }
        doorsKnown = true

        // 判据⑤：连续同门同进深幂等；守卫按本维 raw 入参 + 另一维已设判定，
        // 幂等不抢先于钳制 / 拥堵判定，IDEMPOTENT 不顶掉 CLAMPED / CONGESTED。
        val idempotent = rawDoors != null && rawDoors == n && rawDepth != null

        val clamped = n < DOORS_MIN || n > DOORS_MAX
        doors = n.coerceIn(DOORS_MIN, DOORS_MAX)
        rawDoors = n

        recomputeThroughput()
        val wasCongested = congested
        val congestedNow = doors < CONGEST_GATE
        congested = congestedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = PronaosMark.CLAMPED
            }
            congestedNow -> {
                degraded = true
                if (!wasCongested) {
                    stats = stats.copy(congestedCount = stats.congestedCount + 1)
                }
                lastMark = PronaosMark.CONGESTED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = PronaosMark.IDEMPOTENT
            }
            else -> lastMark = PronaosMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): PronaosState {
        if (stage == PronaosStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("前庭进深非有限值：$v")
            return state
        }
        // 判据⑥：未设门数时进深上报被拒，快照保持 Empty。
        if (!doorsKnown) {
            return reject()
        }
        depthKnown = true

        // 判据⑤：连续同进深同门幂等；守卫按本维 raw 入参 + 另一维已设判定。
        val idempotent = rawDoors != null && rawDepth != null && rawDepth == v

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeThroughput()
        // 拥堵由门数闸门判定：进深事件只回读快照标记，不重复累计拥堵计数，避免同态双计。
        congested = doorsKnown && doors < CONGEST_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = PronaosMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = PronaosMark.IDEMPOTENT
            }
            else -> lastMark = PronaosMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：通行力 = min(1, 门数/12×0.55 + 进深/20×0.45)，再钳到 [0, 1]。 */
    private fun recomputeThroughput() {
        val doorsPart = doors.toFloat() / DOORS_BASE * DOORS_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawThroughput = doorsPart + depthPart
        throughput = min(THROUGHPUT_MAX, rawThroughput.coerceIn(THROUGHPUT_MIN, THROUGHPUT_MAX))
    }

    private fun onReset(): PronaosState {
        doors = DOORS_MIN
        depth = DEPTH_MIN
        doorsKnown = false
        depthKnown = false
        congested = false
        throughput = 0f
        rawDoors = null
        rawDepth = null
        degraded = false
        stage = PronaosStage.Empty
        reason = null
        lastMark = PronaosMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == PronaosStage.Failed) {
            return
        }
        stage = when {
            !doorsKnown -> PronaosStage.Empty
            degraded -> PronaosStage.Degraded
            else -> PronaosStage.Ready
        }
    }

    private fun reject(): PronaosState {
        lastMark = PronaosMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = PronaosStage.Failed
        lastMark = PronaosMark.INVALID
    }

    private fun publish(): PronaosState {
        state = PronaosState(
            spec = PronaosSpec(doorways = doors, forecourtDepthM = depth),
            throughput = throughput,
            congested = congested,
        )
        return state
    }
}
