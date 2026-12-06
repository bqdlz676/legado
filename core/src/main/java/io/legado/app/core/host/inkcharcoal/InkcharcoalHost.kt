package io.legado.app.core.host.inkcharcoal

import io.legado.app.core.host.inkcharcoal.CharcoalSpec
import io.legado.app.core.host.inkcharcoal.CharcoalState
import io.legado.app.core.host.inkcharcoal.InkcharcoalEvent
import io.legado.app.core.host.inkcharcoal.InkcharcoalMark
import io.legado.app.core.host.inkcharcoal.InkcharcoalStage
import io.legado.app.core.host.inkcharcoal.InkcharcoalStats
import kotlin.math.min

/**
 * 墨炭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炭块数 / 墨黑度钳制、
 * 沉厚度折算与焦死判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① carbonBlockCount 钳到 [1, 20]，越界计 clamped。
 * - ② inkBlackness 钳到 [0, 1]，越界计 clamped。
 * - ③ density = min(1, carbonBlockCount/20 × 0.5 + inkBlackness × 0.5)，钳到 [0, 1]。
 * - ④ inkBlackness > 0.95 时 scorched=true，计 scorched。
 * - ⑤ 同块同黑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / scorched）/ Empty（未设炭块）/ Failed。
 */
class InkcharcoalHost {

    private companion object {
        /** 炭块数下限（判据①）。 */
        const val BLOCK_MIN = 1

        /** 炭块数上限（判据①）。 */
        const val BLOCK_MAX = 20

        /** 黑度下限（判据②）。 */
        const val BLACK_MIN = 0f

        /** 黑度上限（判据②）。 */
        const val BLACK_MAX = 1f

        /** 块数折算基准：20 块时块项为 1（判据③）。 */
        const val BLOCK_BASE = 20

        /** 块数项权重（判据③）。 */
        const val BLOCK_WEIGHT = 0.5f

        /** 黑度项权重（判据③）。 */
        const val BLACK_WEIGHT = 0.5f

        /** 沉厚度下限（判据③）。 */
        const val DENSITY_MIN = 0f

        /** 沉厚度上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 焦死闸门：黑度严格大于 0.95 才判焦死（判据④）。 */
        const val SCORCH_GATE = 0.95f
    }

    /** 当前墨炭快照（不可变，外部只读）。 */
    var state: CharcoalState = CharcoalState(
        spec = CharcoalSpec(carbonBlockCount = BLOCK_MIN, inkBlackness = BLACK_MIN),
        density = 0f,
        scorched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcharcoalStage = InkcharcoalStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcharcoalMark = InkcharcoalMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcharcoalStats = InkcharcoalStats.Empty
        private set

    /** 当前炭块数（已钳制）。 */
    private var blocks: Int = BLOCK_MIN

    /** 当前墨黑度（已钳制）。 */
    private var blackness: Float = BLACK_MIN

    /** 是否已设炭块（判据⑥ Empty 口径）。 */
    private var blocksKnown: Boolean = false

    /** 是否已设黑度；未设前不触发焦死标记，避免空数据误报。 */
    private var blackKnown: Boolean = false

    /** 当前焦死标记（快照回读）。 */
    private var scorched: Boolean = false

    /** 当前沉厚度（快照回读）。 */
    private var density: Float = 0f

    /** 上一条原始块数；用于判据⑤幂等比对。 */
    private var rawBlocks: Int? = null

    /** 上一条原始黑度；用于判据⑤幂等比对。 */
    private var rawBlackness: Float? = null

    /** 降级置位：发生过 clamped / scorched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcharcoalEvent): CharcoalState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcharcoalEvent.SetBlocks -> onSetBlocks(event.n)
            is InkcharcoalEvent.SetBlackness -> onSetBlackness(event.b)
            InkcharcoalEvent.Reset -> onReset()
        }
    }

    private fun onSetBlocks(n: Int): CharcoalState {
        if (stage == InkcharcoalStage.Failed) {
            return reject()
        }
        blocksKnown = true

        // 判据⑤：连续同块同黑幂等，早退不改状态，避免重复累加焦死 / 钳制计数。
        val idempotent = rawBlocks != null && rawBlocks == n && rawBlackness != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcharcoalMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BLOCK_MIN || n > BLOCK_MAX
        blocks = n.coerceIn(BLOCK_MIN, BLOCK_MAX)
        rawBlocks = n

        recomputeDensity()
        // 焦死由黑度闸门共同判定：块数事件只回读快照标记，不重复累计焦死计数，避免同态双计。
        scorched = blackKnown && blackness > SCORCH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkcharcoalMark.CLAMPED
        } else {
            lastMark = InkcharcoalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBlackness(b: Float): CharcoalState {
        if (stage == InkcharcoalStage.Failed) {
            return reject()
        }
        // 判据⑥：未设炭块时黑度上报被拒，快照保持 Empty。
        if (!blocksKnown) {
            return reject()
        }
        if (b.isNaN() || b.isInfinite()) {
            fail("墨黑度非有限值：$b")
            return state
        }
        blackKnown = true

        // 判据⑤：连续同黑同块幂等，早退不改状态。
        val idempotent = rawBlocks != null && rawBlackness != null && rawBlackness == b
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcharcoalMark.IDEMPOTENT
            return publish()
        }

        val clamped = b < BLACK_MIN || b > BLACK_MAX
        blackness = b.coerceIn(BLACK_MIN, BLACK_MAX)
        rawBlackness = b

        recomputeDensity()
        scorched = blackness > SCORCH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcharcoalMark.CLAMPED
            }
            scorched -> {
                degraded = true
                stats = stats.copy(scorchedCount = stats.scorchedCount + 1)
                lastMark = InkcharcoalMark.SCORCHED
            }
            else -> lastMark = InkcharcoalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉厚度 = min(1, 块/20×0.5 + 黑度×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDensity() {
        val blockPart = blocks.toFloat() / BLOCK_BASE * BLOCK_WEIGHT
        val blackPart = blackness * BLACK_WEIGHT
        val rawDensity = blockPart + blackPart
        density = min(DENSITY_MAX, rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX))
    }

    private fun onReset(): CharcoalState {
        blocks = BLOCK_MIN
        blackness = BLACK_MIN
        blocksKnown = false
        blackKnown = false
        scorched = false
        density = 0f
        rawBlocks = null
        rawBlackness = null
        degraded = false
        stage = InkcharcoalStage.Empty
        reason = null
        lastMark = InkcharcoalMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcharcoalStage.Failed) {
            return
        }
        stage = when {
            !blocksKnown -> InkcharcoalStage.Empty
            degraded -> InkcharcoalStage.Degraded
            else -> InkcharcoalStage.Ready
        }
    }

    private fun reject(): CharcoalState {
        lastMark = InkcharcoalMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkcharcoalStage.Failed
        lastMark = InkcharcoalMark.INVALID
    }

    private fun publish(): CharcoalState {
        state = CharcoalState(
            spec = CharcoalSpec(carbonBlockCount = blocks, inkBlackness = blackness),
            density = density,
            scorched = scorched,
        )
        return state
    }
}
