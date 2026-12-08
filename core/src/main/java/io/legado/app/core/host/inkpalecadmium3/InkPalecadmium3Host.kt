package io.legado.app.core.host.inkpalecadmium3

import kotlin.math.min

import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Event
import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Mark
import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Stage
import io.legado.app.core.host.inkpalecadmium3.InkPalecadmium3Stats
import io.legado.app.core.host.inkpalecadmium3.Palecadmium3Spec
import io.legado.app.core.host.inkpalecadmium3.Palecadmium3State

/**
 * 淡镉黄状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，装料 / 镉比钳制、
 * 柠黄调折算与浮粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① charge 钳到 [0, 14]，越界计 clamped。
 * - ② cadmiumRatio 钳到 [0, 1]；NaN / 无穷大校验落 Failed 计 INVALID。
 * - ③ lemon = min(1, 装料/14×0.65 + 镉比×0.35)，再钳到 [0,1]。
 * - ④ cadmiumRatio < 0.22 时 powdery=true，计 powdery（0.22 不判）。
 * - ⑤ 同装料 / 镉比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / powdery）/ Empty（未设装料）/ Failed。
 */
class InkPalecadmium3Host {

    private companion object {
        /** 装料份数下限（判据①）。 */
        const val CHARGE_MIN = 0

        /** 装料份数上限（判据①）。 */
        const val CHARGE_MAX = 14

        /** 装料归一基准：14 份时装料项为 1（判据③）。 */
        const val CHARGE_BASE = 14f

        /** 装料项权重（判据③）。 */
        const val CHARGE_WEIGHT = 0.65f

        /** 镉比下限（判据②）。 */
        const val CAD_MIN = 0f

        /** 镉比上限（判据②）。 */
        const val CAD_MAX = 1f

        /** 镉比项权重（判据③）。 */
        const val CAD_WEIGHT = 0.35f

        /** 浮粉闸门：镉比严格小于此值判 powdery（判据④）。 */
        const val POWDERY_BELOW = 0.22f

        /** 柠黄调下限（判据③）。 */
        const val LEMON_MIN = 0f

        /** 柠黄调上限（判据③）。 */
        const val LEMON_MAX = 1f
    }

    /** 当前淡镉黄快照（不可变，外部只读）；未设装料时规格为零值。 */
    var state: Palecadmium3State = Palecadmium3State(
        spec = Palecadmium3Spec(charge = CHARGE_MIN, cadmiumRatio = CAD_MIN),
        lemon = 0f,
        powdery = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkpalecadmium3Stage = Inkpalecadmium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkpalecadmium3Mark = Inkpalecadmium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkPalecadmium3Stats = InkPalecadmium3Stats.Empty
        private set

    /** 当前装料份数（已钳制）。 */
    private var charge: Int = CHARGE_MIN

    /** 当前镉比（已钳制）。 */
    private var cadmium: Float = CAD_MIN

    /** 是否已设装料（判据⑥ Empty 口径）。 */
    private var chargeKnown: Boolean = false

    /** 是否已设镉比；未设前不触发浮粉回读，避免空数据误报。 */
    private var cadmiumKnown: Boolean = false

    /** 当前浮粉标记（快照回读）。 */
    private var powdery: Boolean = false

    /** 当前柠黄调（快照回读）。 */
    private var lemon: Float = 0f

    /** 上一条原始装料份数；用于判据⑤幂等比对。 */
    private var rawCharge: Int? = null

    /** 上一条原始镉比；用于判据⑤幂等比对。 */
    private var rawCad: Float? = null

    /** 降级置位：发生过 clamped / powdery 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkpalecadmium3Event): Palecadmium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkpalecadmium3Event.SetCharge -> onSetCharge(event.n)
            is Inkpalecadmium3Event.SetCadmium -> onSetCadmium(event.v)
            Inkpalecadmium3Event.Reset -> onReset()
        }
    }

    private fun onSetCharge(n: Int): Palecadmium3State {
        if (stage == Inkpalecadmium3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且装料未变才幂等，早退不改状态，避免重复累加钳制 / 浮粉计数。
        val idempotent = rawCharge != null && rawCharge == n && cadmiumKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkpalecadmium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CHARGE_MIN || n > CHARGE_MAX
        charge = n.coerceIn(CHARGE_MIN, CHARGE_MAX)
        rawCharge = n
        chargeKnown = true

        recomputeLemon()
        // 浮粉由镉比决定：镉比未设前不回读，避免首字段刚设置、第二字段仍是默认值时误判。
        powdery = cadmiumKnown && cadmium < POWDERY_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkpalecadmium3Mark.CLAMPED
            }
            powdery -> {
                degraded = true
                stats = stats.copy(powderyCount = stats.powderyCount + 1)
                lastMark = Inkpalecadmium3Mark.POWDERY
            }
            else -> lastMark = Inkpalecadmium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCadmium(v: Float): Palecadmium3State {
        if (stage == Inkpalecadmium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设装料时镉比上报被拒，快照保持 Empty（镉比先于装料判 rejected）。
        if (!chargeKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("镉比含非有限浮点值：$v")
            return state
        }

        val idempotent = rawCharge != null && rawCad != null && rawCad == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkpalecadmium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < CAD_MIN || v > CAD_MAX
        cadmium = v.coerceIn(CAD_MIN, CAD_MAX)
        rawCad = v
        cadmiumKnown = true

        recomputeLemon()
        powdery = cadmium < POWDERY_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkpalecadmium3Mark.CLAMPED
            }
            powdery -> {
                degraded = true
                stats = stats.copy(powderyCount = stats.powderyCount + 1)
                lastMark = Inkpalecadmium3Mark.POWDERY
            }
            else -> lastMark = Inkpalecadmium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：柠黄调 = min(1, 装料/14×0.65 + 镉比×0.35)，再钳到 [0, 1]。 */
    private fun recomputeLemon() {
        val chargePart = charge.toFloat() / CHARGE_BASE * CHARGE_WEIGHT
        val cadPart = cadmium * CAD_WEIGHT
        val rawLemon = chargePart + cadPart
        lemon = min(LEMON_MAX, rawLemon.coerceIn(LEMON_MIN, LEMON_MAX))
    }

    private fun onReset(): Palecadmium3State {
        charge = CHARGE_MIN
        cadmium = CAD_MIN
        chargeKnown = false
        cadmiumKnown = false
        powdery = false
        lemon = 0f
        rawCharge = null
        rawCad = null
        degraded = false
        stage = Inkpalecadmium3Stage.Empty
        reason = null
        lastMark = Inkpalecadmium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkpalecadmium3Stage.Failed) {
            return
        }
        stage = when {
            !chargeKnown -> Inkpalecadmium3Stage.Empty
            degraded -> Inkpalecadmium3Stage.Degraded
            else -> Inkpalecadmium3Stage.Ready
        }
    }

    private fun reject(): Palecadmium3State {
        lastMark = Inkpalecadmium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkpalecadmium3Stage.Failed
        lastMark = Inkpalecadmium3Mark.INVALID
    }

    private fun publish(): Palecadmium3State {
        state = Palecadmium3State(
            spec = Palecadmium3Spec(charge = charge, cadmiumRatio = cadmium),
            lemon = lemon,
            powdery = powdery,
        )
        return state
    }
}
