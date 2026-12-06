package io.legado.app.core.host.shelfkeystone

import io.legado.app.core.host.shelfkeystone.ShelfkeystoneEvent
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneMark
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneStage
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneStats
import io.legado.app.core.host.shelfkeystone.KeystoneSpec
import io.legado.app.core.host.shelfkeystone.KeystoneState
import kotlin.math.min

/**
 * 拱顶石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石数 / 嵌紧度钳制、
 * 合拢应力折算与错位判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stoneCount 钳到 [1, 9]，越界计 clamped。
 * - ② wedgeFit 钳到 [0, 1]，越界计 clamped。
 * - ③ stressFit = min(1, 石数/9×0.5 + 嵌紧度×0.5)，钳到 [0, 1]。
 * - ④ wedgeFit < 0.35 时 slipped=true，计 slipped。
 * - ⑤ 同石同紧幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / slipped）/ Empty（未设石数）/ Failed。
 */
class ShelfkeystoneHost {

    private companion object {
        /** 石数下限（判据①）。 */
        const val COUNT_MIN = 1

        /** 石数上限（判据①）。 */
        const val COUNT_MAX = 9

        /** 石数折算基准：9 石时石数项为 1（判据③）。 */
        const val COUNT_BASE = 9

        /** 嵌紧度下限（判据②）。 */
        const val FIT_MIN = 0f

        /** 嵌紧度上限（判据②）。 */
        const val FIT_MAX = 1f

        /** 合拢应力下限（判据③）。 */
        const val STRESS_MIN = 0f

        /** 合拢应力上限（判据③）。 */
        const val STRESS_MAX = 1f

        /** 石数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.5f

        /** 嵌紧度项权重（判据③）。 */
        const val FIT_WEIGHT = 0.5f

        /** 错位闸门：嵌紧度严格小于 0.35 才判错位（判据④）。 */
        const val SLIPPED_GATE = 0.35f
    }

    /** 当前拱顶石快照（不可变，外部只读）。 */
    var state: KeystoneState = KeystoneState(
        spec = KeystoneSpec(stoneCount = COUNT_MIN, wedgeFit = FIT_MIN),
        stressFit = 0f,
        slipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfkeystoneStage = ShelfkeystoneStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfkeystoneMark = ShelfkeystoneMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfkeystoneStats = ShelfkeystoneStats.Empty
        private set

    /** 当前石数（已钳制）。 */
    private var count: Int = COUNT_MIN

    /** 当前嵌紧度（已钳制）。 */
    private var fit: Float = FIT_MIN

    /** 是否已设石数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设嵌紧度；未设前不触发错位标记，避免空数据误报。 */
    private var fitKnown: Boolean = false

    /** 当前错位标记（快照回读）。 */
    private var slipped: Boolean = false

    /** 当前合拢应力（快照回读）。 */
    private var stressFit: Float = 0f

    /** 上一条原始石数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始嵌紧度；用于判据⑤幂等比对。 */
    private var rawFit: Float? = null

    /** 降级置位：发生过 clamped / slipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfkeystoneEvent): KeystoneState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfkeystoneEvent.SetCount -> onSetCount(event.n)
            is ShelfkeystoneEvent.SetFit -> onSetFit(event.f)
            ShelfkeystoneEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): KeystoneState {
        if (stage == ShelfkeystoneStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同石同紧幂等，早退不改状态，避免重复累加错位 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawFit != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfkeystoneMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeStress()
        // 错位由嵌紧度闸门共同判定：石数事件只回读快照标记，不重复累计错位计数，避免同态双计。
        slipped = fitKnown && fit < SLIPPED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfkeystoneMark.CLAMPED
        } else {
            lastMark = ShelfkeystoneMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFit(f: Float): KeystoneState {
        if (stage == ShelfkeystoneStage.Failed) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("嵌紧度非有限值：$f")
            return state
        }
        // 判据⑥：未设石数时嵌紧度上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        fitKnown = true

        // 判据⑤：连续同紧同石幂等，早退不改状态。
        val idempotent = rawCount != null && rawFit != null && rawFit == f
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfkeystoneMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < FIT_MIN || f > FIT_MAX
        fit = f.coerceIn(FIT_MIN, FIT_MAX)
        rawFit = f

        recomputeStress()
        slipped = fit < SLIPPED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfkeystoneMark.CLAMPED
            }
            slipped -> {
                degraded = true
                stats = stats.copy(slippedCount = stats.slippedCount + 1)
                lastMark = ShelfkeystoneMark.SLIPPED
            }
            else -> lastMark = ShelfkeystoneMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：合拢应力 = min(1, 石数/9×0.5 + 嵌紧度×0.5)，再钳到 [0, 1]。 */
    private fun recomputeStress() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val fitPart = fit * FIT_WEIGHT
        val rawStress = countPart + fitPart
        stressFit = min(STRESS_MAX, rawStress.coerceIn(STRESS_MIN, STRESS_MAX))
    }

    private fun onReset(): KeystoneState {
        count = COUNT_MIN
        fit = FIT_MIN
        countKnown = false
        fitKnown = false
        slipped = false
        stressFit = 0f
        rawCount = null
        rawFit = null
        degraded = false
        stage = ShelfkeystoneStage.Empty
        reason = null
        lastMark = ShelfkeystoneMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfkeystoneStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfkeystoneStage.Empty
            degraded -> ShelfkeystoneStage.Degraded
            else -> ShelfkeystoneStage.Ready
        }
    }

    private fun reject(): KeystoneState {
        lastMark = ShelfkeystoneMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfkeystoneStage.Failed
        lastMark = ShelfkeystoneMark.INVALID
    }

    private fun publish(): KeystoneState {
        state = KeystoneState(
            spec = KeystoneSpec(stoneCount = count, wedgeFit = fit),
            stressFit = stressFit,
            slipped = slipped,
        )
        return state
    }
}
