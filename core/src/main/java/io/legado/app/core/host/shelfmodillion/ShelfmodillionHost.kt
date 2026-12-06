package io.legado.app.core.host.shelfmodillion

import kotlin.math.min

/**
 * 书架托檐石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托石钳制、
 * 阴影层次折算与断裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bracketCount 钳到 [1, 12]，越界计 clamped。
 * - ② corbelOutMm 钳到 [20, 160]，越界计 clamped。
 * - ③ shadeDepth = min(1, 托石数/12×0.5 + 挑出/160×0.5)，钳到 [0, 1]。
 * - ④ corbelOutMm > 130 时 cracked=true，计 cracked。
 * - ⑤ 同托石同挑出幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cracked）/ Empty（未设托石）/ Failed。
 */
class ShelfmodillionHost {

    private companion object {
        /** 托石数下限（判据①）。 */
        const val BRACKET_MIN = 1

        /** 托石数上限（判据①）。 */
        const val BRACKET_MAX = 12

        /** 挑出量下限（判据②）。 */
        const val OUT_MIN = 20f

        /** 挑出量上限（判据②）。 */
        const val OUT_MAX = 160f

        /** 托石折算分母：满阴影层次对应 12 托石（判据③）。 */
        const val BRACKET_BASE = 12f

        /** 挑出折算分母：满阴影层次对应挑出 160mm（判据③）。 */
        const val OUT_BASE = 160f

        /** 托石权重（判据③）。 */
        const val BRACKET_WEIGHT = 0.5f

        /** 挑出权重（判据③）。 */
        const val OUT_WEIGHT = 0.5f

        /** 阴影层次归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 断裂阈值：挑出严格大于该值判断裂（判据④）。 */
        const val CRACK_THRESHOLD = 130f
    }

    /** 当前托檐石快照（不可变，外部只读）。 */
    var state: ModillionState = ModillionState(
        spec = ModillionSpec(bracketCount = 0, corbelOutMm = 0f),
        shadeDepth = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmodillionStage = ShelfmodillionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmodillionMark = ShelfmodillionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmodillionStats = ShelfmodillionStats.Empty
        private set

    /** 当前托石数（已钳制）。 */
    private var bracketCount: Int = 0

    /** 当前挑出量（已钳制）。 */
    private var outMm: Float = 0f

    /** 是否已设托石数（判据⑥ Empty 口径）。 */
    private var bracketsKnown: Boolean = false

    /** 当前断裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 当前阴影层次（快照回读）。 */
    private var shadeDepth: Float = 0f

    /** 上一条原始托石数；用于判据⑤幂等比对。 */
    private var rawBrackets: Int? = null

    /** 上一条原始挑出量；用于判据⑤幂等比对。 */
    private var rawOut: Float? = null

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmodillionEvent): ModillionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmodillionEvent.SetBrackets -> onSetBrackets(event.n)
            is ShelfmodillionEvent.SetOut -> onSetOut(event.o)
            ShelfmodillionEvent.Reset -> onReset()
        }
    }

    private fun onSetBrackets(n: Int): ModillionState {
        if (stage == ShelfmodillionStage.Failed) {
            return reject()
        }
        bracketsKnown = true

        // 判据⑤：连续同托石同挑出幂等，早退不改状态，避免重复累加断裂 / 钳制计数。
        val idempotent = rawBrackets != null && rawBrackets == n && rawOut != null && rawOut == outMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmodillionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BRACKET_MIN || n > BRACKET_MAX
        bracketCount = n.coerceIn(BRACKET_MIN, BRACKET_MAX)
        rawBrackets = n
        rawOut = outMm

        recomputeDepth()
        cracked = outMm > CRACK_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmodillionMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelfmodillionMark.CRACKED
            }
            else -> lastMark = ShelfmodillionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOut(o: Float): ModillionState {
        if (stage == ShelfmodillionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设托石数时挑出上报被拒，快照保持 Empty。
        if (!bracketsKnown) {
            return reject()
        }
        if (o.isNaN() || o.isInfinite()) {
            fail("挑出量非有限值：$o")
            return state
        }

        // 判据⑤：连续同挑出同托石幂等，早退不改状态。
        val idempotent = rawBrackets != null && rawOut != null && rawOut == o
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmodillionMark.IDEMPOTENT
            return publish()
        }

        val clamped = o < OUT_MIN || o > OUT_MAX
        outMm = o.coerceIn(OUT_MIN, OUT_MAX)
        rawOut = o

        recomputeDepth()
        cracked = outMm > CRACK_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmodillionMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelfmodillionMark.CRACKED
            }
            else -> lastMark = ShelfmodillionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ModillionState {
        bracketCount = 0
        outMm = 0f
        bracketsKnown = false
        cracked = false
        shadeDepth = 0f
        rawBrackets = null
        rawOut = null
        degraded = false
        stage = ShelfmodillionStage.Empty
        reason = null
        lastMark = ShelfmodillionMark.PLAIN
        return publish()
    }

    /** 判据③：阴影层次 = min(1, 托石数/12×0.5 + 挑出/160×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val bracketRatio = bracketCount.toFloat() / BRACKET_BASE
        val outRatio = outMm / OUT_BASE
        val raw = bracketRatio * BRACKET_WEIGHT + outRatio * OUT_WEIGHT
        shadeDepth = min(DEPTH_MAX, raw.coerceIn(0f, DEPTH_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfmodillionStage.Failed) {
            return
        }
        stage = when {
            !bracketsKnown -> ShelfmodillionStage.Empty
            degraded -> ShelfmodillionStage.Degraded
            else -> ShelfmodillionStage.Ready
        }
    }

    private fun reject(): ModillionState {
        lastMark = ShelfmodillionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfmodillionStage.Failed
        lastMark = ShelfmodillionMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ModillionState {
        state = ModillionState(
            spec = ModillionSpec(bracketCount = bracketCount, corbelOutMm = outMm),
            shadeDepth = shadeDepth,
            cracked = cracked,
        )
        return state
    }
}
