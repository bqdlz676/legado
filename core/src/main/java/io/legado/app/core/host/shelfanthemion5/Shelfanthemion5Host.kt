package io.legado.app.core.host.shelfanthemion5

import io.legado.app.core.host.shelfanthemion5.Anthemion5Spec
import io.legado.app.core.host.shelfanthemion5.Anthemion5State
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Event
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Mark
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Stage
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Stats

/**
 * 花叶饰（anthemion）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 瓣数 / 棱线钳制与蜡亮判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petals 钳到 [4, 18]，越界计 clamped。
 * - ② ridgeMm 钳到 [10, 90]，越界计 clamped。
 * - ③ bloom = min(1, 瓣数/18×0.55 + 棱线/90×0.45)，再钳到 [0,1]。
 * - ④ ridgeMm > 72mm 时 waxy=true，计 waxy（72 不判）。
 * - ⑤ 同瓣数 / 同棱线重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / waxy）/ Empty（未设瓣数）/ Failed。
 */
class Shelfanthemion5Host {

    private companion object {
        /** 瓣数下限（判据①）。 */
        const val PETALS_MIN = 4

        /** 瓣数上限（判据①）。 */
        const val PETALS_MAX = 18

        /** 瓣数归一基准：18 瓣时瓣数项为 1（判据③）。 */
        const val PETALS_BASE = 18f

        /** 瓣数项权重（判据③）。 */
        const val PETALS_WEIGHT = 0.55f

        /** 棱线下限（判据②）。 */
        const val RIDGE_MIN = 10

        /** 棱线上限（判据②）。 */
        const val RIDGE_MAX = 90

        /** 棱线归一基准：90mm 时棱线项为 1（判据③）。 */
        const val RIDGE_BASE = 90f

        /** 棱线项权重（判据③）。 */
        const val RIDGE_WEIGHT = 0.45f

        /** 蜡亮闸门：棱线严格大于此值判 waxy（判据④）。 */
        const val WAXY_ABOVE = 72

        /** 盛放度下限（判据③）。 */
        const val BLOOM_MIN = 0f

        /** 盛放度上限（判据③）。 */
        const val BLOOM_MAX = 1f
    }

