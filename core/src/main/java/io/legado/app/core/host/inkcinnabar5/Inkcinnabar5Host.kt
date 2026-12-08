package io.legado.app.core.host.inkcinnabar5

import kotlin.math.min

import io.legado.app.core.host.inkcinnabar5.Cinnabar5Spec
import io.legado.app.core.host.inkcinnabar5.Cinnabar5State
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Event
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Mark
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Stage
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Stats

/**
 * 朱砂（cinnabar）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 研磨 / 朱比钳制与晦暗判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grind 钳到 [0, 20]，越界计 clamped。
 * - ② vermilionRatio 钳到 [0, 1]，非有限浮点值（NaN / ±Inf）落 Failed 计 INVALID。
 * - ③ cinnabarRed = min(1, 研磨/20×0.5 + 朱比×0.5)，再钳到 [0,1]。
 * - ④ vermilionRatio < 0.3f 时 dull=true，计 dull（0.3 不判）。
 * - ⑤ 同研磨 / 同朱比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / dull）/ Empty（未设研磨）/ Failed。
 */
class Inkcinnabar5Host {

    private companion object {
        /** 研磨度下限（判据①）。 */
        const val GRIND_MIN = 0

        /** 研磨度上限（判据①）。 */
        const val GRIND_MAX = 20

        /** 研磨度归一基准：20 档时研磨项为 1（判据③）。 */
        const val GRIND_BASE = 20f

        /** 研磨度项权重（判据③）。 */
        const val GRIND_WEIGHT = 0.5f

        /** 朱比下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 朱比上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 朱比项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.5f

        /** 晦暗闸门：朱比严格小于此值判 dull（判据④）。 */
        const val DULL_BELOW = 0.3f

        /** 正红调下限（判据③）。 */
        const val RED_MIN = 0f

        /** 正红调上限（判据③）。 */
        const val RED_MAX = 1f
    }

    /** 当前朱砂快照（不可变，外部只读）；未设研磨时规格为零值。 */
    var state: Cinnabar5State = Cinnabar5State(
        spec = Cinnabar5Spec(grind = GRIND_MIN, vermilionRatio = RATIO_MIN),
        cinnabarRed = 0f,
        dull = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkcinnabar5Stage = Inkcinnabar5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkcinnabar5Mark = Inkcinnabar5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkcinnabar5Stats = Inkcinnabar5Stats.Empty
        private set

    /** 当前研磨度（已钳制）。 */
    private var grind: Int = GRIND_MIN

    /** 当前朱比（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 是否已设研磨（判据⑥ Empty 口径）。 */
    private var grindKnown: Boolean = false

    /** 是否已设朱比；未设前不触发晦暗回读，避免空数据误报。 */
    private var ratioKnown: Boolean = false

    /** 当前晦暗标记（快照回读）。 */
    private var dull: Boolean = false

    /** 当前正红调（快照回读）。 */
    private var cinnabarRed: Float = 0f

    /** 上一条原始研磨度；用于判据⑤幂等比对。 */
    private var rawGrind: Int? = null

    /** 上一条原始朱比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / dull 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkcinnabar5Event): Cinnabar5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkcinnabar5Event.SetGrind -> onSetGrind(event.n)
            is Inkcinnabar5Event.SetVermilion -> onSetVermilion(event.v)
            Inkcinnabar5Event.Reset -> onReset()
        }
    }

    private fun onSetGrind(n: Int): Cinnabar5State {
        if (stage == Inkcinnabar5Stage.Failed) {
            return reject()
        }

        // 判据⑤：研磨已设且未变才幂等，早退不改状态，避免重复累加钳制 / 晦暗计数。
        val idempotent = grindKnown && rawGrind != null && rawGrind == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcinnabar5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = n < GRIND_MIN || n > GRIND_MAX
        grind = n.coerceIn(GRIND_MIN, GRIND_MAX)
        rawGrind = n
        grindKnown = true

        recomputeRed()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = Inkcinnabar5Mark.CLAMPED
        } else {
            lastMark = Inkcinnabar5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVermilion(v: Float): Cinnabar5State {
        if (stage == Inkcinnabar5Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设研磨时朱比上报被拒，快照保持 Empty（朱比先于研磨判 rejected）。
        if (!grindKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("朱比含非有限浮点值：$v")
            return state
        }

        val idempotent = ratioKnown && rawRatio != null && rawRatio == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcinnabar5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        ratioKnown = true

        recomputeRed()
        dull = ratio < DULL_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcinnabar5Mark.CLAMPED
            }
            dull -> {
                degraded = true
                stats = stats.copy(dullCount = stats.dullCount + 1)
                lastMark = Inkcinnabar5Mark.DULL
            }
            else -> lastMark = Inkcinnabar5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：正红调 = min(1, 研磨/20×0.5 + 朱比×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRed() {
        val grindPart = grind.toFloat() / GRIND_BASE * GRIND_WEIGHT
        val ratioPart = ratio * RATIO_WEIGHT
        val rawRed = grindPart + ratioPart
        cinnabarRed = min(RED_MAX, rawRed.coerceIn(RED_MIN, RED_MAX))
    }

    private fun onReset(): Cinnabar5State {
        grind = GRIND_MIN
        ratio = RATIO_MIN
        grindKnown = false
        ratioKnown = false
        dull = false
        cinnabarRed = 0f
        rawGrind = null
        rawRatio = null
        degraded = false
        stage = Inkcinnabar5Stage.Empty
        reason = null
        lastMark = Inkcinnabar5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkcinnabar5Stage.Failed) {
            return
        }
        stage = when {
            !grindKnown -> Inkcinnabar5Stage.Empty
            degraded -> Inkcinnabar5Stage.Degraded
            else -> Inkcinnabar5Stage.Ready
        }
    }

    private fun reject(): Cinnabar5State {
        lastMark = Inkcinnabar5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkcinnabar5Stage.Failed
        lastMark = Inkcinnabar5Mark.INVALID
    }

    private fun publish(): Cinnabar5State {
        state = Cinnabar5State(
            spec = Cinnabar5Spec(grind = grind, vermilionRatio = ratio),
            cinnabarRed = cinnabarRed,
            dull = dull,
        )
        return state
    }
}
