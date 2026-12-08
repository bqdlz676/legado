package io.legado.app.core.host.inkreed

import io.legado.app.core.host.inkreed.ReedSpec
import io.legado.app.core.host.inkreed.ReedState
import io.legado.app.core.host.inkreed.InkreedEvent
import io.legado.app.core.host.inkreed.InkreedMark
import io.legado.app.core.host.inkreed.InkreedStage
import io.legado.app.core.host.inkreed.InkreedStats
import kotlin.math.min

/**
 * 墨苇状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，苇秆 / 墨润钳制
 * 与杂乱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stalkCount 钳到 [3, 20]，越界计 clamped。
 * - ② inkWetness 钳到 [0, 1]，越界计 clamped。
 * - ③ sparse = min(1, (1 − 苇秆数/20)×0.6 + 墨润×0.4)，钳到 [0, 1]。
 * - ④ sparse > 0.85 时 messy=true，计 messy。
 * - ⑤ 同秆同润重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / messy）/ Empty（未设苇秆）/ Failed。
 */
class InkreedHost {

    private companion object {
        /** 苇秆数下限（判据①）。 */
        const val STALK_MIN = 3

        /** 苇秆数上限（判据①）。 */
        const val STALK_MAX = 20

        /** 苇秆归一满量程：20 秆时秆项为零萧疏（判据③）。 */
        const val STALK_BASE = 20f

        /** 墨润下限（判据②）。 */
        const val WET_MIN = 0f

        /** 墨润上限（判据②）。 */
        const val WET_MAX = 1f

        /** 萧疏度归一上限（判据③）。 */
        const val SPARSE_MAX = 1f

        /** 杂乱萧疏度阈值（判据④，严格大于）。 */
        const val MESSY_SPARSE = 0.85f

        /** 苇秆数在萧疏度中的权重（判据③）。 */
        const val STALK_WEIGHT = 0.6f

        /** 墨润在萧疏度中的权重（判据③）。 */
        const val WET_WEIGHT = 0.4f
    }

    /** 当前苇丛快照（不可变，外部只读）。 */
    var state: ReedState = ReedState(
        spec = ReedSpec(stalkCount = STALK_MIN, inkWetness = WET_MIN),
        sparse = 0f,
        messy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkreedStage = InkreedStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkreedMark = InkreedMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkreedStats = InkreedStats.Empty
        private set

    /** 苇秆是否已设置；未设置落 Empty（判据⑥）。 */
    private var stalkSet: Boolean = false

    /** 当前苇秆数（钳制后）。 */
    private var stalk: Int = STALK_MIN

    /** 当前墨润（钳制后）。 */
    private var wet: Float = WET_MIN

    /** 上一条原始苇秆数；用于判据⑤幂等比对。 */
    private var lastRawStalk: Int? = null

    /** 上一条原始墨润；用于判据⑤幂等比对。 */
    private var lastRawWet: Float? = null

    /** 当前杂乱标记（快照回读）。 */
    private var messy: Boolean = false

    /** 上一帧杂乱状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasMessy: Boolean = false

    /** 降级置位：发生过 clamped / messy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkreedEvent): ReedState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkreedEvent.SetStalks -> onSetStalks(event.n)
            is InkreedEvent.SetWetness -> onSetWetness(event.w)
            InkreedEvent.Reset -> onReset()
        }
    }

    private fun onSetStalks(n: Int): ReedState {
        if (stage == InkreedStage.Failed) {
            return reject()
        }

        val clamped = n < STALK_MIN || n > STALK_MAX
        stalk = n.coerceIn(STALK_MIN, STALK_MAX)
        stalkSet = true
        val idempotent = lastRawStalk != null && lastRawWet != null &&
            lastRawStalk == n && lastRawWet == wet
        lastRawStalk = n
        lastRawWet = wet

        refreshMessy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkreedMark.CLAMPED
            }
            messy -> lastMark = InkreedMark.MESSY
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkreedMark.IDEMPOTENT
            }
            else -> lastMark = InkreedMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWetness(w: Float): ReedState {
        if (stage == InkreedStage.Failed) {
            return reject()
        }
        // 判据⑥：未设苇秆时墨润动作被拒，快照保持空态。
        if (!stalkSet) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("墨润非有限值：$w")
            return state
        }

        val clamped = w < WET_MIN || w > WET_MAX
        wet = w.coerceIn(WET_MIN, WET_MAX)
        val idempotent = lastRawStalk != null && lastRawWet != null &&
            lastRawStalk == stalk && lastRawWet == w
        lastRawStalk = stalk
        lastRawWet = w

        refreshMessy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkreedMark.CLAMPED
            }
            messy -> lastMark = InkreedMark.MESSY
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkreedMark.IDEMPOTENT
            }
            else -> lastMark = InkreedMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ReedState {
        stalk = STALK_MIN
        wet = WET_MIN
        stalkSet = false
        messy = false
        wasMessy = false
        lastRawStalk = null
        lastRawWet = null
        degraded = false
        stage = InkreedStage.Empty
        reason = null
        lastMark = InkreedMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkreedStage.Failed) {
            return
        }
        stage = when {
            !stalkSet -> InkreedStage.Empty
            degraded -> InkreedStage.Degraded
            else -> InkreedStage.Ready
        }
    }

    private fun reject(): ReedState {
        lastMark = InkreedMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkreedStage.Failed
        lastMark = InkreedMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ReedState {
        val sparse = computeSparse()
        state = ReedState(
            spec = ReedSpec(stalkCount = stalk, inkWetness = wet),
            sparse = sparse,
            messy = messy,
        )
        return state
    }

    /** 萧疏度 = min(1, (1 − 苇秆数/20)×0.6 + 墨润×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeSparse(): Float {
        val stalkTerm = (1f - stalk / STALK_BASE) * STALK_WEIGHT
        val wetTerm = wet * WET_WEIGHT
        return min(SPARSE_MAX, (stalkTerm + wetTerm).coerceIn(0f, SPARSE_MAX))
    }

    /** 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。 */
    private fun refreshMessy() {
        val next = computeSparse() > MESSY_SPARSE
        if (next && !wasMessy) {
            degraded = true
            stats = stats.copy(messyCount = stats.messyCount + 1)
        }
        wasMessy = next
        messy = next
    }
}
