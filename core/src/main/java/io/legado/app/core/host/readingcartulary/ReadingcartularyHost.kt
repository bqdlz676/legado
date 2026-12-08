package io.legado.app.core.host.readingcartulary

import kotlin.math.min

/**
 * 阅读档案室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，卷宗 / 索引钳制、
 * 调阅效率折算与失序判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① charterCount 钳到 [10, 5000]，越界计 clamped。
 * - ② indexDepth 钳到 [1, 6]，越界计 clamped。
 * - ③ retrieval = min(1, 卷宗/5000×0.4 + 索引深/6.0×0.6)，钳到 [0, 1]。
 * - ④ indexDepth ≤ 1 且 charterCount > 1000 时 disordered=true，计 disordered。
 * - ⑤ 同卷宗同索引幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / disordered）/ Empty（未设卷宗）/ Failed。
 */
class ReadingcartularyHost {

    private companion object {
        /** 卷宗数下限（判据①）。 */
        const val CHARTER_MIN = 10

        /** 卷宗数上限（判据①）。 */
        const val CHARTER_MAX = 5000

        /** 索引深下限（判据②）。 */
        const val DEPTH_MIN = 1

        /** 索引深上限（判据②）。 */
        const val DEPTH_MAX = 6

        /** 卷宗折算分母：满效率对应卷宗 5000（判据③）。 */
        const val CHARTER_BASE = 5000f

        /** 索引折算分母：满效率对应索引深 6（判据③）。 */
        const val DEPTH_BASE = 6.0f

        /** 卷宗权重（判据③）。 */
        const val CHARTER_WEIGHT = 0.4f

        /** 索引权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 调阅效率归一上限（判据③）。 */
        const val RETRIEVAL_MAX = 1f

        /** 失序阈值：索引深 ≤ 该值且卷宗超过该数判失序（判据④）。 */
        const val DISORDER_DEPTH = 1

        /** 失序卷宗阈值：严格大于该数判失序（判据④）。 */
        const val DISORDER_CHARTERS = 1000
    }

    /** 当前档案室快照（不可变，外部只读）。 */
    var state: CartularyState = CartularyState(
        spec = CartularySpec(charterCount = 0, indexDepth = 0),
        retrieval = 0f,
        disordered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcartularyStage = ReadingcartularyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcartularyMark = ReadingcartularyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcartularyStats = ReadingcartularyStats.Empty
        private set

    /** 当前卷宗数（已钳制）。 */
    private var charterCount: Int = 0

    /** 当前索引深（已钳制）。 */
    private var indexDepth: Int = 0

    /** 是否已设卷宗数（判据⑥ Empty 口径）。 */
    private var charterKnown: Boolean = false

    /** 当前失序标记（快照回读）。 */
    private var disordered: Boolean = false

    /** 上一帧失序标志：合取派生标记只在 false→true 跃迁时计一次，用于边沿触发。 */
    private var wasDisordered: Boolean = false

    /** 当前调阅效率（快照回读）。 */
    private var retrieval: Float = 0f

    /** 上一条原始卷宗数；用于判据⑤幂等比对。 */
    private var rawCharters: Int? = null

    /** 上一条原始索引深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / disordered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcartularyEvent): CartularyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcartularyEvent.SetCharters -> onSetCharters(event.n)
            is ReadingcartularyEvent.SetIndexDepth -> onSetIndexDepth(event.d)
            ReadingcartularyEvent.Reset -> onReset()
        }
    }

    private fun onSetCharters(n: Int): CartularyState {
        if (stage == ReadingcartularyStage.Failed) {
            return reject()
        }
        charterKnown = true

        // 判据⑤：连续同卷宗同索引幂等，早退不改状态，避免重复累加失序 / 钳制计数。
        val idempotent = rawCharters != null && rawCharters == n && rawDepth != null && rawDepth == indexDepth
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcartularyMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CHARTER_MIN || n > CHARTER_MAX
        charterCount = n.coerceIn(CHARTER_MIN, CHARTER_MAX)
        rawCharters = n
        rawDepth = indexDepth

        recomputeRetrieval()
        disordered = indexDepth <= DISORDER_DEPTH && charterCount > DISORDER_CHARTERS
        commitDisorderedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcartularyMark.CLAMPED
            }
            disordered -> lastMark = ReadingcartularyMark.DISORDERED
            else -> lastMark = ReadingcartularyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIndexDepth(d: Int): CartularyState {
        if (stage == ReadingcartularyStage.Failed) {
            return reject()
        }
        // 判据⑥：未设卷宗数时索引上报被拒，快照保持 Empty。
        if (!charterKnown) {
            return reject()
        }

        // 判据⑤：连续同索引同卷宗幂等，早退不改状态。
        val idempotent = rawCharters != null && rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcartularyMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        indexDepth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeRetrieval()
        disordered = indexDepth <= DISORDER_DEPTH && charterCount > DISORDER_CHARTERS
        commitDisorderedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcartularyMark.CLAMPED
            }
            disordered -> lastMark = ReadingcartularyMark.DISORDERED
            else -> lastMark = ReadingcartularyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CartularyState {
        charterCount = 0
        indexDepth = 0
        charterKnown = false
        disordered = false
        wasDisordered = false
        retrieval = 0f
        rawCharters = null
        rawDepth = null
        degraded = false
        stage = ReadingcartularyStage.Empty
        reason = null
        lastMark = ReadingcartularyMark.PLAIN
        return publish()
    }

    /**
     * 失序由索引深与卷宗数合取派生，不归任一 setter：只在 false→true 跃迁时计一次，
     * 两入口共用本段，避免同一失序态被第二个字段事件重复累计。
     */
    private fun commitDisorderedTransition() {
        val became = disordered && !wasDisordered
        if (became) {
            degraded = true
            stats = stats.copy(disorderedCount = stats.disorderedCount + 1)
        }
        wasDisordered = disordered
    }

    /** 判据③：效率 = min(1, 卷宗/5000×0.4 + 索引深/6.0×0.6)，再钳到 [0, 1]。 */
    private fun recomputeRetrieval() {
        val charterPart = charterCount.toFloat() / CHARTER_BASE * CHARTER_WEIGHT
        val depthPart = indexDepth.toFloat() / DEPTH_BASE * DEPTH_WEIGHT
        val raw = charterPart + depthPart
        retrieval = min(RETRIEVAL_MAX, raw.coerceIn(0f, RETRIEVAL_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingcartularyStage.Failed) {
            return
        }
        stage = when {
            !charterKnown -> ReadingcartularyStage.Empty
            degraded -> ReadingcartularyStage.Degraded
            else -> ReadingcartularyStage.Ready
        }
    }

    private fun reject(): CartularyState {
        lastMark = ReadingcartularyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 契约对称保留：Int 入参公开事件路径无非法有限值触发点，Failed 分支留待后续扩展。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcartularyStage.Failed
        lastMark = ReadingcartularyMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CartularyState {
        state = CartularyState(
            spec = CartularySpec(charterCount = charterCount, indexDepth = indexDepth),
            retrieval = retrieval,
            disordered = disordered,
        )
        return state
    }
}
