package io.legado.app.core.host.inkcicada

import io.legado.app.core.host.inkcicada.CicadaSpec
import io.legado.app.core.host.inkcicada.CicadaState
import io.legado.app.core.host.inkcicada.InkcicadaEvent
import io.legado.app.core.host.inkcicada.InkcicadaMark
import io.legado.app.core.host.inkcicada.InkcicadaStage
import io.legado.app.core.host.inkcicada.InkcicadaStats
import kotlin.math.min

/**
 * 墨蝉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，通透度折算与
 * 糊翼判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① brushPressure 钳到 [0,1]，越界计 clamped。
 * - ② inkWet 钳到 [0,1]，越界计 clamped。
 * - ③ wingClarity = min(1, 1 - 墨湿 × 0.6 - 笔压 × 0.25)，钳到 [0,1]，负数钳 0。
 * - ④ wingClarity < 0.35 时 smeared = true，计 smeared。
 * - ⑤ 同一 (brushPressure, inkWet) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / smeared）/ Empty（未设笔压）/ Failed。
 */
class InkcicadaHost {

    private companion object {
        /** 笔压下限（判据①）。 */
        const val PRESSURE_MIN = 0f

        /** 笔压上限（判据①）。 */
        const val PRESSURE_MAX = 1f

        /** 墨湿下限（判据②）。 */
        const val WET_MIN = 0f

        /** 墨湿上限（判据②）。 */
        const val WET_MAX = 1f

        /** 墨湿在通透度中的扣减系数（判据③）。 */
        const val WET_COEF = 0.6f

        /** 笔压在通透度中的扣减系数（判据③）。 */
        const val PRESSURE_COEF = 0.25f

        /** 通透度下限（判据③）。 */
        const val CLARITY_MIN = 0f

        /** 通透度上限（判据③）。 */
        const val CLARITY_MAX = 1f

        /** 糊翼触发通透度阈值（判据④）。 */
        const val SMEAR_THRESHOLD = 0.35f
    }

    /** 当前墨蝉快照（不可变，外部只读）。 */
    var state: CicadaState = CicadaState(
        spec = CicadaSpec(brushPressure = 0f, inkWet = 0f),
        wingClarity = 0f,
        smeared = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcicadaStage = InkcicadaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcicadaMark = InkcicadaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcicadaStats = InkcicadaStats.Empty
        private set

    /** 笔压是否已设置；未设置落 Empty（判据⑥）。 */
    private var pressureSet: Boolean = false
    private var wetSet: Boolean = false

    /** 当前归一后的笔压。 */
    private var brushPressure: Float = 0f

    /** 当前归一后的墨湿。 */
    private var inkWet: Float = 0f

    /** 当前薄翼通透度。 */
    private var wingClarity: Float = 0f

    /** 当前是否糊翼。 */
    private var smeared: Boolean = false

    /** 降级置位：发生过 clamped / smeared 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcicadaEvent): CicadaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcicadaEvent.SetPressure -> onSetPressure(event.v)
            is InkcicadaEvent.SetWet -> onSetWet(event.v)
            InkcicadaEvent.Reset -> onReset()
        }
    }

    private fun onSetPressure(v: Float): CicadaState {
        if (stage == InkcicadaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("笔压含非有限浮点：$v")
            return state
        }

        val clamped = v < PRESSURE_MIN || v > PRESSURE_MAX
        val pressure = v.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (pressureSet && pressure == brushPressure && inkWet == this.inkWet) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcicadaMark.IDEMPOTENT
            return publish()
        }

        brushPressure = pressure
        pressureSet = true
        val wasSmeared = smeared
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (smeared && !wasSmeared) {
            degraded = true
            stats = stats.copy(smearedCount = stats.smearedCount + 1)
        }
        lastMark = when {
            clamped -> InkcicadaMark.CLAMPED
            smeared -> InkcicadaMark.SMEARED
            else -> InkcicadaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWet(v: Float): CicadaState {
        if (stage == InkcicadaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("墨湿含非有限浮点：$v")
            return state
        }

        val clamped = v < WET_MIN || v > WET_MAX
        val wet = v.coerceIn(WET_MIN, WET_MAX)
        // 判据⑤：归一后规格完全相同即幂等早退；首条钳到下限 0 撞上初始墨湿 0 同样早退，不计 clamp。
        if (pressureSet && wet == inkWet && brushPressure == this.brushPressure) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcicadaMark.IDEMPOTENT
            return publish()
        }

        inkWet = wet
        wetSet = true
        val wasSmeared = smeared
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (smeared && !wasSmeared) {
            degraded = true
            stats = stats.copy(smearedCount = stats.smearedCount + 1)
        }
        lastMark = when {
            clamped -> InkcicadaMark.CLAMPED
            smeared -> InkcicadaMark.SMEARED
            else -> InkcicadaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 通透度 = 1 - 墨湿 × 0.6 - 笔压 × 0.25（钳到 [0,1]，负数钳 0）；糊翼 = 通透度 < 0.35（判据③④）。 */
    private fun recompute() {
        val raw = 1f - inkWet * WET_COEF - brushPressure * PRESSURE_COEF
        wingClarity = min(CLARITY_MAX, raw.coerceIn(CLARITY_MIN, CLARITY_MAX))
        smeared = wingClarity < SMEAR_THRESHOLD - 1e-6f
    }

    private fun onReset(): CicadaState {
        pressureSet = false
        wetSet = false
        brushPressure = 0f
        inkWet = 0f
        wingClarity = 0f
        smeared = false
        degraded = false
        stage = InkcicadaStage.Empty
        reason = null
        lastMark = InkcicadaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcicadaStage.Failed) {
            return
        }
        stage = when {
            !pressureSet -> InkcicadaStage.Empty
            degraded -> InkcicadaStage.Degraded
            else -> InkcicadaStage.Ready
        }
    }

    private fun reject(): CicadaState {
        lastMark = InkcicadaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkcicadaStage.Failed
        lastMark = InkcicadaMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CicadaState {
        state = CicadaState(
            spec = CicadaSpec(brushPressure = brushPressure, inkWet = inkWet),
            wingClarity = wingClarity,
            smeared = smeared,
        )
        return state
    }
}
