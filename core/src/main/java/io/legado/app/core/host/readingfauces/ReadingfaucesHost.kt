package io.legado.app.core.host.readingfauces

import io.legado.app.core.host.readingfauces.FaucesSpec
import io.legado.app.core.host.readingfauces.FaucesState
import io.legado.app.core.host.readingfauces.ReadingfaucesEvent
import io.legado.app.core.host.readingfauces.ReadingfaucesMark
import io.legado.app.core.host.readingfauces.ReadingfaucesStage
import io.legado.app.core.host.readingfauces.ReadingfaucesStats
import kotlin.math.min

/**
 * 门厅过道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深 / 侧龛数钳制、
 * 过渡指数折算与拥堵判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① passageDepthMm 钳到 [600, 6000]，越界计 clamped。
 * - ② sideNicheCount 钳到 [0, 6]，越界计 clamped。
 * - ③ transition = min(1, 进深/6000×0.6 + 侧龛/6×0.4)，钳到 [0, 1]。
 * - ④ sideNicheCount > 4 时 congested=true，计 congested。
 * - ⑤ 同进深同侧龛幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / congested）/ Empty（未设进深）/ Failed。
 *
 * 预留口径：本包两字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件再补有限值校验。
 */
class ReadingfaucesHost {

    private companion object {
        /** 进深下限（毫米，判据①）。 */
        const val DEPTH_MIN = 600

        /** 进深上限（毫米，判据①）。 */
        const val DEPTH_MAX = 6000

        /** 侧龛数下限（判据②）。 */
        const val NICHE_MIN = 0

        /** 侧龛数上限（判据②）。 */
        const val NICHE_MAX = 6

        /** 进深折算基准：6000mm 时进深项为 1（判据③）。 */
        const val DEPTH_BASE = 6000f

        /** 侧龛折算基准：6 龛时侧龛项为 1（判据③）。 */
        const val NICHE_BASE = 6f

        /** 进深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 侧龛项权重（判据③）。 */
        const val NICHE_WEIGHT = 0.4f

        /** 过渡指数下限（判据③）。 */
        const val TRANS_MIN = 0f

        /** 过渡指数上限（判据③）。 */
        const val TRANS_MAX = 1f

        /** 拥堵闸门：侧龛数严格大于 4 才计入（判据④）。 */
        const val CONGEST_GATE = 4
    }

    /** 当前过道快照（不可变，外部只读）。 */
    var state: FaucesState = FaucesState(
        spec = FaucesSpec(passageDepthMm = DEPTH_MIN, sideNicheCount = NICHE_MIN),
        transition = 0f,
        congested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingfaucesStage = ReadingfaucesStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingfaucesMark = ReadingfaucesMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingfaucesStats = ReadingfaucesStats.Empty
        private set

    /** 当前进深（已钳制）。 */
    private var depth: Int = DEPTH_MIN

    /** 当前侧龛数（已钳制）。 */
    private var niches: Int = NICHE_MIN

    /** 是否已设进深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设侧龛数；未显式设过前不按默认值判拥堵，避免占位值误触坏标记。 */
    private var nicheKnown: Boolean = false

    /** 当前拥堵标记（快照回读）。 */
    private var congested: Boolean = false

    /** 当前过渡指数（快照回读）。 */
    private var transition: Float = 0f

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 上一条原始侧龛数；用于判据⑤幂等比对。 */
    private var rawNiches: Int? = null

    /** 降级置位：发生过 clamped / congested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingfaucesEvent): FaucesState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingfaucesEvent.SetDepth -> onSetDepth(event.n)
            is ReadingfaucesEvent.SetNiches -> onSetNiches(event.n)
            ReadingfaucesEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(n: Int): FaucesState {
        if (stage == ReadingfaucesStage.Failed) {
            return reject()
        }
        depthKnown = true

        // 判据⑤：连续同进深同侧龛幂等，早退不改状态，避免重复累加拥堵 / 钳制计数。
        val idempotent = rawDepth != null && rawDepth == n && rawNiches != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingfaucesMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DEPTH_MIN || n > DEPTH_MAX
        depth = n.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = n

        recomputeTransition()
        congested = nicheKnown && niches > CONGEST_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingfaucesMark.CLAMPED
        } else {
            lastMark = ReadingfaucesMark.PLAIN
        }
        if (congested) {
            degraded = true
            stats = stats.copy(congestedCount = stats.congestedCount + 1)
            if (!clamped) {
                lastMark = ReadingfaucesMark.CONGESTED
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetNiches(n: Int): FaucesState {
        if (stage == ReadingfaucesStage.Failed) {
            return reject()
        }
        // 判据⑥：未设进深时侧龛上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }

        // 判据⑤：连续同侧龛同进深幂等，早退不改状态。
        val idempotent = rawDepth != null && rawNiches != null && rawNiches == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingfaucesMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < NICHE_MIN || n > NICHE_MAX
        niches = n.coerceIn(NICHE_MIN, NICHE_MAX)
        rawNiches = n
        nicheKnown = true

        recomputeTransition()
        congested = niches > CONGEST_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingfaucesMark.CLAMPED
            }
            congested -> {
                degraded = true
                stats = stats.copy(congestedCount = stats.congestedCount + 1)
                lastMark = ReadingfaucesMark.CONGESTED
            }
            else -> lastMark = ReadingfaucesMark.PLAIN
        }
        if (congested && clamped) {
            stats = stats.copy(congestedCount = stats.congestedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：transition = min(1, 进深/6000×0.6 + 侧龛/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeTransition() {
        val depthPart = depth.toFloat() / DEPTH_BASE * DEPTH_WEIGHT
        val nichePart = niches.toFloat() / NICHE_BASE * NICHE_WEIGHT
        val rawTransition = depthPart + nichePart
        transition = min(TRANS_MAX, rawTransition.coerceIn(TRANS_MIN, TRANS_MAX))
    }

    private fun onReset(): FaucesState {
        depth = DEPTH_MIN
        niches = NICHE_MIN
        depthKnown = false
        nicheKnown = false
        congested = false
        transition = 0f
        rawDepth = null
        rawNiches = null
        degraded = false
        stage = ReadingfaucesStage.Empty
        reason = null
        lastMark = ReadingfaucesMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingfaucesStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ReadingfaucesStage.Empty
            degraded -> ReadingfaucesStage.Degraded
            else -> ReadingfaucesStage.Ready
        }
    }

    private fun reject(): FaucesState {
        lastMark = ReadingfaucesMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 预留收口：当前 Int 事件不可达；保留给后续浮点 / 非法输入入口。 */
    @Suppress("unused")
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingfaucesStage.Failed
        lastMark = ReadingfaucesMark.INVALID
    }

    private fun publish(): FaucesState {
        state = FaucesState(
            spec = FaucesSpec(passageDepthMm = depth, sideNicheCount = niches),
            transition = transition,
            congested = congested,
        )
        return state
    }
}
