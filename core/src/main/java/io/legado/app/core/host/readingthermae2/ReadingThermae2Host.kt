package io.legado.app.core.host.readingthermae2

import io.legado.app.core.host.readingthermae2.Readingthermae2Event
import io.legado.app.core.host.readingthermae2.Readingthermae2Mark
import io.legado.app.core.host.readingthermae2.Readingthermae2Stage
import io.legado.app.core.host.readingthermae2.ReadingThermae2Stats
import io.legado.app.core.host.readingthermae2.Thermae2Spec
import io.legado.app.core.host.readingthermae2.Thermae2State
import kotlin.math.min

/**
 * 浴场状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，池数 / 厅宽钳制与
 * 寒冷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pools 钳到 [2, 8]，越界计 clamped。
 * - ② hallMm 钳到 [1500, 7000]，越界计 clamped；未设池数时 SetHall 拒入。
 * - ③ steam = 池数/8×0.4 + 厅宽/7000×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ hallMm < 2200 时 chilly=true，计 chilly（2200 不判）。
 * - ⑤ 同池数 / 同厅宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / chilly）/ Empty（未设池数）/ Failed。
 */
class ReadingThermae2Host {

    private companion object {
        /** 池数下限（判据①）。 */
        const val POOL_MIN = 2

        /** 池数上限（判据①）。 */
        const val POOL_MAX = 8

        /** 厅宽下限毫米（判据②）。 */
        const val HALL_MIN = 1500

        /** 厅宽上限毫米（判据②）。 */
        const val HALL_MAX = 7000

        /** 寒冷阈值：厅宽严格小于此值判 chilly（判据④）。 */
        const val CHILLY_BELOW = 2200

        /** 池数折合氤氲感权重（判据③）。 */
        const val WEIGHT_POOL = 0.4f

        /** 厅宽折合氤氲感权重（判据③）。 */
        const val WEIGHT_HALL = 0.6f
    }

    /** 当前浴场快照（不可变，外部只读）；未设池数时规格为零值。 */
    var state: Thermae2State = Thermae2State(
        spec = Thermae2Spec(pools = 0, hallMm = 0),
        steam = 0f,
        chilly = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingthermae2Stage = Readingthermae2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingthermae2Mark = Readingthermae2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingThermae2Stats = ReadingThermae2Stats.Empty
        private set

    /** 当前池数；null 表示未设池数（Empty）。 */
    private var pools: Int? = null

    /** 当前厅宽毫米（判据②）。 */
    private var hallMm: Int = 0

    /** 是否已设过池数；未设落 Empty（判据⑥）。 */
    private var poolsSet: Boolean = false

    /** 厅宽是否已设过；寒冷守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var hallSet: Boolean = false

    /** 降级置位：发生过 clamped / chilly 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingthermae2Event): Thermae2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingthermae2Event.SetPools -> onSetPools(event.n)
            is Readingthermae2Event.SetHall -> onSetHall(event.mm)
            is Readingthermae2Event.Reset -> onReset()
        }
    }

    private fun onSetPools(raw: Int): Thermae2State {
        if (stage == Readingthermae2Stage.Failed) {
            return reject()
        }
        val stored = pools
        if (poolsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingthermae2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < POOL_MIN || raw > POOL_MAX
        pools = raw.coerceIn(POOL_MIN, POOL_MAX)
        poolsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingthermae2Mark.CLAMPED else Readingthermae2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHall(raw: Int): Thermae2State {
        if (stage == Readingthermae2Stage.Failed) {
            return reject()
        }
        // 判据②：厅宽须后于池数设置；未设池数先下发厅宽，拒入不改状态。
        if (!poolsSet) {
            return reject()
        }
        if (hallSet && raw == hallMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingthermae2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < HALL_MIN || raw > HALL_MAX
        hallMm = raw.coerceIn(HALL_MIN, HALL_MAX)
        hallSet = true
        val chilly = hallMm < CHILLY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chilly) {
            degraded = true
            stats = stats.copy(chillyCount = stats.chillyCount + 1)
        }
        lastMark = when {
            chilly -> Readingthermae2Mark.CHILLY
            clamped -> Readingthermae2Mark.CLAMPED
            else -> Readingthermae2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Thermae2State {
        pools = null
        hallMm = 0
        poolsSet = false
        hallSet = false
        degraded = false
        reason = null
        stage = Readingthermae2Stage.Empty
        lastMark = Readingthermae2Mark.PLAIN
        return publish()
    }

    /** 氤氲感：池数/8×0.4 + 厅宽/7000×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun steamOf(): Float {
        val poolPart = (pools ?: 0).toFloat() / 8f * WEIGHT_POOL
        val hallPart = hallMm.toFloat() / 7000f * WEIGHT_HALL
        val raw = min(1f, poolPart + hallPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 寒冷：厅宽严格小于 2200，且厅宽确已设置（判据④）。 */
    private fun chillyOf(): Boolean = hallSet && hallMm < CHILLY_BELOW

    private fun refreshStage() {
        if (stage == Readingthermae2Stage.Failed) {
            return
        }
        stage = when {
            !poolsSet -> Readingthermae2Stage.Empty
            degraded -> Readingthermae2Stage.Degraded
            else -> Readingthermae2Stage.Ready
        }
    }

    private fun reject(): Thermae2State {
        lastMark = Readingthermae2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingthermae2Stage.Failed
        lastMark = Readingthermae2Mark.INVALID
    }

    private fun publish(): Thermae2State {
        val spec = Thermae2Spec(pools = pools ?: 0, hallMm = hallMm)
        state = Thermae2State(spec = spec, steam = steamOf(), chilly = chillyOf())
        return state
    }
}
