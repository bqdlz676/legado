package io.legado.app.core.host.inkpalesienna

import kotlin.math.min

import io.legado.app.core.host.inkpalesienna.InkpalesiennaEvent
import io.legado.app.core.host.inkpalesienna.InkpalesiennaMark
import io.legado.app.core.host.inkpalesienna.InkpalesiennaStage
import io.legado.app.core.host.inkpalesienna.InkPalesiennaStats
import io.legado.app.core.host.inkpalesienna.PalesiennaSpec
import io.legado.app.core.host.inkpalesienna.PalesiennaState

/**
 * 淡赭配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，砂份 / 铁比钳制与
 * 粗糙判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sand 钳到 [0, 18]，越界计 clamped。
 * - ② ironRatio 钳到 [0, 1]，越界计 clamped；未设砂份时 SetIron 拒入。
 * - ③ buff = 砂份/18×0.6 + 铁比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ ironRatio < 0.2 时 gritty=true，计 gritty（0.2 不判）。
 * - ⑤ 非有限浮点（NaN / ±Inf）落 Failed，计 INVALID。
 * - ⑥ 同砂份 / 同铁比重复下发幂等，计 idempotent，不改状态；四态 Ready / Degraded / Empty / Failed。
 */
class InkPalesiennaHost {

    private companion object {
        /** 砂份下限（判据①）。 */
        const val SAND_MIN = 0

        /** 砂份上限（判据①）。 */
        const val SAND_MAX = 18

        /** 铁比下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁比上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 粗糙阈值：铁比严格小于此值判 gritty（判据④）。 */
        const val GRITTY_BELOW = 0.2f

        /** 砂份折合浅褐调权重（判据③）。 */
        const val WEIGHT_SAND = 0.6f

        /** 铁比折合浅褐调权重（判据③）。 */
        const val WEIGHT_IRON = 0.4f
    }

    /** 当前赭土快照（不可变，外部只读）；未设砂份时规格为零值。 */
    var state: PalesiennaState = PalesiennaState(
        spec = PalesiennaSpec(sand = 0, ironRatio = 0f),
        buff = 0f,
        gritty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpalesiennaStage = InkpalesiennaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpalesiennaMark = InkpalesiennaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkPalesiennaStats = InkPalesiennaStats.Empty
        private set

    /** 当前砂份；null 表示未设砂份（Empty）。 */
    private var sand: Int? = null

    /** 当前铁比（判据②）。 */
    private var iron: Float = 0f

    /** 是否已设过砂份；未设落 Empty（判据⑥）。 */
    private var sandSet: Boolean = false

    /** 铁比是否已设过；粗糙守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var ironSet: Boolean = false

    /** 降级置位：发生过 clamped / gritty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpalesiennaEvent): PalesiennaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpalesiennaEvent.SetSand -> onSetSand(event.n)
            is InkpalesiennaEvent.SetIron -> onSetIron(event.v)
            is InkpalesiennaEvent.Reset -> onReset()
        }
    }

    private fun onSetSand(raw: Int): PalesiennaState {
        if (stage == InkpalesiennaStage.Failed) {
            return reject()
        }
        val stored = sand
        if (sandSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalesiennaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SAND_MIN || raw > SAND_MAX
        sand = raw.coerceIn(SAND_MIN, SAND_MAX)
        sandSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkpalesiennaMark.CLAMPED else InkpalesiennaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(raw: Float): PalesiennaState {
        if (stage == InkpalesiennaStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("铁比含非有限浮点值：$raw")
            return state
        }
        // 判据②：铁比须后于砂份设置；未设砂份先下发铁比，拒入不改状态。
        if (!sandSet) {
            return reject()
        }
        if (ironSet && raw == iron) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalesiennaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < IRON_MIN || raw > IRON_MAX
        iron = raw.coerceIn(IRON_MIN, IRON_MAX)
        ironSet = true
        val gritty = iron < GRITTY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            stats = stats.copy(grittyCount = stats.grittyCount + 1)
        }
        lastMark = when {
            gritty -> InkpalesiennaMark.GRITTY
            clamped -> InkpalesiennaMark.CLAMPED
            else -> InkpalesiennaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalesiennaState {
        sand = null
        iron = 0f
        sandSet = false
        ironSet = false
        degraded = false
        reason = null
        stage = InkpalesiennaStage.Empty
        lastMark = InkpalesiennaMark.PLAIN
        return publish()
    }

    /** 浅褐调：砂份/18×0.6 + 铁比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun buffOf(): Float {
        val sandPart = (sand ?: 0).toFloat() / SAND_MAX.toFloat() * WEIGHT_SAND
        val ironPart = iron * WEIGHT_IRON
        val raw = min(1f, sandPart + ironPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 粗糙：铁比严格小于 0.2，且铁比确已设置（判据④）。 */
    private fun grittyOf(): Boolean = ironSet && iron < GRITTY_BELOW

    private fun refreshStage() {
        if (stage == InkpalesiennaStage.Failed) {
            return
        }
        stage = when {
            !sandSet -> InkpalesiennaStage.Empty
            degraded -> InkpalesiennaStage.Degraded
            else -> InkpalesiennaStage.Ready
        }
    }

    private fun reject(): PalesiennaState {
        lastMark = InkpalesiennaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkpalesiennaStage.Failed
        lastMark = InkpalesiennaMark.INVALID
    }

    private fun publish(): PalesiennaState {
        val spec = PalesiennaSpec(sand = sand ?: 0, ironRatio = iron)
        state = PalesiennaState(spec = spec, buff = buffOf(), gritty = grittyOf())
        return state
    }
}
