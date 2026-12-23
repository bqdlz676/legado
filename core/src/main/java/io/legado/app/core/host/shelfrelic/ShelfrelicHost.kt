package io.legado.app.core.host.shelfrelic

import io.legado.app.core.host.shelfrelic.RelicSpec
import io.legado.app.core.host.shelfrelic.RelicState
import io.legado.app.core.host.shelfrelic.ShelfrelicEvent
import io.legado.app.core.host.shelfrelic.ShelfrelicMark
import io.legado.app.core.host.shelfrelic.ShelfrelicStage
import io.legado.app.core.host.shelfrelic.ShelfrelicStats

/**
 * 书架遗珍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数 / 总数钳制与
 * 上锁判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① totalCount 钳到 [1, 9999]，越界计 clamped。
 * - ② relicCount 钳到 [0, totalCount]，超出总数钳回，计 clamped。
 * - ③ rarity = relicCount / totalCount，钳到 [0, 1]。
 * - ④ rarity > 0.3 时 locked=true，计 locked。
 * - ⑤ 同 relic+total 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / locked）/ Empty（未设总数）/ Failed。
 */
class ShelfrelicHost {

    private companion object {
        /** 总册数下限（判据①）。 */
        const val TOTAL_MIN = 1

        /** 总册数上限（判据①）。 */
        const val TOTAL_MAX = 9999

        /** 珍本册数下限（判据②）。 */
        const val RELIC_MIN = 0

        /** 珍稀度上锁阈值（判据④）：严格大于才上锁。 */
        const val LOCK_THRESHOLD = 0.3f
    }

    /** 当前遗珍快照（不可变，外部只读）。 */
    var state: RelicState = RelicState(
        spec = RelicSpec(relicCount = RELIC_MIN, totalCount = TOTAL_MIN),
        rarity = 0f,
        locked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfrelicStage = ShelfrelicStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfrelicMark = ShelfrelicMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfrelicStats = ShelfrelicStats.Empty
        private set

    /** 总数是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasTotal: Boolean = false

    /** 当前珍本册数（钳制后）。 */
    private var relic: Int = RELIC_MIN

    /** 当前总册数（钳制后）。 */
    private var total: Int = TOTAL_MIN

    /** 上一条原始珍本册数；用于判据⑤幂等比对。 */
    private var lastRawRelic: Int? = null

    /** 上一条原始总册数；用于判据⑤幂等比对。 */
    private var lastRawTotal: Int? = null

    /** 降级置位：发生过 clamped / locked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfrelicEvent): RelicState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfrelicEvent.SetRelic -> onSetRelic(event.n)
            is ShelfrelicEvent.SetTotal -> onSetTotal(event.n)
            ShelfrelicEvent.Reset -> onReset()
        }
    }

    private fun onSetRelic(n: Int): RelicState {
        if (stage == ShelfrelicStage.Failed) {
            return reject()
        }
        // 判据⑥：未设总数时珍本动作被拒，快照保持空态。
        if (!hasTotal) {
            return reject()
        }

        val clamped = n < RELIC_MIN || n > total
        val nextRelic = n.coerceIn(RELIC_MIN, total)
        val idempotent = lastRawRelic != null && lastRawTotal != null &&
            lastRawTotal == total && lastRawRelic == n
        lastRawRelic = n
        lastRawTotal = total
        relic = nextRelic

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfrelicMark.CLAMPED
            }
            computeRarity() > LOCK_THRESHOLD -> {
                degraded = true
                stats = stats.copy(lockedCount = stats.lockedCount + 1)
                lastMark = ShelfrelicMark.LOCKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfrelicMark.IDEMPOTENT
            }
            else -> lastMark = ShelfrelicMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTotal(n: Int): RelicState {
        if (stage == ShelfrelicStage.Failed) {
            return reject()
        }

        val clamped = n < TOTAL_MIN || n > TOTAL_MAX
        total = n.coerceIn(TOTAL_MIN, TOTAL_MAX)
        hasTotal = true
        // 判据②：总数下调后，在册珍本不能超过新总数，超出钳回并按 clamped 计。
        var relationClamped = false
        if (relic > total) {
            relic = total
            relationClamped = true
        }
        val idempotent = lastRawRelic != null && lastRawTotal != null &&
            lastRawTotal == n && lastRawRelic == relic
        lastRawRelic = relic
        lastRawTotal = n

        when {
            clamped || relationClamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfrelicMark.CLAMPED
            }
            computeRarity() > LOCK_THRESHOLD -> {
                degraded = true
                stats = stats.copy(lockedCount = stats.lockedCount + 1)
                lastMark = ShelfrelicMark.LOCKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfrelicMark.IDEMPOTENT
            }
            else -> lastMark = ShelfrelicMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): RelicState {
        relic = RELIC_MIN
        total = TOTAL_MIN
        hasTotal = false
        lastRawRelic = null
        lastRawTotal = null
        degraded = false
        stage = ShelfrelicStage.Empty
        reason = null
        lastMark = ShelfrelicMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfrelicStage.Failed) {
            return
        }
        stage = when {
            !hasTotal -> ShelfrelicStage.Empty
            degraded -> ShelfrelicStage.Degraded
            else -> ShelfrelicStage.Ready
        }
    }

    private fun reject(): RelicState {
        lastMark = ShelfrelicMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): RelicState {
        val rarity = computeRarity()
        val locked = rarity > LOCK_THRESHOLD
        state = RelicState(
            spec = RelicSpec(relicCount = relic, totalCount = total),
            rarity = rarity,
            locked = locked,
        )
        return state
    }

    /** 珍稀度 = relic / total，钳到 [0, 1]（判据③）；total 钳后 ≥ 1，不除零。 */
    private fun computeRarity(): Float {
        val raw = relic.toFloat() / total.toFloat()
        return raw.coerceIn(0f, 1f)
    }
}
