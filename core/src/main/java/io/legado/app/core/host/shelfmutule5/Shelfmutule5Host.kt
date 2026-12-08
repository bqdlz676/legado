package io.legado.app.core.host.shelfmutule5

import io.legado.app.core.host.shelfmutule5.Mutule5Spec
import io.legado.app.core.host.shelfmutule5.Mutule5State
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Event
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Mark
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Stage
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Stats

/**
 * 檐底托块状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托深 / 钉数钳制与
 * 拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① blockMm 钳到 [20, 140]，越界计 clamped。
 * - ② guttae 钳到 [3, 18]，越界计 clamped。
 * - ③ relief = min(1, 托深/140×0.5 + 钉数/18×0.5)，再钳到 [0,1]。
 * - ④ guttae > 15 时 crowded=true，计 crowded（15 不判）。
 * - ⑤ 同托深同钉数重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / crowded）/ Empty（未设托深）/ Failed。
 */
class Shelfmutule5Host {

    private companion object {
        /** 托深下限（判据①）。 */
        const val BLOCK_MIN = 20

        /** 托深上限（判据①）。 */
        const val BLOCK_MAX = 140

        /** 托深归一基准：140mm 时托深项为 1（判据③）。 */
        const val BLOCK_BASE = 140f

        /** 托深项权重（判据③）。 */
        const val BLOCK_WEIGHT = 0.5f

        /** 钉数下限（判据②）。 */
        const val GUTTAE_MIN = 3

        /** 钉数上限（判据②）。 */
        const val GUTTAE_MAX = 18

        /** 钉数归一基准：18 钉时钉数项为 1（判据③）。 */
        const val GUTTAE_BASE = 18f

        /** 钉数项权重（判据③）。 */
        const val GUTTAE_WEIGHT = 0.5f

        /** 拥挤闸门：钉数严格大于此值判 crowded（判据④）。 */
        const val CROWDED_ABOVE = 15

        /** 浮雕感下限（判据③）。 */
        const val RELIEF_MIN = 0f

        /** 浮雕感上限（判据③）。 */
        const val RELIEF_MAX = 1f
    }

    /** 当前托块快照（不可变，外部只读）；未设托深时规格为零值。 */
    var state: Mutule5State = Mutule5State(
        spec = Mutule5Spec(blockMm = BLOCK_MIN, guttae = GUTTAE_MIN),
        relief = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfmutule5Stage = Shelfmutule5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfmutule5Mark = Shelfmutule5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfmutule5Stats = Shelfmutule5Stats.Empty
        private set

    /** 当前托深（已钳制）。 */
    private var block: Int = BLOCK_MIN

    /** 当前钉数（已钳制）。 */
    private var guttae: Int = GUTTAE_MIN

    /** 是否已设托深（判据⑥ Empty 口径）。 */
    private var blockKnown: Boolean = false

    /** 是否已设钉数；未设前不触发拥挤回读，避免空数据误报。 */
    private var guttaeKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var crowded: Boolean = false

    /** 当前浮雕感（快照回读）。 */
    private var relief: Float = 0f

    /** 上一条原始托深；用于判据⑤幂等比对。 */
    private var rawBlock: Int? = null

    /** 上一条原始钉数；用于判据⑤幂等比对。 */
    private var rawGuttae: Int? = null

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfmutule5Event): Mutule5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfmutule5Event.SetBlock -> onSetBlock(event.mm)
            is Shelfmutule5Event.SetGuttae -> onSetGuttae(event.n)
            Shelfmutule5Event.Reset -> onReset()
        }
    }

    private fun onSetBlock(n: Int): Mutule5State {
        if (stage == Shelfmutule5Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且托深未变才幂等，早退不改状态，避免重复累加钳制 / 拥挤计数。
        val idempotent = rawBlock != null && rawBlock == n && guttaeKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfmutule5Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BLOCK_MIN || n > BLOCK_MAX
        block = n.coerceIn(BLOCK_MIN, BLOCK_MAX)
        rawBlock = n
        blockKnown = true

        recomputeRelief()
        // 判据④：次维钉数未上报时不据默认零值判拥挤；齐套后按 false→true 跃迁落账一次。
        val wasCrowded = crowded
        val crowdedNow = guttaeKnown && guttae > CROWDED_ABOVE
        crowded = crowdedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfmutule5Mark.CLAMPED
            }
            crowdedNow -> {
                degraded = true
                if (!wasCrowded) {
                    stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                }
                lastMark = Shelfmutule5Mark.CROWDED
            }
            else -> lastMark = Shelfmutule5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGuttae(n: Int): Mutule5State {
        if (stage == Shelfmutule5Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设托深时钉数上报被拒，快照保持 Empty（钉数先于托深判 rejected）。
        if (!blockKnown) {
            return reject()
        }

        val idempotent = rawBlock != null && rawGuttae != null && rawGuttae == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfmutule5Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < GUTTAE_MIN || n > GUTTAE_MAX
        guttae = n.coerceIn(GUTTAE_MIN, GUTTAE_MAX)
        rawGuttae = n
        guttaeKnown = true

        recomputeRelief()
        val wasCrowded = crowded
        val crowdedNow = guttae > CROWDED_ABOVE
        crowded = crowdedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfmutule5Mark.CLAMPED
            }
            crowdedNow -> {
                degraded = true
                if (!wasCrowded) {
                    stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                }
                lastMark = Shelfmutule5Mark.CROWDED
            }
            else -> lastMark = Shelfmutule5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：浮雕感 = min(1, 托深/140×0.5 + 钉数/18×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRelief() {
        val blockPart = block.toFloat() / BLOCK_BASE * BLOCK_WEIGHT
        val guttaePart = guttae.toFloat() / GUTTAE_BASE * GUTTAE_WEIGHT
        val rawRelief = blockPart + guttaePart
        relief = minOf(RELIEF_MAX, rawRelief.coerceIn(RELIEF_MIN, RELIEF_MAX))
    }

    private fun onReset(): Mutule5State {
        block = BLOCK_MIN
        guttae = GUTTAE_MIN
        blockKnown = false
        guttaeKnown = false
        crowded = false
        relief = 0f
        rawBlock = null
        rawGuttae = null
        degraded = false
        stage = Shelfmutule5Stage.Empty
        reason = null
        lastMark = Shelfmutule5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfmutule5Stage.Failed) {
            return
        }
        stage = when {
            !blockKnown -> Shelfmutule5Stage.Empty
            degraded -> Shelfmutule5Stage.Degraded
            else -> Shelfmutule5Stage.Ready
        }
    }

    private fun reject(): Mutule5State {
        lastMark = Shelfmutule5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Shelfmutule5Stage.Failed
        lastMark = Shelfmutule5Mark.INVALID
    }

    private fun publish(): Mutule5State {
        state = Mutule5State(
            spec = Mutule5Spec(blockMm = block, guttae = guttae),
            relief = relief,
            crowded = crowded,
        )
        return state
    }
}
