package io.legado.app.core.host.readingapodyterium

import io.legado.app.core.host.readingapodyterium.ApodyteriumEvent
import io.legado.app.core.host.readingapodyterium.ApodyteriumMark
import io.legado.app.core.host.readingapodyterium.ApodyteriumStage
import io.legado.app.core.host.readingapodyterium.ApodyteriumSpec
import io.legado.app.core.host.readingapodyterium.ApodyteriumState
import io.legado.app.core.host.readingapodyterium.ReadingapodyteriumStats

/**
 * 更衣室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜数 / 凳长钳制与
 * 杂乱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lockers 钳到 [1, 12]，越界计 clamped。
 * - ② benchMm 钳到 [400, 2400]，越界计 clamped。
 * - ③ order = min(1, (12−柜数)/11×0.5 + 凳长/2400×0.5)，再钳到 [0,1]。
 * - ④ lockers > 9 时 cluttered=true，计 cluttered（9 不判）。
 * - ⑤ 同柜数 / 凳长重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/cluttered）/ Empty（未设柜数）/ Failed。
 */
class ReadingapodyteriumHost {

    private companion object {
        /** 柜数下限（判据①）。 */
        const val LOCKER_MIN = 1

        /** 柜数上限（判据①）。 */
        const val LOCKER_MAX = 12

        /** 凳长下限（判据②）。 */
        const val BENCH_MIN = 400

        /** 凳长上限（判据②）。 */
        const val BENCH_MAX = 2400

        /** 杂乱阈值：柜数严格大于此值判 cluttered（判据④）。 */
        const val CLUTTERED_ABOVE = 9

        /** 柜数折合秩序感权重（判据③）。 */
        const val WEIGHT_LOCKER = 0.5f

        /** 凳长折合秩序感权重（判据③）。 */
        const val WEIGHT_BENCH = 0.5f

        /** 柜数折算满额（判据③）。 */
        const val LOCKER_DENOM = 11f

        /** 凳长折算满额（判据③）。 */
        const val BENCH_DENOM = 2400f
    }

    /** 当前更衣室快照（不可变，外部只读）；未设柜数时规格为零值。 */
    var state: ApodyteriumState = ApodyteriumState(
        spec = ApodyteriumSpec(lockers = 0, benchMm = 0),
        order = 0f,
        cluttered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ApodyteriumStage = ApodyteriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ApodyteriumMark = ApodyteriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingapodyteriumStats = ReadingapodyteriumStats.Empty
        private set

    /** 当前柜数；null 表示未设柜数（Empty）。 */
    private var locker: Int? = null

    /** 当前凳长（判据②）。 */
    private var bench: Int = 0

    /** 是否已设过柜数；未设落 Empty（判据⑥）。 */
    private var lockerSet: Boolean = false

    /** 凳长是否已设过；用于区分首次下发与同值幂等。 */
    private var benchSet: Boolean = false

    /** 降级置位：发生过 clamped / cluttered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ApodyteriumEvent): ApodyteriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ApodyteriumEvent.SetLockers -> onSetLockers(event.n)
            is ApodyteriumEvent.SetBench -> onSetBench(event.mm)
            is ApodyteriumEvent.Reset -> onReset()
        }
    }

    private fun onSetLockers(raw: Int): ApodyteriumState {
        if (stage == ApodyteriumStage.Failed) {
            return reject()
        }
        val stored = locker
        if (lockerSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ApodyteriumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LOCKER_MIN || raw > LOCKER_MAX
        locker = raw.coerceIn(LOCKER_MIN, LOCKER_MAX)
        lockerSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (clutteredOf()) {
            degraded = true
            stats = stats.copy(clutteredCount = stats.clutteredCount + 1)
        }
        lastMark = when {
            clamped -> ApodyteriumMark.CLAMPED
            clutteredOf() -> ApodyteriumMark.CLUTTERED
            else -> ApodyteriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBench(raw: Int): ApodyteriumState {
        if (stage == ApodyteriumStage.Failed) {
            return reject()
        }
        if (!lockerSet) {
            return reject()
        }
        if (benchSet && raw == bench) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ApodyteriumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BENCH_MIN || raw > BENCH_MAX
        bench = raw.coerceIn(BENCH_MIN, BENCH_MAX)
        benchSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 杂乱由柜数闸门判定；凳长事件只回读标记，不重复累计杂乱计数。
        lastMark = when {
            clutteredOf() -> ApodyteriumMark.CLUTTERED
            clamped -> ApodyteriumMark.CLAMPED
            else -> ApodyteriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ApodyteriumState {
        locker = null
        bench = 0
        lockerSet = false
        benchSet = false
        degraded = false
        reason = null
        stage = ApodyteriumStage.Empty
        lastMark = ApodyteriumMark.PLAIN
        return publish()
    }

    /** 秩序感：(12−柜数)/11×0.5 + 凳长/2400×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun orderOf(): Float {
        if (!lockerSet) {
            return 0f
        }
        val lockerPart = (LOCKER_MAX - (locker ?: 0)).toFloat() / LOCKER_DENOM * WEIGHT_LOCKER
        val benchPart = bench.toFloat() / BENCH_DENOM * WEIGHT_BENCH
        val raw = minOf(1f, lockerPart + benchPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 杂乱：柜数严格大于 9（判据④）。 */
    private fun clutteredOf(): Boolean = (locker ?: 0) > CLUTTERED_ABOVE

    private fun refreshStage() {
        if (stage == ApodyteriumStage.Failed) {
            return
        }
        stage = when {
            !lockerSet -> ApodyteriumStage.Empty
            degraded -> ApodyteriumStage.Degraded
            else -> ApodyteriumStage.Ready
        }
    }

    private fun reject(): ApodyteriumState {
        lastMark = ApodyteriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ApodyteriumStage.Failed
        lastMark = ApodyteriumMark.INVALID
    }

    private fun publish(): ApodyteriumState {
        val spec = ApodyteriumSpec(lockers = locker ?: 0, benchMm = bench)
        state = ApodyteriumState(spec = spec, order = orderOf(), cluttered = clutteredOf())
        return state
    }
}
