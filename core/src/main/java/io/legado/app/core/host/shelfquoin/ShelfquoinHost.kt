package io.legado.app.core.host.shelfquoin

import io.legado.app.core.host.shelfquoin.QuoinSpec
import io.legado.app.core.host.shelfquoin.QuoinState
import io.legado.app.core.host.shelfquoin.ShelfquoinEvent
import io.legado.app.core.host.shelfquoin.ShelfquoinMark
import io.legado.app.core.host.shelfquoin.ShelfquoinStage
import io.legado.app.core.host.shelfquoin.ShelfquoinStats
import kotlin.math.min

/**
 * 书架隅石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石数 / 咬合度钳制、
 * 稳固度折算与松动判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① quoinCount 钳到 [1, 24]，越界计 clamped。
 * - ② interlockRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ stability = min(1, count/24 × 0.6 + interlockRatio × 0.4)，钳到 [0, 1]。
 * - ④ stability < 0.3 时 loose=true，计 loose。
 * - ⑤ 同石数同咬合度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / loose）/ Empty（未设石数）/ Failed。
 */
class ShelfquoinHost {

    private companion object {
        /** 隅石数下限（判据①）。 */
        const val COUNT_MIN = 1

        /** 隅石数上限（判据①）。 */
        const val COUNT_MAX = 24

        /** 咬合度下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 咬合度上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 石数满档基准：24 块时石数比为 1（判据③）。 */
        const val COUNT_BASE = 24f

        /** 石数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.6f

        /** 咬合度项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.4f

        /** 稳固度下限（判据③）。 */
        const val STAB_MIN = 0f

        /** 稳固度上限（判据③）。 */
        const val STAB_MAX = 1f

        /** 松动闸门：稳固度严格小于 0.3（判据④）。 */
        const val LOOSE_GATE = 0.3f
    }

    /** 当前隅石快照（不可变，外部只读）。 */
    var state: QuoinState = QuoinState(
        spec = QuoinSpec(quoinCount = COUNT_MIN, interlockRatio = RATIO_MIN),
        stability = STAB_MIN,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfquoinStage = ShelfquoinStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfquoinMark = ShelfquoinMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfquoinStats = ShelfquoinStats.Empty
        private set

    /** 当前隅石数（已钳制）。 */
    private var count: Int = COUNT_MIN

    /** 当前咬合度（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 是否已设隅石数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设咬合度；咬合度未上报前默认 0 不参与松动判定，避免空数据误报。 */
    private var ratioKnown: Boolean = false

    /** 当前松动标记（快照回读）。 */
    private var loose: Boolean = false

    /** 当前稳固度（快照回读）。 */
    private var stability: Float = STAB_MIN

    /** 上一条原始石数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始咬合度；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfquoinEvent): QuoinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfquoinEvent.SetCount -> onSetCount(event.n)
            is ShelfquoinEvent.SetInterlock -> onSetInterlock(event.r)
            ShelfquoinEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): QuoinState {
        if (stage == ShelfquoinStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同石数同咬合度幂等，早退不改状态，避免重复累加松动 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawRatio != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfquoinMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeStability()
        refreshLoose()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfquoinMark.CLAMPED
            }
            loose -> lastMark = ShelfquoinMark.LOOSE
            else -> lastMark = ShelfquoinMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetInterlock(r: Float): QuoinState {
        if (stage == ShelfquoinStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("咬合度非有限值：$r")
            return state
        }
        // 判据⑥：未设隅石数时咬合度上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        ratioKnown = true

        // 判据⑤：连续同咬合度同石数幂等，早退不改状态。
        val idempotent = rawCount != null && rawRatio != null && rawRatio == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfquoinMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = r

        recomputeStability()
        refreshLoose()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfquoinMark.CLAMPED
            }
            loose -> lastMark = ShelfquoinMark.LOOSE
            else -> lastMark = ShelfquoinMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：稳固度 = min(1, count/24×0.6 + 咬合度×0.4)，再钳到 [0, 1]。 */
    private fun recomputeStability() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val ratioPart = ratio * RATIO_WEIGHT
        val rawStab = countPart + ratioPart
        stability = min(STAB_MAX, rawStab.coerceIn(STAB_MIN, STAB_MAX))
    }

    /** 判据④：稳固度 < 0.3 判松动；咬合度未上报前不判，仅在 false→true 跃迁时落账。 */
    private fun refreshLoose() {
        val nextLoose = ratioKnown && stability < LOOSE_GATE
        if (nextLoose && !loose) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        loose = nextLoose
    }

    private fun onReset(): QuoinState {
        count = COUNT_MIN
        ratio = RATIO_MIN
        countKnown = false
        ratioKnown = false
        loose = false
        stability = STAB_MIN
        rawCount = null
        rawRatio = null
        degraded = false
        stage = ShelfquoinStage.Empty
        reason = null
        lastMark = ShelfquoinMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfquoinStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfquoinStage.Empty
            degraded -> ShelfquoinStage.Degraded
            else -> ShelfquoinStage.Ready
        }
    }

    private fun reject(): QuoinState {
        lastMark = ShelfquoinMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfquoinStage.Failed
        lastMark = ShelfquoinMark.INVALID
    }

    private fun publish(): QuoinState {
        state = QuoinState(
            spec = QuoinSpec(quoinCount = count, interlockRatio = ratio),
            stability = stability,
            loose = loose,
        )
        return state
    }
}
