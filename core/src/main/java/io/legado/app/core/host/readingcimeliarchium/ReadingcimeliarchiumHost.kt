package io.legado.app.core.host.readingcimeliarchium

import io.legado.app.core.host.readingcimeliarchium.CimeliarchiumSpec
import io.legado.app.core.host.readingcimeliarchium.CimeliarchiumState
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumEvent
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumMark
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumStage
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumStats
import kotlin.math.min

/**
 * 珍藏库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珍本 / 温湿档钳制、
 * 安全度折算与受潮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rareVolumes 钳到 [1, 300]，越界计 clamped。
 * - ② climateTier 钳到 [1, 5]，越界计 clamped。
 * - ③ safety = min(1, 珍本/300×0.3 + 档位/5×0.7)，钳到 [0, 1]。
 * - ④ climateTier < 2 时 damp=true，计 damp。
 * - ⑤ 同珍本同档位幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / damp）/ Empty（未设珍本）/ Failed。
 */
class ReadingcimeliarchiumHost {

    private companion object {
        /** 珍本数下限（判据①）。 */
        const val VOL_MIN = 1

        /** 珍本数上限（判据①）。 */
        const val VOL_MAX = 300

        /** 温湿控制档下限（判据②）。 */
        const val TIER_MIN = 1

        /** 温湿控制档上限（判据②）。 */
        const val TIER_MAX = 5

        /** 珍本满档基准：300 册时珍本项为 1（判据③）。 */
        const val VOL_FULL = 300f

        /** 珍本项权重（判据③）。 */
        const val VOL_WEIGHT = 0.3f

        /** 档位满档基准：5 档时档位项为 1（判据③）。 */
        const val TIER_FULL = 5f

        /** 档位项权重（判据③）。 */
        const val TIER_WEIGHT = 0.7f

        /** 安全度下限（判据③）。 */
        const val SAFETY_MIN = 0f

        /** 安全度上限（判据③）。 */
        const val SAFETY_MAX = 1f

        /** 受潮档位闸门：控制档严格小于 2 才计入（判据④）。 */
        const val DAMP_TIER_GATE = 2
    }

    /** 当前珍藏库快照（不可变，外部只读）。 */
    var state: CimeliarchiumState = CimeliarchiumState(
        spec = CimeliarchiumSpec(rareVolumes = VOL_MIN, climateTier = TIER_MIN),
        safety = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcimeliarchiumStage = ReadingcimeliarchiumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcimeliarchiumMark = ReadingcimeliarchiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcimeliarchiumStats = ReadingcimeliarchiumStats.Empty
        private set

    /** 当前珍本数（已钳制）。 */
    private var volumes: Int = VOL_MIN

    /** 当前温湿控制档（已钳制）。 */
    private var tier: Int = TIER_MIN

    /** 是否已设珍本（判据⑥ Empty 口径）。 */
    private var volumesKnown: Boolean = false

    /** 是否已设档位；未设前不触发受潮标记，避免空数据误报。 */
    private var tierKnown: Boolean = false

    /** 当前受潮标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前安全度（快照回读）。 */
    private var safety: Float = 0f

    /** 上一条原始珍本数；用于判据⑤幂等比对。 */
    private var rawVolumes: Int? = null

    /** 上一条原始档位；用于判据⑤幂等比对。 */
    private var rawTier: Int? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcimeliarchiumEvent): CimeliarchiumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcimeliarchiumEvent.SetVolumes -> onSetVolumes(event.n)
            is ReadingcimeliarchiumEvent.SetClimate -> onSetClimate(event.t)
            ReadingcimeliarchiumEvent.Reset -> onReset()
        }
    }

    private fun onSetVolumes(n: Int): CimeliarchiumState {
        if (stage == ReadingcimeliarchiumStage.Failed) {
            return reject()
        }
        volumesKnown = true

        // 判据⑤：连续同珍本同档位幂等，早退不改状态，避免重复累加受潮 / 钳制计数。
        val idempotent = rawVolumes != null && rawVolumes == n && rawTier != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcimeliarchiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < VOL_MIN || n > VOL_MAX
        volumes = n.coerceIn(VOL_MIN, VOL_MAX)
        rawVolumes = n

        recomputeSafety()
        // 受潮由档位闸门单独判定：珍本事件只回读快照标记，不重复累计受潮计数，避免同态双计。
        damp = tierKnown && tier < DAMP_TIER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcimeliarchiumMark.CLAMPED
        } else {
            lastMark = ReadingcimeliarchiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetClimate(t: Int): CimeliarchiumState {
        if (stage == ReadingcimeliarchiumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设珍本时档位上报被拒，快照保持 Empty。
        if (!volumesKnown) {
            return reject()
        }
        tierKnown = true

        // 判据⑤：连续同档位同珍本幂等，早退不改状态。
        val idempotent = rawVolumes != null && rawTier != null && rawTier == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcimeliarchiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TIER_MIN || t > TIER_MAX
        tier = t.coerceIn(TIER_MIN, TIER_MAX)
        rawTier = t

        recomputeSafety()
        damp = tier < DAMP_TIER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcimeliarchiumMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingcimeliarchiumMark.DAMP
            }
            else -> lastMark = ReadingcimeliarchiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：safety = min(1, 珍本/300×0.3 + 档位/5×0.7)，再钳到 [0, 1]。 */
    private fun recomputeSafety() {
        val volumePart = volumes.toFloat() / VOL_FULL * VOL_WEIGHT
        val tierPart = tier.toFloat() / TIER_FULL * TIER_WEIGHT
        safety = min(SAFETY_MAX, (volumePart + tierPart).coerceIn(SAFETY_MIN, SAFETY_MAX))
    }

    private fun onReset(): CimeliarchiumState {
        volumes = VOL_MIN
        tier = TIER_MIN
        volumesKnown = false
        tierKnown = false
        damp = false
        safety = 0f
        rawVolumes = null
        rawTier = null
        degraded = false
        stage = ReadingcimeliarchiumStage.Empty
        reason = null
        lastMark = ReadingcimeliarchiumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcimeliarchiumStage.Failed) {
            return
        }
        stage = when {
            !volumesKnown -> ReadingcimeliarchiumStage.Empty
            degraded -> ReadingcimeliarchiumStage.Degraded
            else -> ReadingcimeliarchiumStage.Ready
        }
    }

    private fun reject(): CimeliarchiumState {
        lastMark = ReadingcimeliarchiumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CimeliarchiumState {
        state = CimeliarchiumState(
            spec = CimeliarchiumSpec(rareVolumes = volumes, climateTier = tier),
            safety = safety,
            damp = damp,
        )
        return state
    }
}
