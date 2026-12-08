package io.legado.app.core.host.inkbice3

import kotlin.math.min

import io.legado.app.core.host.inkbice3.Bice3Spec
import io.legado.app.core.host.inkbice3.Bice3State
import io.legado.app.core.host.inkbice3.InkBice3Mark
import io.legado.app.core.host.inkbice3.InkBice3Stage
import io.legado.app.core.host.inkbice3.InkBice3Stats
import io.legado.app.core.host.inkbice3.Inkbice3Event

/**
 * 石绿蓝（bice3）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，研度 / 石青比钳制与粗砺判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 石青比为浮点，非有限输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① grind 钳到 [0, 20]，越界计 clamped。
 * - ② azuriteRatio 钳到 [0, 1]，非有限浮点进 Failed，计 invalid。
 * - ③ cerulean = min(1, 研度/20×0.6 + 石青比×0.4)，钳到 [0,1]。
 * - ④ grind 严格小于 6 时 coarse=true，计 coarse（6 不判）。
 * - ⑤ 同一 (grind, azuriteRatio) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / coarse）/ Empty（未设研度）/ Failed。
 * - ⑦ 未设研度时石青比动作被拒，计 rejected。
 */
class InkBice3Host {

    private companion object {
        /** 研度下限（判据①）。 */
        const val GRIND_MIN = 0

        /** 研度上限（判据①）。 */
        const val GRIND_MAX = 20

        /** 石青比下限（判据②）。 */
        const val AZURITE_MIN = 0f

        /** 石青比上限（判据②）。 */
        const val AZURITE_MAX = 1f

        /** 粗砺阈值：研度严格小于此值判 coarse（判据④）。 */
        const val COARSE_BELOW = 6

        /** 研度折合天青调权重（判据③）。 */
        const val WEIGHT_GRIND = 0.6f

        /** 石青比折合天青调权重（判据③）。 */
        const val WEIGHT_AZURITE = 0.4f

        /** 研度归一满量程（判据③）。 */
        const val GRIND_FULL = 20f
    }

    /** 当前石绿蓝快照（不可变，外部只读）；未设研度时规格为零值。 */
    var state: Bice3State = Bice3State(
        spec = Bice3Spec(grind = 0, azuriteRatio = 0f),
        cerulean = 0f,
        coarse = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkBice3Stage = InkBice3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkBice3Mark = InkBice3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkBice3Stats = InkBice3Stats.Empty
        private set

    /** 当前研度；null 表示未设研度（Empty）。 */
    private var grind: Int? = null

    /** 当前归一后的石青比（判据②）。 */
    private var azurite: Float = AZURITE_MIN

    /** 石青比是否已设过；用于区分首次下发与同值幂等。 */
    private var azuriteSet: Boolean = false

    /** 降级置位：发生过 clamped / coarse 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkbice3Event): Bice3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkbice3Event.SetGrind -> onSetGrind(event.n)
            is Inkbice3Event.SetAzurite -> onSetAzurite(event.v)
            Inkbice3Event.Reset -> onReset()
        }
    }

    private fun onSetGrind(raw: Int): Bice3State {
        if (stage == InkBice3Stage.Failed) {
            return reject()
        }
        val stored = grind
        val clamped = raw < GRIND_MIN || raw > GRIND_MAX
        val grindClamped = raw.coerceIn(GRIND_MIN, GRIND_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && grindClamped == stored && azurite == this.azurite) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkBice3Mark.IDEMPOTENT
            return publish()
        }

        grind = grindClamped
        val coarse = coarseOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (coarse) {
            degraded = true
            stats = stats.copy(coarseCount = stats.coarseCount + 1)
        }
        lastMark = when {
            coarse -> InkBice3Mark.COARSE
            clamped -> InkBice3Mark.CLAMPED
            else -> InkBice3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAzurite(v: Float): Bice3State {
        if (stage == InkBice3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设研度时石青比动作被拒，快照保持空态。
        if (grind == null) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("石青比含非有限浮点：$v")
            return state
        }

        val clamped = v < AZURITE_MIN || v > AZURITE_MAX
        val azuriteClamped = v.coerceIn(AZURITE_MIN, AZURITE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (azuriteSet && azuriteClamped == azurite && grind == this.grind) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkBice3Mark.IDEMPOTENT
            return publish()
        }

        azurite = azuriteClamped
        azuriteSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkBice3Mark.CLAMPED else InkBice3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 天青调：研度/20×0.6 + 石青比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun ceruleanOf(): Float {
        val grindPart = (grind ?: 0).toFloat() / GRIND_FULL * WEIGHT_GRIND
        val azuritePart = azurite * WEIGHT_AZURITE
        val raw = min(1f, grindPart + azuritePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 粗砺：研度严格小于 6；研度未设守卫为 false（判据④）。 */
    private fun coarseOf(): Boolean {
        val g = grind
        return g != null && g < COARSE_BELOW
    }

    private fun onReset(): Bice3State {
        grind = null
        azurite = AZURITE_MIN
        azuriteSet = false
        degraded = false
        stage = InkBice3Stage.Empty
        reason = null
        lastMark = InkBice3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkBice3Stage.Failed) {
            return
        }
        stage = when {
            grind == null -> InkBice3Stage.Empty
            degraded -> InkBice3Stage.Degraded
            else -> InkBice3Stage.Ready
        }
    }

    private fun reject(): Bice3State {
        lastMark = InkBice3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkBice3Stage.Failed
        lastMark = InkBice3Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Bice3State {
        state = Bice3State(
            spec = Bice3Spec(grind = grind ?: 0, azuriteRatio = azurite),
            cerulean = ceruleanOf(),
            coarse = coarseOf(),
        )
        return state
    }
}
