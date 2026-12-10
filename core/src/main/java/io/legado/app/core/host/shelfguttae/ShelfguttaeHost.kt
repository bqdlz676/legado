package io.legado.app.core.host.shelfguttae

import io.legado.app.core.host.shelfguttae.GuttaeSpec
import io.legado.app.core.host.shelfguttae.GuttaeState
import io.legado.app.core.host.shelfguttae.ShelfguttaeEvent
import io.legado.app.core.host.shelfguttae.ShelfguttaeMark
import io.legado.app.core.host.shelfguttae.ShelfguttaeStage
import io.legado.app.core.host.shelfguttae.ShelfguttaeStats
import kotlin.math.min

/**
 * 檐底滴水状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，水滴数 / 垂距钳制、
 * 落水秩序折算与溅散判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dropCount 钳到 [1, 36]，越界计 clamped。
 * - ② dropDepthMm 钳到 [1, 25]，越界计 clamped。
 * - ③ order = min(1, 数/36×0.5 + 距/25×0.5)，钳到 [0, 1]。
 * - ④ dropDepthMm < 3f 时 splashing=true，计 splashing。
 * - ⑤ 同数同距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / splashing）/ Empty（未设水滴数）/ Failed。
 */
class ShelfguttaeHost {

    private companion object {
        /** 水滴数下限（判据①）。 */
        const val COUNT_MIN = 1

        /** 水滴数上限（判据①）。 */
        const val COUNT_MAX = 36

        /** 水滴数折算基准：36 滴时水滴数项为 1（判据③）。 */
        const val COUNT_BASE = 36f

        /** 水滴数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.5f

        /** 垂距下限（毫米，判据②）。 */
        const val DEPTH_MIN = 1f

        /** 垂距上限（毫米，判据②）。 */
        const val DEPTH_MAX = 25f

        /** 垂距折算基准：25mm 时垂距项为 1（判据③）。 */
        const val DEPTH_BASE = 25f

        /** 垂距项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 秩序归一下限（判据③）。 */
        const val ORDER_MIN = 0f

        /** 秩序归一上限（判据③）。 */
        const val ORDER_MAX = 1f

        /** 溅散闸门：垂距严格小于 3mm 才计入（判据④）。 */
        const val SPLASH_GATE = 3f
    }

    /** 当前滴水快照（不可变，外部只读）。 */
    var state: GuttaeState = GuttaeState(
        spec = GuttaeSpec(dropCount = COUNT_MIN, dropDepthMm = DEPTH_MIN),
        order = 0f,
        splashing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfguttaeStage = ShelfguttaeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfguttaeMark = ShelfguttaeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfguttaeStats = ShelfguttaeStats.Empty
        private set

    /** 当前水滴数（已钳制）。 */
    private var count: Int = COUNT_MIN

    /** 当前垂距（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设水滴数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设垂距；未设前不触发溅散标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前溅散标记（快照回读）。 */
    private var splashing: Boolean = false

    /** 当前落水秩序（快照回读）。 */
    private var order: Float = 0f

    /** 上一条原始水滴数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始垂距；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / splashing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧溅散状态：false→true 边沿才累计，延续态不重复计数。 */
    private var wasSplashing: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfguttaeEvent): GuttaeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfguttaeEvent.SetCount -> onSetCount(event.n)
            is ShelfguttaeEvent.SetDepth -> onSetDepth(event.v)
            ShelfguttaeEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): GuttaeState {
        if (stage == ShelfguttaeStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同数同距幂等，早退不改状态，避免重复累加溅散 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfguttaeMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeOrder()
        // 溅散归属垂距维度：垂距未上报前不按默认下限值判溅散。
        val nextSplashing = depthKnown && depth < SPLASH_GATE
        splashing = nextSplashing
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfguttaeMark.CLAMPED
            }
            nextSplashing && !wasSplashing -> {
                degraded = true
                stats = stats.copy(splashingCount = stats.splashingCount + 1)
                lastMark = ShelfguttaeMark.SPLASHING
            }
            nextSplashing -> degraded = true
            else -> lastMark = ShelfguttaeMark.PLAIN
        }
        wasSplashing = nextSplashing
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): GuttaeState {
        if (stage == ShelfguttaeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设水滴数时垂距上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("垂距非有限值：$v")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同距同数幂等，早退不改状态。
        val idempotent = rawCount != null && rawDepth != null && rawDepth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfguttaeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeOrder()
        val nextSplashing = depth < SPLASH_GATE
        splashing = nextSplashing
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfguttaeMark.CLAMPED
            }
            nextSplashing && !wasSplashing -> {
                degraded = true
                stats = stats.copy(splashingCount = stats.splashingCount + 1)
                lastMark = ShelfguttaeMark.SPLASHING
            }
            nextSplashing -> degraded = true
            else -> lastMark = ShelfguttaeMark.PLAIN
        }
        wasSplashing = nextSplashing
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：秩序 = min(1, 数/36×0.5 + 距/25×0.5)，再钳到 [0, 1]。 */
    private fun recomputeOrder() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawOrder = countPart + depthPart
        order = min(ORDER_MAX, rawOrder.coerceIn(ORDER_MIN, ORDER_MAX))
    }

    private fun onReset(): GuttaeState {
        count = COUNT_MIN
        depth = DEPTH_MIN
        countKnown = false
        depthKnown = false
        splashing = false
        order = 0f
        rawCount = null
        rawDepth = null
        wasSplashing = false
        degraded = false
        stage = ShelfguttaeStage.Empty
        reason = null
        lastMark = ShelfguttaeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfguttaeStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfguttaeStage.Empty
            degraded -> ShelfguttaeStage.Degraded
            else -> ShelfguttaeStage.Ready
        }
    }

    private fun reject(): GuttaeState {
        lastMark = ShelfguttaeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfguttaeStage.Failed
        lastMark = ShelfguttaeMark.INVALID
    }

    private fun publish(): GuttaeState {
        state = GuttaeState(
            spec = GuttaeSpec(dropCount = count, dropDepthMm = depth),
            order = order,
            splashing = splashing,
        )
        return state
    }
}
