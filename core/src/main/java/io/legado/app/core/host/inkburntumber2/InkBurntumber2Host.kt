package io.legado.app.core.host.inkburntumber2

import kotlin.math.min

import io.legado.app.core.host.inkburntumber2.Burntumber2Spec
import io.legado.app.core.host.inkburntumber2.Burntumber2State
import io.legado.app.core.host.inkburntumber2.Inkburntumber2Event
import io.legado.app.core.host.inkburntumber2.Inkburntumber2Mark
import io.legado.app.core.host.inkburntumber2.Inkburntumber2Stage
import io.legado.app.core.host.inkburntumber2.InkBurntumber2Stats

/**
 * 熟赭土状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，焙烧 / 锰比钳制与
 * 发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① roast 钳到 [0, 20]，越界计 clamped。
 * - ② manganeseRatio 钳到 [0, 1]，越界计 clamped；未设焙烧时 SetManganese 拒入。
 * - ③ toffee = 焙烧/20×0.65 + 锰比×0.35，取 min(1) 后钳到 [0,1]。
 * - ④ manganeseRatio < 0.2 时 ashy=true，计 ashy（0.2 不判）。
 * - ⑤ 非有限浮点（NaN / Inf）落 Failed，计 INVALID。
 * - ⑥ 同焙烧 / 同锰比重复下发幂等，计 idempotent，不改状态。
 */
class InkBurntumber2Host {

    private companion object {
        /** 焙烧度下限（判据①）。 */
        const val ROAST_MIN = 0

        /** 焙烧度上限（判据①）。 */
        const val ROAST_MAX = 20

        /** 锰比下限（判据②）。 */
        const val MANG_MIN = 0f

        /** 锰比上限（判据②）。 */
        const val MANG_MAX = 1f

        /** 发灰阈值：锰比严格小于此值判 ashy（判据④）。 */
        const val ASHY_BELOW = 0.2f

        /** 焙烧折合太妃调权重（判据③）。 */
        const val WEIGHT_ROAST = 0.65f

        /** 锰比折合太妃调权重（判据③）。 */
        const val WEIGHT_MANG = 0.35f
    }

    /** 当前赭土快照（不可变，外部只读）；未设焙烧时规格为零值。 */
    var state: Burntumber2State = Burntumber2State(
        spec = Burntumber2Spec(roast = 0, manganeseRatio = 0f),
        toffee = 0f,
        ashy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkburntumber2Stage = Inkburntumber2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkburntumber2Mark = Inkburntumber2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkBurntumber2Stats = InkBurntumber2Stats.Empty
        private set

    /** 当前焙烧度；null 表示未设焙烧（Empty）。 */
    private var roast: Int? = null

    /** 当前锰比（判据②）。 */
    private var manganese: Float = 0f

    /** 是否已设过焙烧；未设落 Empty（判据⑥）。 */
    private var roastSet: Boolean = false

    /** 锰比是否已设过；发灰守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var manganeseSet: Boolean = false

    /** 降级置位：发生过 clamped / ashy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkburntumber2Event): Burntumber2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkburntumber2Event.SetRoast -> onSetRoast(event.n)
            is Inkburntumber2Event.SetManganese -> onSetManganese(event.v)
            is Inkburntumber2Event.Reset -> onReset()
        }
    }

    private fun onSetRoast(raw: Int): Burntumber2State {
        if (stage == Inkburntumber2Stage.Failed) {
            return reject()
        }
        val stored = roast
        if (roastSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkburntumber2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROAST_MIN || raw > ROAST_MAX
        roast = raw.coerceIn(ROAST_MIN, ROAST_MAX)
        roastSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkburntumber2Mark.CLAMPED else Inkburntumber2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetManganese(raw: Float): Burntumber2State {
        if (stage == Inkburntumber2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("锰比含非有限浮点值：$raw")
            return state
        }
        // 判据②：锰比须后于焙烧设置；未设焙烧先下发锰比，拒入不改状态。
        if (!roastSet) {
            return reject()
        }
        if (manganeseSet && raw == manganese) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkburntumber2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < MANG_MIN || raw > MANG_MAX
        manganese = raw.coerceIn(MANG_MIN, MANG_MAX)
        manganeseSet = true
        val ashy = manganese < ASHY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (ashy) {
            degraded = true
            stats = stats.copy(ashyCount = stats.ashyCount + 1)
        }
        lastMark = when {
            ashy -> Inkburntumber2Mark.ASHY
            clamped -> Inkburntumber2Mark.CLAMPED
            else -> Inkburntumber2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Burntumber2State {
        roast = null
        manganese = 0f
        roastSet = false
        manganeseSet = false
        degraded = false
        reason = null
        stage = Inkburntumber2Stage.Empty
        lastMark = Inkburntumber2Mark.PLAIN
        return publish()
    }

    /** 太妃调：焙烧/20×0.65 + 锰比×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun toffeeOf(): Float {
        val roastPart = (roast ?: 0).toFloat() / ROAST_MAX.toFloat() * WEIGHT_ROAST
        val mangPart = manganese * WEIGHT_MANG
        val raw = min(1f, roastPart + mangPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发灰：锰比严格小于 0.2，且锰比确已设置（判据④）。 */
    private fun ashyOf(): Boolean = manganeseSet && manganese < ASHY_BELOW

    private fun refreshStage() {
        if (stage == Inkburntumber2Stage.Failed) {
            return
        }
        stage = when {
            !roastSet -> Inkburntumber2Stage.Empty
            degraded -> Inkburntumber2Stage.Degraded
            else -> Inkburntumber2Stage.Ready
        }
    }

    private fun reject(): Burntumber2State {
        lastMark = Inkburntumber2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkburntumber2Stage.Failed
        lastMark = Inkburntumber2Mark.INVALID
    }

    private fun publish(): Burntumber2State {
        val spec = Burntumber2Spec(roast = roast ?: 0, manganeseRatio = manganese)
        state = Burntumber2State(spec = spec, toffee = toffeeOf(), ashy = ashyOf())
        return state
    }
}
