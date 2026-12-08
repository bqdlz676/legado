package io.legado.app.core.host.readinggazophylacium

import io.legado.app.core.host.readinggazophylacium.GazophylaciumSpec
import io.legado.app.core.host.readinggazophylacium.GazophylaciumState
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumEvent
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumMark
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumStage
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumStats
import kotlin.math.min

/**
 * 藏宝室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜匣数 / 锁检次数钳制、
 * 安全度折算与失守判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chests 钳到 [1, 96]，越界计 clamped。
 * - ② lockChecks 钳到 [0, 16]，越界计 clamped。
 * - ③ safety = min(1, 柜匣/96×0.4 + 锁检/16×0.6)，钳到 [0, 1]。
 * - ④ lockChecks < 3 时 breached=true，计 breached。
 * - ⑤ 同柜匣同锁检幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / breached）/ Empty（未设柜匣）/ Failed。
 */
class ReadinggazophylaciumHost {

    private companion object {
        /** 柜匣数下限（判据①）。 */
        const val CHEST_MIN = 1

        /** 柜匣数上限（判据①）。 */
        const val CHEST_MAX = 96

        /** 锁检次数下限（判据②）。 */
        const val CHECK_MIN = 0

        /** 锁检次数上限（判据②）。 */
        const val CHECK_MAX = 16

        /** 柜匣数折算基准：96 匣时柜匣比为 1（判据③）。 */
        const val CHEST_DIV = 96f

        /** 锁检次数折算基准：16 次时锁检比为 1（判据③）。 */
        const val CHECK_DIV = 16f

        /** 柜匣数折算权重（判据③）。 */
        const val CHEST_WEIGHT = 0.4f

        /** 锁检次数折算权重（判据③）。 */
        const val CHECK_WEIGHT = 0.6f

        /** 安全度下限（判据③）。 */
        const val SAFETY_MIN = 0f

        /** 安全度上限（判据③）。 */
        const val SAFETY_MAX = 1f

        /** 失守阈值：锁检次数严格小于该值判失守（判据④）。 */
        const val BREACH_CHECK_GATE = 3
    }

    /** 当前藏宝室快照（不可变，外部只读）。 */
    var state: GazophylaciumState = GazophylaciumState(
        spec = GazophylaciumSpec(chests = 0, lockChecks = 0),
        safety = 0f,
        breached = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggazophylaciumStage = ReadinggazophylaciumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggazophylaciumMark = ReadinggazophylaciumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggazophylaciumStats = ReadinggazophylaciumStats.Empty
        private set

    /** 当前柜匣数（已钳制）。 */
    private var chests: Int = 0

    /** 当前锁检次数（已钳制）。 */
    private var lockChecks: Int = 0

    /** 是否已设柜匣数（判据⑥ Empty 口径）。 */
    private var chestKnown: Boolean = false

    /** 锁检次数是否已上报；失守判定需两维齐套（判据④）。 */
    private var checkSet: Boolean = false

    /** 当前失守标记（快照回读）。 */
    private var breached: Boolean = false

    /** 当前安全度（快照回读）。 */
    private var safety: Float = 0f

    /** 上一条原始柜匣数；用于判据⑤幂等比对。 */
    private var rawChest: Int? = null

    /** 上一条原始锁检次数；用于判据⑤幂等比对。 */
    private var rawCheck: Int? = null

    /** 降级置位：发生过 clamped / breached 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggazophylaciumEvent): GazophylaciumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggazophylaciumEvent.SetChests -> onSetChests(event.n)
            is ReadinggazophylaciumEvent.SetChecks -> onSetChecks(event.k)
            ReadinggazophylaciumEvent.Reset -> onReset()
        }
    }

    private fun onSetChests(n: Int): GazophylaciumState {
        if (stage == ReadinggazophylaciumStage.Failed) {
            return reject()
        }
        chestKnown = true

        val clamped = n < CHEST_MIN || n > CHEST_MAX
        val chestClamped = n.coerceIn(CHEST_MIN, CHEST_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等；守卫不要求次维先设，
        // 避免次维未设时重复钳制事件被误判成非幂等而重复计 clamped。
        val idempotent = chestKnown && rawChest != null && rawChest == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggazophylaciumMark.IDEMPOTENT
            return publish()
        }

        chests = chestClamped
        rawChest = n

        // 判据④：锁检未上报时不据默认零值判失守；齐套后按 false→true 跃迁落账一次。
        val wasBreached = breached
        recomputeSafety()
        val breachedNow = checkSet && lockChecks < BREACH_CHECK_GATE
        breached = breachedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (breachedNow) {
            degraded = true
            if (!wasBreached) {
                stats = stats.copy(breachedCount = stats.breachedCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadinggazophylaciumMark.CLAMPED
            breachedNow -> ReadinggazophylaciumMark.BREACHED
            else -> ReadinggazophylaciumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetChecks(k: Int): GazophylaciumState {
        if (stage == ReadinggazophylaciumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柜匣数时锁检上报被拒，快照保持 Empty。
        if (!chestKnown) {
            return reject()
        }

        val clamped = k < CHECK_MIN || k > CHECK_MAX
        val checkClamped = k.coerceIn(CHECK_MIN, CHECK_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等。
        val idempotent = checkSet && rawCheck != null && rawCheck == k
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggazophylaciumMark.IDEMPOTENT
            return publish()
        }

        lockChecks = checkClamped
        rawCheck = k
        checkSet = true

        // 判据④：只在 false→true 跃迁时落一次失守账，重复落定事件不重复累计。
        val wasBreached = breached
        recomputeSafety()
        val breachedNow = lockChecks < BREACH_CHECK_GATE
        breached = breachedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (breachedNow) {
            degraded = true
            if (!wasBreached) {
                stats = stats.copy(breachedCount = stats.breachedCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadinggazophylaciumMark.CLAMPED
            breachedNow -> ReadinggazophylaciumMark.BREACHED
            else -> ReadinggazophylaciumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GazophylaciumState {
        chests = 0
        lockChecks = 0
        chestKnown = false
        checkSet = false
        breached = false
        safety = 0f
        rawChest = null
        rawCheck = null
        degraded = false
        stage = ReadinggazophylaciumStage.Empty
        reason = null
        lastMark = ReadinggazophylaciumMark.PLAIN
        return publish()
    }

    /** 判据③：安全度 = min(1, 柜匣/96×0.4 + 锁检/16×0.6)，再钳到 [0, 1]。 */
    private fun recomputeSafety() {
        val chestPart = chests.toFloat() / CHEST_DIV * CHEST_WEIGHT
        val checkPart = lockChecks.toFloat() / CHECK_DIV * CHECK_WEIGHT
        val rawValue = chestPart + checkPart
        safety = min(1f, rawValue).coerceIn(SAFETY_MIN, SAFETY_MAX)
    }

    private fun refreshStage() {
        if (stage == ReadinggazophylaciumStage.Failed) {
            return
        }
        stage = when {
            !chestKnown -> ReadinggazophylaciumStage.Empty
            degraded -> ReadinggazophylaciumStage.Degraded
            else -> ReadinggazophylaciumStage.Ready
        }
    }

    private fun reject(): GazophylaciumState {
        lastMark = ReadinggazophylaciumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): GazophylaciumState {
        state = GazophylaciumState(
            spec = GazophylaciumSpec(chests = chests, lockChecks = lockChecks),
            safety = safety,
            breached = breached,
        )
        return state
    }
}
