package io.legado.app.core.host.inkindigo3

import kotlin.math.min

import io.legado.app.core.host.inkindigo3.Indigo3Spec
import io.legado.app.core.host.inkindigo3.Indigo3State
import io.legado.app.core.host.inkindigo3.InkIndigo3Mark
import io.legado.app.core.host.inkindigo3.InkIndigo3Stage
import io.legado.app.core.host.inkindigo3.InkIndigo3Stats
import io.legado.app.core.host.inkindigo3.Inkindigo3Event

/**
 * 靛蓝（indigo3）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，缸数 / 靛比钳制与花斑判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 靛比为浮点，非有限输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① vat 钳到 [0, 22]，越界计 clamped。
 * - ② indigoRatio 钳到 [0, 1]，非有限浮点进 Failed，计 invalid。
 * - ③ denim = min(1, 缸数/22×0.65 + 靛比×0.35)，钳到 [0,1]。
 * - ④ indigoRatio 严格小于 0.26 时 uneven=true，计 uneven（0.26 不判）。
 * - ⑤ 同一 (vat, indigoRatio) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / uneven）/ Empty（未设缸数）/ Failed。
 * - ⑦ 未设缸数时靛比动作被拒，计 rejected。
 */
class InkIndigo3Host {

    private companion object {
        /** 缸数下限（判据①）。 */
        const val VAT_MIN = 0

        /** 缸数上限（判据①）。 */
        const val VAT_MAX = 22

        /** 靛比下限（判据②）。 */
        const val INDIGO_MIN = 0f

        /** 靛比上限（判据②）。 */
        const val INDIGO_MAX = 1f

        /** 花斑阈值：靛比严格小于此值判 uneven（判据④）。 */
        const val UNEVEN_BELOW = 0.26f

        /** 缸数折合牛仔调权重（判据③）。 */
        const val WEIGHT_VAT = 0.65f

        /** 靛比折合牛仔调权重（判据③）。 */
        const val WEIGHT_INDIGO = 0.35f

        /** 缸数归一满量程（判据③）。 */
        const val VAT_FULL = 22f
    }

    /** 当前靛蓝快照（不可变，外部只读）；未设缸数时规格为零值。 */
    var state: Indigo3State = Indigo3State(
        spec = Indigo3Spec(vat = 0, indigoRatio = 0f),
        denim = 0f,
        uneven = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkIndigo3Stage = InkIndigo3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkIndigo3Mark = InkIndigo3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkIndigo3Stats = InkIndigo3Stats.Empty
        private set

    /** 当前缸数；null 表示未设缸数（Empty）。 */
    private var vat: Int? = null

    /** 当前归一后的靛比（判据②）。 */
    private var indigo: Float = INDIGO_MIN

    /** 靛比是否已设过；用于花斑守卫与首次下发区分。 */
    private var indigoSet: Boolean = false

    /** 降级置位：发生过 clamped / uneven 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkindigo3Event): Indigo3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkindigo3Event.SetVat -> onSetVat(event.n)
            is Inkindigo3Event.SetIndigo -> onSetIndigo(event.v)
            Inkindigo3Event.Reset -> onReset()
        }
    }

    private fun onSetVat(raw: Int): Indigo3State {
        if (stage == InkIndigo3Stage.Failed) {
            return reject()
        }
        val stored = vat
        val clamped = raw < VAT_MIN || raw > VAT_MAX
        val vatClamped = raw.coerceIn(VAT_MIN, VAT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && vatClamped == stored && indigo == this.indigo) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkIndigo3Mark.IDEMPOTENT
            return publish()
        }

        vat = vatClamped
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 花斑只由靛比决定，缸数 setter 不触发 uneven 计数与 UNEVEN 标记（W586 守卫口径）。
        lastMark = if (clamped) InkIndigo3Mark.CLAMPED else InkIndigo3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIndigo(v: Float): Indigo3State {
        if (stage == InkIndigo3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设缸数时靛比动作被拒，快照保持空态。
        if (vat == null) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("靛比含非有限浮点：$v")
            return state
        }

        val clamped = v < INDIGO_MIN || v > INDIGO_MAX
        val indigoClamped = v.coerceIn(INDIGO_MIN, INDIGO_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (indigoSet && indigoClamped == indigo && vat == this.vat) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkIndigo3Mark.IDEMPOTENT
            return publish()
        }

        indigo = indigoClamped
        indigoSet = true
        val uneven = unevenOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (uneven) {
            degraded = true
            stats = stats.copy(unevenCount = stats.unevenCount + 1)
        }
        lastMark = when {
            uneven -> InkIndigo3Mark.UNEVEN
            clamped -> InkIndigo3Mark.CLAMPED
            else -> InkIndigo3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 牛仔调：缸数/22×0.65 + 靛比×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun denimOf(): Float {
        val vatPart = (vat ?: 0).toFloat() / VAT_FULL * WEIGHT_VAT
        val indigoPart = indigo * WEIGHT_INDIGO
        val raw = min(1f, vatPart + indigoPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 花斑：靛比严格小于 0.26；靛比未设过守卫为 false（判据④）。 */
    private fun unevenOf(): Boolean = indigoSet && indigo < UNEVEN_BELOW

    private fun onReset(): Indigo3State {
        vat = null
        indigo = INDIGO_MIN
        indigoSet = false
        degraded = false
        stage = InkIndigo3Stage.Empty
        reason = null
        lastMark = InkIndigo3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkIndigo3Stage.Failed) {
            return
        }
        stage = when {
            vat == null -> InkIndigo3Stage.Empty
            degraded -> InkIndigo3Stage.Degraded
            else -> InkIndigo3Stage.Ready
        }
    }

    private fun reject(): Indigo3State {
        lastMark = InkIndigo3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkIndigo3Stage.Failed
        lastMark = InkIndigo3Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Indigo3State {
        state = Indigo3State(
            spec = Indigo3Spec(vat = vat ?: 0, indigoRatio = indigo),
            denim = denimOf(),
            uneven = unevenOf(),
        )
        return state
    }
}
