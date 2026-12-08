package io.legado.app.core.host.inkdutchpink2

import kotlin.math.min

import io.legado.app.core.host.inkdutchpink2.Dutchpink2Spec
import io.legado.app.core.host.inkdutchpink2.Dutchpink2State
import io.legado.app.core.host.inkdutchpink2.Inkdutchpink2Event
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Mark
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Stage
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Stats

/**
 * 荷兰粉（dutch pink）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，粉份 / 色淀比钳制与玫粉折算、粗糙判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① powder 钳到 [0, 17]，越界计 clamped。
 * - ② lakesRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed 计 INVALID。
 * - ③ rose = 粉份/17×0.6 + 色淀比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ lakesRatio < 0.22f 时 gritty=true，计 gritty（0.22 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / gritty）/ Empty（未设粉份）/ Failed；未设粉份时色淀比动作被拒。
 */
class InkDutchpink2Host {

    private companion object {
        /** 粉份下限（判据①）。 */
        const val POWDER_MIN = 0

        /** 粉份上限（判据①）。 */
        const val POWDER_MAX = 17

        /** 色淀比下限（判据②）。 */
        const val LAKES_MIN = 0f

        /** 色淀比上限（判据②）。 */
        const val LAKES_MAX = 1f

        /** 粗糙闸门：色淀比严格小于此值判 gritty（判据④）。 */
        const val GRITTY_BELOW = 0.22f

        /** 粉份折合玫粉调权重（判据③）。 */
        const val WEIGHT_POWDER = 0.6f

        /** 色淀比折合玫粉调权重（判据③）。 */
        const val WEIGHT_LAKES = 0.4f

        /** 粉份归一分母（判据③）。 */
        const val POWDER_NORM = 17f

        /** 玫粉调归一上限（判据③）。 */
        const val ROSE_MAX = 1f
    }

    /** 当前荷兰粉快照（不可变，外部只读）；未设粉份时规格为零值。 */
    var state: Dutchpink2State = Dutchpink2State(
        spec = Dutchpink2Spec(powder = 0, lakesRatio = 0f),
        rose = 0f,
        gritty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkDutchpink2Stage = InkDutchpink2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkDutchpink2Mark = InkDutchpink2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkDutchpink2Stats = InkDutchpink2Stats.Empty
        private set

    /** 当前归一后的粉份。 */
    private var powder: Int = 0

    /** 粉份是否已设置；未设置落 Empty（判据⑥）。 */
    private var powderSet: Boolean = false

    /** 当前归一后的色淀比。 */
    private var lakes: Float = 0f

    /** 色淀比是否已设置；未设置前不触发玫粉折算与粗糙判定（边界守卫）。 */
    private var lakesSet: Boolean = false

    /** 当前玫粉调折算值。 */
    private var rose: Float = 0f

    /** 当前是否粗糙。 */
    private var gritty: Boolean = false

    /** 降级置位：发生过 clamped / gritty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkdutchpink2Event): Dutchpink2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkdutchpink2Event.SetPowder -> onSetPowder(event.n)
            is Inkdutchpink2Event.SetLakes -> onSetLakes(event.v)
            Inkdutchpink2Event.Reset -> onReset()
        }
    }

    private fun onSetPowder(n: Int): Dutchpink2State {
        if (stage == InkDutchpink2Stage.Failed) {
            return reject()
        }
        val clamped = n < POWDER_MIN || n > POWDER_MAX
        val powderClamped = n.coerceIn(POWDER_MIN, POWDER_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (powderSet && powder == powderClamped && lakes == this.lakes) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkDutchpink2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        powder = powderClamped
        powderSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            stats = stats.copy(grittyCount = stats.grittyCount + 1)
        }
        lastMark = when {
            gritty -> InkDutchpink2Mark.GRITTY
            clamped -> InkDutchpink2Mark.CLAMPED
            else -> InkDutchpink2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLakes(v: Float): Dutchpink2State {
        if (stage == InkDutchpink2Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("色淀比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设粉份时色淀比动作被拒，快照保持空态。
        if (!powderSet) {
            return reject()
        }
        val clamped = v < LAKES_MIN || v > LAKES_MAX
        val lakesClamped = v.coerceIn(LAKES_MIN, LAKES_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (lakesSet && lakes == lakesClamped && powder == this.powder) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkDutchpink2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        lakes = lakesClamped
        lakesSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            stats = stats.copy(grittyCount = stats.grittyCount + 1)
        }
        lastMark = when {
            gritty -> InkDutchpink2Mark.GRITTY
            clamped -> InkDutchpink2Mark.CLAMPED
            else -> InkDutchpink2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 玫粉调 = min(1, 粉份/17×0.6 + 色淀比×0.4)；粗糙 = 色淀比 < 0.22f（判据③④）。 */
    private fun recompute() {
        if (!powderSet) {
            rose = 0f
            gritty = false
            return
        }
        // W586 教训：第二字段未设前不回读粗糙判定，避免拿默认值误判。
        if (!lakesSet) {
            rose = 0f
            gritty = false
            return
        }
        val powderPart = powder.toFloat() / POWDER_NORM * WEIGHT_POWDER
        val lakesPart = lakes * WEIGHT_LAKES
        val raw = powderPart + lakesPart
        rose = min(ROSE_MAX, raw).coerceIn(0f, ROSE_MAX)
        gritty = lakes < GRITTY_BELOW
    }

    private fun onReset(): Dutchpink2State {
        powder = 0
        powderSet = false
        lakes = 0f
        lakesSet = false
        rose = 0f
        gritty = false
        degraded = false
        stage = InkDutchpink2Stage.Empty
        reason = null
        lastMark = InkDutchpink2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkDutchpink2Stage.Failed) {
            return
        }
        stage = when {
            !powderSet -> InkDutchpink2Stage.Empty
            degraded -> InkDutchpink2Stage.Degraded
            else -> InkDutchpink2Stage.Ready
        }
    }

    private fun reject(): Dutchpink2State {
        lastMark = InkDutchpink2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkDutchpink2Stage.Failed
        lastMark = InkDutchpink2Mark.INVALID
    }

    private fun publish(): Dutchpink2State {
        state = Dutchpink2State(
            spec = Dutchpink2Spec(powder = powder, lakesRatio = lakes),
            rose = rose,
            gritty = gritty,
        )
        return state
    }
}
