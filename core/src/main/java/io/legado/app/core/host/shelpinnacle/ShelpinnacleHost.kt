package io.legado.app.core.host.shelpinnacle

import kotlin.math.min

/**
 * 书架尖塔顶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，塔级与收分率
 * 钳制、塔势高耸折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tierCount 钳到 [1, 8]，越界计 clamped。
 * - ② taperRatio 钳到 [0.1, 1]，越界计 clamped。
 * - ③ soaring = min(1, 塔级/8×0.5 + 收分率×0.5)，钳到 [0, 1]。
 * - ④ taperRatio > 0.85 时 unstable = true，计 unstable。
 * - ⑤ 同塔级同收分率重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / unstable）/ Empty（未设塔级）/ Failed。
 */
class ShelpinnacleHost {

    private companion object {
        /** 塔级下限（判据①）。 */
        const val TIER_MIN = 1

        /** 塔级上限（判据①）。 */
        const val TIER_MAX = 8

        /** 收分率下限（判据②）。 */
        const val TAPER_MIN = 0.1f

        /** 收分率上限（判据②）。 */
        const val TAPER_MAX = 1f

        /** 塔级折算分母：满势对应塔级 8（判据③）。 */
        const val TIER_BASE = 8f

        /** 塔级权重（判据③）。 */
        const val TIER_WEIGHT = 0.5f

        /** 收分率权重（判据③）。 */
        const val TAPER_WEIGHT = 0.5f

        /** 高耸归一上限（判据③）。 */
        const val SOAR_MAX = 1f

        /** 失衡阈值：钳制后收分率严格大于该值判失衡（判据④）。 */
        const val UNSTABLE_GATE = 0.85f
    }

    /** 当前尖塔顶快照（不可变，外部只读）。 */
    var state: PinnacleState = PinnacleState(
        spec = PinnacleSpec(tierCount = TIER_MIN, taperRatio = TAPER_MIN),
        soaring = 0f,
        unstable = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelpinnacleStage = ShelpinnacleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelpinnacleMark = ShelpinnacleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelpinnacleStats = ShelpinnacleStats.Empty
        private set

    /** 当前塔级（已钳制）。 */
    private var tiers: Int = TIER_MIN

    /** 当前收分率（已钳制）。 */
    private var taper: Float = TAPER_MIN

    /** 是否已设塔级（判据⑥ Empty 口径）。 */
    private var tiersKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var unstable: Boolean = false

    /** 当前塔势高耸（快照回读）。 */
    private var soaring: Float = 0f

    /** 降级置位：发生过 clamped / unstable 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelpinnacleEvent): PinnacleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelpinnacleEvent.SetTiers -> onSetTiers(event.n)
            is ShelpinnacleEvent.SetTaper -> onSetTaper(event.r)
            ShelpinnacleEvent.Reset -> onReset()
        }
    }

    private fun onSetTiers(n: Int): PinnacleState {
        if (stage == ShelpinnacleStage.Failed) {
            return reject()
        }

        val oldTiers = tiers
        val oldTaper = taper
        val clamped = n < TIER_MIN || n > TIER_MAX
        tiers = n.coerceIn(TIER_MIN, TIER_MAX)
        val idempotent = tiersKnown && tiers == oldTiers && taper == oldTaper
        tiersKnown = true

        recomputeSoaring()
        unstable = isUnstable()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelpinnacleMark.CLAMPED
            }
            unstable -> {
                // 失衡归属收分率维度：塔级事件只回读标记，不重复累计 unstableCount。
                degraded = true
                lastMark = ShelpinnacleMark.UNSTABLE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelpinnacleMark.IDEMPOTENT
            }
            else -> lastMark = ShelpinnacleMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTaper(r: Float): PinnacleState {
        if (stage == ShelpinnacleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设塔级时收分率上报被拒，快照保持 Empty。
        if (!tiersKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("收分率非有限值：$r")
            return state
        }

        val oldTiers = tiers
        val oldTaper = taper
        val clamped = r < TAPER_MIN || r > TAPER_MAX
        taper = r.coerceIn(TAPER_MIN, TAPER_MAX)
        val idempotent = tiersKnown && tiers == oldTiers && taper == oldTaper

        recomputeSoaring()
        unstable = isUnstable()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelpinnacleMark.CLAMPED
            }
            unstable -> {
                degraded = true
                stats = stats.copy(unstableCount = stats.unstableCount + 1)
                lastMark = ShelpinnacleMark.UNSTABLE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelpinnacleMark.IDEMPOTENT
            }
            else -> lastMark = ShelpinnacleMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：高耸 = min(1, 塔级/8×0.5 + 收分率×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSoaring() {
        val tierTerm = tiers.toFloat() / TIER_BASE * TIER_WEIGHT
        val taperTerm = taper * TAPER_WEIGHT
        soaring = min(SOAR_MAX, (tierTerm + taperTerm).coerceIn(0f, SOAR_MAX))
    }

    /** 判据④：钳制后收分率严格大于 0.85 判失衡。 */
    private fun isUnstable(): Boolean {
        return taper > UNSTABLE_GATE
    }

    private fun onReset(): PinnacleState {
        tiers = TIER_MIN
        taper = TAPER_MIN
        tiersKnown = false
        unstable = false
        soaring = 0f
        degraded = false
        stage = ShelpinnacleStage.Empty
        reason = null
        lastMark = ShelpinnacleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelpinnacleStage.Failed) {
            return
        }
        stage = when {
            !tiersKnown -> ShelpinnacleStage.Empty
            degraded -> ShelpinnacleStage.Degraded
            else -> ShelpinnacleStage.Ready
        }
    }

    private fun reject(): PinnacleState {
        lastMark = ShelpinnacleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelpinnacleStage.Failed
        lastMark = ShelpinnacleMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): PinnacleState {
        state = PinnacleState(
            spec = PinnacleSpec(tierCount = tiers, taperRatio = taper),
            soaring = soaring,
            unstable = unstable,
        )
        return state
    }
}
