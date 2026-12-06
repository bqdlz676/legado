package io.legado.app.core.host.readingtablinum

import io.legado.app.core.host.readingtablinum.TablinumSpec
import io.legado.app.core.host.readingtablinum.TablinumState
import io.legado.app.core.host.readingtablinum.ReadingtablinumEvent
import io.legado.app.core.host.readingtablinum.ReadingtablinumMark
import io.legado.app.core.host.readingtablinum.ReadingtablinumStage
import io.legado.app.core.host.readingtablinum.ReadingtablinumStats
import kotlin.math.min

/**
 * 阅读档案书房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 卷轴数钳制、
 * 可达性折算与拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfTiers 钳到 [1, 6]，越界计 clamped。
 * - ② scrollCount 钳到 [10, 400]，越界计 clamped。
 * - ③ reach = min(1, (6 - 层数)/5×0.4 + 卷轴数/400×0.6)，钳到 [0, 1]。
 * - ④ scrollCount > 300 时 crowded=true，计 crowded。
 * - ⑤ 同层同卷幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crowded）/ Empty（未设层数）/ Failed。
 *
 * 预留收口说明：两字段恒为 Int，不存在 NaN / 无穷大入口，故 `fail()` / `INVALID` /
 * `Failed` 分支当前无公共输入可达；后续若接入浮点事件，须先补有限值校验再激活该分支。
 */
class ReadingtablinumHost {

    private companion object {
        /** 架阁层数下限（判据①）。 */
        const val TIERS_MIN = 1

        /** 架阁层数上限（判据①）。 */
        const val TIERS_MAX = 6

        /** 层数折算基准：6-1=5（判据③）。 */
        const val TIERS_BASE = 5f

        /** 卷轴数下限（判据②）。 */
        const val SCROLL_MIN = 10

        /** 卷轴数上限（判据②）。 */
        const val SCROLL_MAX = 400

        /** 卷轴数折算基准：400 卷时卷轴项为 1（判据③）。 */
        const val SCROLL_BASE = 400f

        /** 层数项权重（判据③）。 */
        const val TIERS_WEIGHT = 0.4f

        /** 卷轴项权重（判据③）。 */
        const val SCROLL_WEIGHT = 0.6f

        /** 可达性下限（判据③）。 */
        const val REACH_MIN = 0f

        /** 可达性上限（判据③）。 */
        const val REACH_MAX = 1f

        /** 拥挤闸门：卷轴数严格大于 300 才计入（判据④）。 */
        const val CROWD_GATE = 300
    }

    /** 当前书房快照（不可变，外部只读）。 */
    var state: TablinumState = TablinumState(
        spec = TablinumSpec(shelfTiers = TIERS_MIN, scrollCount = SCROLL_MIN),
        reach = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingtablinumStage = ReadingtablinumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingtablinumMark = ReadingtablinumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtablinumStats = ReadingtablinumStats.Empty
        private set

    /** 当前层数（已钳制）。 */
    private var tiers: Int = TIERS_MIN

    /** 当前卷轴数（已钳制）。 */
    private var scrolls: Int = SCROLL_MIN

    /** 是否已设层数（判据⑥ Empty 口径）。 */
    private var tiersKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var crowded: Boolean = false

    /** 当前可达性（快照回读）。 */
    private var reach: Float = 0f

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawTiers: Int? = null

    /** 上一条原始卷轴数；用于判据⑤幂等比对。 */
    private var rawScrolls: Int? = null

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingtablinumEvent): TablinumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingtablinumEvent.SetTiers -> onSetTiers(event.n)
            is ReadingtablinumEvent.SetScrolls -> onSetScrolls(event.n)
            ReadingtablinumEvent.Reset -> onReset()
        }
    }

    private fun onSetTiers(n: Int): TablinumState {
        if (stage == ReadingtablinumStage.Failed) {
            return reject()
        }
        tiersKnown = true

        // 判据⑤：连续同层同卷幂等，早退不改状态，避免重复累加拥挤 / 钳制计数。
        val idempotent = rawTiers != null && rawTiers == n && rawScrolls != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtablinumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TIERS_MIN || n > TIERS_MAX
        tiers = n.coerceIn(TIERS_MIN, TIERS_MAX)
        rawTiers = n

        recomputeReach()
        // 拥挤由卷轴闸门判定：层数事件只回读快照标记，不重复累计拥挤计数，避免同态双计。
        crowded = scrolls > CROWD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtablinumMark.CLAMPED
            }
            crowded -> {
                degraded = true
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                lastMark = ReadingtablinumMark.CROWDED
            }
            else -> lastMark = ReadingtablinumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScrolls(n: Int): TablinumState {
        if (stage == ReadingtablinumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设层数时卷轴数上报被拒，快照保持 Empty。
        if (!tiersKnown) {
            return reject()
        }

        // 判据⑤：连续同卷同层幂等，早退不改状态。
        val idempotent = rawTiers != null && rawScrolls != null && rawScrolls == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtablinumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SCROLL_MIN || n > SCROLL_MAX
        scrolls = n.coerceIn(SCROLL_MIN, SCROLL_MAX)
        rawScrolls = n

        recomputeReach()
        crowded = scrolls > CROWD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtablinumMark.CLAMPED
            }
            crowded -> {
                degraded = true
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                lastMark = ReadingtablinumMark.CROWDED
            }
            else -> lastMark = ReadingtablinumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：可达性 = min(1, (6 - 层数)/5×0.4 + 卷轴数/400×0.6)，再钳到 [0, 1]。 */
    private fun recomputeReach() {
        val tiersPart = (TIERS_MAX - tiers) / TIERS_BASE * TIERS_WEIGHT
        val scrollPart = scrolls.toFloat() / SCROLL_BASE * SCROLL_WEIGHT
        val rawReach = tiersPart + scrollPart
        reach = min(REACH_MAX, rawReach.coerceIn(REACH_MIN, REACH_MAX))
    }

    private fun onReset(): TablinumState {
        tiers = TIERS_MIN
        scrolls = SCROLL_MIN
        tiersKnown = false
        crowded = false
        reach = 0f
        rawTiers = null
        rawScrolls = null
        degraded = false
        stage = ReadingtablinumStage.Empty
        reason = null
        lastMark = ReadingtablinumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingtablinumStage.Failed) {
            return
        }
        stage = when {
            !tiersKnown -> ReadingtablinumStage.Empty
            degraded -> ReadingtablinumStage.Degraded
            else -> ReadingtablinumStage.Ready
        }
    }

    private fun reject(): TablinumState {
        lastMark = ReadingtablinumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包两字段恒为 Int，当前无公共输入可达；后续接入浮点事件再激活。
        reason = reasonText
        stage = ReadingtablinumStage.Failed
        lastMark = ReadingtablinumMark.INVALID
    }

    private fun publish(): TablinumState {
        state = TablinumState(
            spec = TablinumSpec(shelfTiers = tiers, scrollCount = scrolls),
            reach = reach,
            crowded = crowded,
        )
        return state
    }
}
