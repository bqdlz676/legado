package io.legado.app.core.host.readingpinax2

import io.legado.app.core.host.readingpinax2.Pinax2Spec
import io.legado.app.core.host.readingpinax2.Pinax2State
import io.legado.app.core.host.readingpinax2.Readingpinax2Event
import io.legado.app.core.host.readingpinax2.Readingpinax2Mark
import io.legado.app.core.host.readingpinax2.Readingpinax2Stage
import io.legado.app.core.host.readingpinax2.Readingpinax2Stats

// 说明：类体属性初始化要用它，const 只能放顶层；这些常量仅此文件使用，故提为顶层 private const。
/** 版数下限（判据①）。 */
private const val TABLETS_MIN: Int = 1

/** 版数上限（判据①）。 */
private const val TABLETS_MAX: Int = 10

/** 版数折算基准：10 版时版数项为 0（判据③）。 */
private const val TABLETS_BASE: Float = 9f

/** 架宽下限（毫米，判据②）。 */
private const val RAIL_MIN: Int = 500

/** 架宽上限（毫米，判据②）。 */
private const val RAIL_MAX: Int = 2000

/** 架宽折算基准：2000mm 时架宽项为 1（判据③）。 */
private const val RAIL_BASE: Float = 2000f

/** 局促闸门：架宽严格小于此值判 cramped（判据④）。 */
private const val CRAMP_BELOW: Int = 700

/** 架宽项权重（判据③）。 */
private const val WEIGHT_RAIL: Float = 0.6f

/** 版数项权重（判据③）。 */
private const val WEIGHT_TABLETS: Float = 0.4f

/**
 * 版牍架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，版数 / 架宽钳制与
 * 顺手度 / 局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tablets 钳到 [1, 10]，越界计 clamped。
 * - ② railMm 钳到 [500, 2000]，越界计 clamped；未设版数时架宽上报被拒。
 * - ③ reach = 架宽/2000×0.6 + (10−版数)/9×0.4，取 min(1) 后钳 [0,1]。
 * - ④ railMm < 700 时 cramped=true，计 cramped（700 不判）。
 * - ⑤ 同版数 / 同架宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设版数）/ Failed。
 */
class Readingpinax2Host {

    /** 当前版牍架快照（不可变，外部只读）；未设版数时规格为下限零值。 */
    var state: Pinax2State = Pinax2State(
        spec = Pinax2Spec(tablets = TABLETS_MIN, railMm = RAIL_MIN),
        reach = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingpinax2Stage = Readingpinax2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingpinax2Mark = Readingpinax2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingpinax2Stats = Readingpinax2Stats.Empty
        private set

    /** 当前版数（已钳制）；null 表示未设版数（Empty）。 */
    private var tablets: Int? = null

    /** 当前架宽（已钳制）。 */
    private var rail: Int = RAIL_MIN

    /** 是否已设版数；未设落 Empty（判据⑥）。 */
    private var tabletsSet: Boolean = false

    /** 是否已设架宽；用于区分首次下发与同值幂等。 */
    private var railSet: Boolean = false

    /** 上一条原始版数；用于判据⑤幂等比对。 */
    private var rawTablets: Int? = null

    /** 上一条原始架宽；用于判据⑤幂等比对。 */
    private var rawRail: Int? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingpinax2Event): Pinax2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingpinax2Event.SetTablets -> onSetTablets(event.n)
            is Readingpinax2Event.SetRail -> onSetRail(event.mm)
            Readingpinax2Event.Reset -> onReset()
        }
    }

    private fun onSetTablets(raw: Int): Pinax2State {
        if (stage == Readingpinax2Stage.Failed) {
            return reject()
        }
        val stored = tablets
        if (tabletsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpinax2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TABLETS_MIN || raw > TABLETS_MAX
        tablets = raw.coerceIn(TABLETS_MIN, TABLETS_MAX)
        rawTablets = raw
        tabletsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingpinax2Mark.CLAMPED else Readingpinax2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRail(raw: Int): Pinax2State {
        if (stage == Readingpinax2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设版数时架宽上报被拒，快照保持 Empty。
        if (!tabletsSet) {
            return reject()
        }
        if (railSet && rawRail != null && raw == rawRail) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpinax2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < RAIL_MIN || raw > RAIL_MAX
        rail = raw.coerceIn(RAIL_MIN, RAIL_MAX)
        rawRail = raw
        railSet = true
        val cramped = crampedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> Readingpinax2Mark.CRAMPED
            clamped -> Readingpinax2Mark.CLAMPED
            else -> Readingpinax2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 顺手度：架宽/2000×0.6 + (10−版数)/9×0.4，取 min(1) 后钳 [0,1]（判据③）。 */
    private fun reachOf(): Float {
        val railPart = rail.toFloat() / RAIL_BASE * WEIGHT_RAIL
        val tabletsPart = (TABLETS_MAX - (tablets ?: TABLETS_MIN)).toFloat() / TABLETS_BASE * WEIGHT_TABLETS
        val raw = minOf(1f, railPart + tabletsPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 局促：架宽严格小于 700（判据④）。 */
    private fun crampedOf(): Boolean = rail < CRAMP_BELOW

    private fun onReset(): Pinax2State {
        tablets = null
        rail = RAIL_MIN
        tabletsSet = false
        railSet = false
        rawTablets = null
        rawRail = null
        degraded = false
        reason = null
        stage = Readingpinax2Stage.Empty
        lastMark = Readingpinax2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingpinax2Stage.Failed) {
            return
        }
        stage = when {
            !tabletsSet -> Readingpinax2Stage.Empty
            degraded -> Readingpinax2Stage.Degraded
            else -> Readingpinax2Stage.Ready
        }
    }

    private fun reject(): Pinax2State {
        lastMark = Readingpinax2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参全 Int，Failed/INVALID 路径不可达；保留私有收口与同族体例对称。
        reason = reasonText
        stage = Readingpinax2Stage.Failed
        lastMark = Readingpinax2Mark.INVALID
    }

    private fun publish(): Pinax2State {
        val spec = Pinax2Spec(tablets = tablets ?: TABLETS_MIN, railMm = rail)
        state = Pinax2State(spec = spec, reach = reachOf(), cramped = crampedOf())
        return state
    }
}