    /** 当前花叶饰快照（不可变，外部只读）；未设瓣数时规格为零值。 */
    var state: Anthemion5State = Anthemion5State(
        spec = Anthemion5Spec(petals = PETALS_MIN, ridgeMm = RIDGE_MIN),
        bloom = 0f,
        waxy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfanthemion5Stage = Shelfanthemion5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfanthemion5Mark = Shelfanthemion5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfanthemion5Stats = Shelfanthemion5Stats.Empty
        private set

    /** 当前瓣数（已钳制）。 */
    private var petals: Int = PETALS_MIN

    /** 当前棱线毫米数（已钳制）。 */
    private var ridge: Int = RIDGE_MIN

    /** 是否已设瓣数（判据⑥ Empty 口径）。 */
    private var petalsKnown: Boolean = false

    /** 是否已设棱线；未设前不触发蜡亮回读，避免空数据误报。 */
    private var ridgeKnown: Boolean = false

    /** 当前蜡亮标记（快照回读）。 */
    private var waxy: Boolean = false

    /** 当前盛放度（快照回读）。 */
    private var bloom: Float = 0f

    /** 上一条原始瓣数；用于判据⑤幂等比对。 */
    private var rawPetals: Int? = null

    /** 上一条原始棱线；用于判据⑤幂等比对。 */
    private var rawRidge: Int? = null

    /** 降级置位：发生过 clamped / waxy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfanthemion5Event): Anthemion5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfanthemion5Event.SetPetals -> onSetPetals(event.n)
            is Shelfanthemion5Event.SetRidge -> onSetRidge(event.mm)
            Shelfanthemion5Event.Reset -> onReset()
        }
    }

    private fun onSetPetals(n: Int): Anthemion5State {
        if (stage == Shelfanthemion5Stage.Failed) {
            return reject()
        }

        // 判据⑤：瓣数已设且未变才幂等，早退不改状态，避免重复累加钳制 / 蜡亮计数。
        val idempotent = petalsKnown && rawPetals != null && rawPetals == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfanthemion5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = n < PETALS_MIN || n > PETALS_MAX
        petals = n.coerceIn(PETALS_MIN, PETALS_MAX)
        rawPetals = n
        petalsKnown = true

        // 判据④：棱线未上报时不据默认零值判蜡亮；齐套后按 false→true 跃迁落账一次。
        val wasWaxy = waxy
        recomputeBloom()
        val waxyNow = ridgeKnown && ridge > WAXY_ABOVE
        waxy = waxyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = Shelfanthemion5Mark.CLAMPED
        } else if (waxyNow) {
            degraded = true
            if (!wasWaxy) {
                stats = stats.copy(waxyCount = stats.waxyCount + 1)
            }
            lastMark = Shelfanthemion5Mark.WAXY
        } else {
            lastMark = Shelfanthemion5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRidge(mm: Int): Anthemion5State {
        if (stage == Shelfanthemion5Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设瓣数时棱线上报被拒，快照保持 Empty（棱线先于瓣数判 rejected）。
        if (!petalsKnown) {
            return reject()
        }

        val idempotent = ridgeKnown && rawRidge != null && rawRidge == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfanthemion5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = mm < RIDGE_MIN || mm > RIDGE_MAX
        ridge = mm.coerceIn(RIDGE_MIN, RIDGE_MAX)
        rawRidge = mm
        ridgeKnown = true

        // 判据④：只在 false→true 跃迁时落一次蜡亮账，重复落定事件不重复累计。
        val wasWaxy = waxy
        recomputeBloom()
        val waxyNow = ridge > WAXY_ABOVE
        waxy = waxyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfanthemion5Mark.CLAMPED
            }
            waxyNow -> {
                degraded = true
                if (!wasWaxy) {
                    stats = stats.copy(waxyCount = stats.waxyCount + 1)
                }
                lastMark = Shelfanthemion5Mark.WAXY
            }
            else -> lastMark = Shelfanthemion5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：盛放度 = min(1, 瓣数/18×0.55 + 棱线/90×0.45)，再钳到 [0, 1]。 */
    private fun recomputeBloom() {
        val petalsPart = petals.toFloat() / PETALS_BASE * PETALS_WEIGHT
        val ridgePart = ridge.toFloat() / RIDGE_BASE * RIDGE_WEIGHT
        val rawBloom = petalsPart + ridgePart
        bloom = minOf(BLOOM_MAX, rawBloom.coerceIn(BLOOM_MIN, BLOOM_MAX))
    }

    private fun onReset(): Anthemion5State {
        petals = PETALS_MIN
        ridge = RIDGE_MIN
        petalsKnown = false
        ridgeKnown = false
        waxy = false
        bloom = 0f
        rawPetals = null
        rawRidge = null
        degraded = false
        stage = Shelfanthemion5Stage.Empty
        reason = null
        lastMark = Shelfanthemion5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfanthemion5Stage.Failed) {
            return
        }
        stage = when {
            !petalsKnown -> Shelfanthemion5Stage.Empty
            degraded -> Shelfanthemion5Stage.Degraded
            else -> Shelfanthemion5Stage.Ready
        }
    }

    private fun reject(): Anthemion5State {
        lastMark = Shelfanthemion5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无 NaN/Inf 路径；fail 为 INVALID 契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Shelfanthemion5Stage.Failed
        lastMark = Shelfanthemion5Mark.INVALID
    }

    private fun publish(): Anthemion5State {
        state = Anthemion5State(
            spec = Anthemion5Spec(petals = petals, ridgeMm = ridge),
            bloom = bloom,
            waxy = waxy,
        )
        return state
    }
}
