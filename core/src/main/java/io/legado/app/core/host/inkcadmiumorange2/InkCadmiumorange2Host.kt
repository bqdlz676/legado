package io.legado.app.core.host.inkcadmiumorange2

import io.legado.app.core.host.inkcadmiumorange2.Cadmiumorange2Spec
import io.legado.app.core.host.inkcadmiumorange2.Cadmiumorange2State
import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Event
import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Mark
import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Stage
import io.legado.app.core.host.inkcadmiumorange2.InkCadmiumorange2Stats

/**
 * 镉橙（cadmium orange2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，装料 / 镉比钳制与发浊判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 镉比为浮点，非有限输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① charge 钳到 [0, 18]，越界计 clamped。
 * - ② cadmiumRatio 钳到 [0, 1]，非有限浮点进 Failed，计 invalid。
 * - ③ fiery = min(1, 装料/18×0.6 + 镉比×0.4)，钳到 [0,1]。
 * - ④ cadmiumRatio > 0.87f 时 muddy=true，计 muddy（0.87 不判）。
 * - ⑤ 未设装料时镉比动作被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（有 clamped / muddy）/ Empty（未设装料）/ Failed。
 *
 * 二阶口径：muddy 由第二字段镉比决定；首字段刚设、镉比仍是默认值时不回读发浊，
 * 只在镉比 setter 成功后置位（防 W586 式误判）。
 */
class InkCadmiumorange2Host {

    private companion object {
        /** 装料下限（判据①）。 */
        const val CHARGE_MIN = 0

        /** 装料上限（判据①）。 */
        const val CHARGE_MAX = 18

        /** 镉比下限（判据②）。 */
        const val CADMIUM_MIN = 0f

        /** 镉比上限（判据②）。 */
        const val CADMIUM_MAX = 1f

        /** 发浊阈值：镉比严格大于此值判 muddy（判据④）。 */
        const val MUDDY_ABOVE = 0.87f

        /** 装料折合炽橙调权重（判据③）。 */
        const val WEIGHT_CHARGE = 0.6f

        /** 镉比折合炽橙调权重（判据③）。 */
        const val WEIGHT_CADMIUM = 0.4f

        /** 装料归一满量程（判据③）。 */
        const val CHARGE_FULL = 18f
    }

    /** 当前镉橙快照（不可变，外部只读）；未设装料时规格为钳制下限。 */
    var state: Cadmiumorange2State = Cadmiumorange2State(
        spec = Cadmiumorange2Spec(charge = CHARGE_MIN, cadmiumRatio = CADMIUM_MIN),
        fiery = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkcadmiumorange2Stage = Inkcadmiumorange2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkcadmiumorange2Mark = Inkcadmiumorange2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkCadmiumorange2Stats = InkCadmiumorange2Stats.Empty
        private set

    /** 装料是否已设置；未设置落 Empty（判据⑥）。 */
    private var chargeSet: Boolean = false

    /** 当前归一后的装料。 */
    private var charge: Int = CHARGE_MIN

    /** 镉比是否已设置；未设置不回读发浊（二阶口径）。 */
    private var cadmiumSet: Boolean = false

    /** 当前归一后的镉比。 */
    private var cadmium: Float = CADMIUM_MIN

    /** 当前炽橙调。 */
    private var fiery: Float = 0f

    /** 当前是否发浊。 */
    private var muddy: Boolean = false

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkcadmiumorange2Event): Cadmiumorange2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkcadmiumorange2Event.SetCharge -> onSetCharge(event.n)
            is Inkcadmiumorange2Event.SetCadmium -> onSetCadmium(event.v)
            Inkcadmiumorange2Event.Reset -> onReset()
        }
    }

    private fun onSetCharge(n: Int): Cadmiumorange2State {
        if (stage == Inkcadmiumorange2Stage.Failed) {
            return reject()
        }
        val clamped = n < CHARGE_MIN || n > CHARGE_MAX
        val chargeClamped = n.coerceIn(CHARGE_MIN, CHARGE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (chargeSet && chargeClamped == charge && cadmium == this.cadmium) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcadmiumorange2Mark.IDEMPOTENT
            return publish()
        }

        charge = chargeClamped
        chargeSet = true
        recompute()
        val wasMuddy = muddy
        val muddyNow = cadmiumSet && cadmium > MUDDY_ABOVE
        muddy = muddyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddyNow) {
            degraded = true
            if (!wasMuddy) {
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
            }
        }
        lastMark = when {
            muddyNow -> Inkcadmiumorange2Mark.MUDDY
            clamped -> Inkcadmiumorange2Mark.CLAMPED
            else -> Inkcadmiumorange2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCadmium(v: Float): Cadmiumorange2State {
        if (stage == Inkcadmiumorange2Stage.Failed) {
            return reject()
        }
        // 判据⑤：未设装料时镉比动作被拒，快照保持空态。
        if (!chargeSet) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("镉比含非有限浮点：$v")
            return state
        }

        val clamped = v < CADMIUM_MIN || v > CADMIUM_MAX
        val cadmiumClamped = v.coerceIn(CADMIUM_MIN, CADMIUM_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (chargeSet && cadmiumSet && cadmiumClamped == cadmium && charge == this.charge) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcadmiumorange2Mark.IDEMPOTENT
            return publish()
        }

        cadmium = cadmiumClamped
        cadmiumSet = true
        recompute()
        val wasMuddy = muddy
        val muddyNow = cadmium > MUDDY_ABOVE
        muddy = muddyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddyNow) {
            degraded = true
            if (!wasMuddy) {
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
            }
        }
        lastMark = when {
            muddyNow -> Inkcadmiumorange2Mark.MUDDY
            clamped -> Inkcadmiumorange2Mark.CLAMPED
            else -> Inkcadmiumorange2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 炽橙调 = 装料/18×0.6 + 镉比×0.4，钳到 [0,1]；发浊 = 镉比已设且 > 0.87（判据③④）。 */
    private fun recompute() {
        val chargePart = charge.toFloat() / CHARGE_FULL * WEIGHT_CHARGE
        val cadmiumPart = cadmium * WEIGHT_CADMIUM
        fiery = minOf(1f, chargePart + cadmiumPart).coerceIn(0f, 1f)
    }

    private fun onReset(): Cadmiumorange2State {
        chargeSet = false
        cadmiumSet = false
        charge = CHARGE_MIN
        cadmium = CADMIUM_MIN
        fiery = 0f
        muddy = false
        degraded = false
        stage = Inkcadmiumorange2Stage.Empty
        reason = null
        lastMark = Inkcadmiumorange2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkcadmiumorange2Stage.Failed) {
            return
        }
        stage = when {
            !chargeSet -> Inkcadmiumorange2Stage.Empty
            degraded -> Inkcadmiumorange2Stage.Degraded
            else -> Inkcadmiumorange2Stage.Ready
        }
    }

    private fun reject(): Cadmiumorange2State {
        lastMark = Inkcadmiumorange2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkcadmiumorange2Stage.Failed
        lastMark = Inkcadmiumorange2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Cadmiumorange2State {
        state = Cadmiumorange2State(
            spec = Cadmiumorange2Spec(charge = charge, cadmiumRatio = cadmium),
            fiery = fiery,
            muddy = muddy,
        )
        return state
    }
}
