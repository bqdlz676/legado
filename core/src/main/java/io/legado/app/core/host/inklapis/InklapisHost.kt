package io.legado.app.core.host.inklapis

import io.legado.app.core.host.inklapis.InklapisEvent
import io.legado.app.core.host.inklapis.InklapisMark
import io.legado.app.core.host.inklapis.InklapisStage
import io.legado.app.core.host.inklapis.InklapisStats
import io.legado.app.core.host.inklapis.LapisSpec
import io.legado.app.core.host.inklapis.LapisState
import kotlin.math.min

/**
 * 青金墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒径 / 胶量钳制、
 * 闪烁度折算与沉底判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① particleMicron 钳到 [0.5, 60]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ sparkle = min(1, (60-粒径)/59.5×0.6 + 胶量×0.4)，钳到 [0, 1]。
 * - ④ binderRatio < 0.2 时 settled=true，计 settled。
 * - ⑤ 同粒径同胶量幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / settled）/ Empty（未设粒径）/ Failed。
 */
class InklapisHost {

    private companion object {
        /** 粒径下限（微米，判据①）。 */
        const val PARTICLE_MIN = 0.5f

        /** 粒径上限（微米，判据①）。 */
        const val PARTICLE_MAX = 60f

        /** 粒径满档差：上限减下限 = 59.5，用于粒径项归一（判据③）。 */
        const val PARTICLE_RANGE = 59.5f

        /** 粒径项权重（判据③）。 */
        const val PARTICLE_WEIGHT = 0.6f

        /** 胶量比例下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶量比例上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 胶量项权重（判据③）。 */
        const val BINDER_WEIGHT = 0.4f

        /** 闪烁度下限（判据③）。 */
        const val SPARK_MIN = 0f

        /** 闪烁度上限（判据③）。 */
        const val SPARK_MAX = 1f

        /** 沉底闸门：胶量比例严格小于 0.2 才沉底（判据④）。 */
        const val SETTLE_GATE = 0.2f
    }

    /** 当前墨料快照（不可变，外部只读）。 */
    var state: LapisState = LapisState(
        spec = LapisSpec(particleMicron = PARTICLE_MIN, binderRatio = BINDER_MIN),
        sparkle = 0f,
        settled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InklapisStage = InklapisStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InklapisMark = InklapisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InklapisStats = InklapisStats.Empty
        private set

    /** 当前粒径（已钳制）。 */
    private var particle: Float = PARTICLE_MIN

    /** 当前胶量比例（已钳制）。 */
    private var binder: Float = BINDER_MIN

    /** 是否已设粒径（判据⑥ Empty 口径）。 */
    private var particleKnown: Boolean = false

    /** 是否已设胶量；未设前默认下限不触发沉底标记，避免空数据误报。 */
    private var binderKnown: Boolean = false

    /** 当前沉底标记（快照回读）。 */
    private var settled: Boolean = false

    /** 当前闪烁度（快照回读）。 */
    private var sparkle: Float = 0f

    /** 上一条原始粒径；用于判据⑤幂等比对。 */
    private var rawParticle: Float? = null

    /** 上一条原始胶量比例；用于判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 降级置位：发生过 clamped / settled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InklapisEvent): LapisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InklapisEvent.SetParticle -> onSetParticle(event.v)
            is InklapisEvent.SetBinder -> onSetBinder(event.v)
            InklapisEvent.Reset -> onReset()
        }
    }

    private fun onSetParticle(v: Float): LapisState {
        if (stage == InklapisStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("粒径非有限值：$v")
            return state
        }
        particleKnown = true

        // 判据⑤：连续同粒径同胶量幂等，早退不改状态，避免重复累加沉底 / 钳制计数。
        val idempotent = rawParticle != null && rawParticle == v && rawBinder != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklapisMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PARTICLE_MIN || v > PARTICLE_MAX
        particle = v.coerceIn(PARTICLE_MIN, PARTICLE_MAX)
        rawParticle = v

        recomputeSparkle()
        // 沉底由胶量闸门判定：粒径事件只回读快照标记，不重复累计沉底计数，避免同态双计。
        settled = binder < SETTLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InklapisMark.CLAMPED
        } else {
            lastMark = InklapisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(v: Float): LapisState {
        if (stage == InklapisStage.Failed) {
            return reject()
        }
        // 判据⑥：未设粒径时胶量上报被拒，快照保持 Empty。
        if (!particleKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶量比例非有限值：$v")
            return state
        }
        binderKnown = true

        // 判据⑤：连续同胶量同粒径幂等，早退不改状态。
        val idempotent = rawParticle != null && rawBinder != null && rawBinder == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklapisMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BINDER_MIN || v > BINDER_MAX
        binder = v.coerceIn(BINDER_MIN, BINDER_MAX)
        rawBinder = v

        recomputeSparkle()
        settled = binder < SETTLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InklapisMark.CLAMPED
            }
            settled -> {
                degraded = true
                stats = stats.copy(settledCount = stats.settledCount + 1)
                lastMark = InklapisMark.SETTLED
            }
            else -> lastMark = InklapisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：闪烁度 = min(1, (60-粒径)/59.5×0.6 + 胶量×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSparkle() {
        val particlePart = (PARTICLE_MAX - particle) / PARTICLE_RANGE * PARTICLE_WEIGHT
        val binderPart = binder * BINDER_WEIGHT
        val rawSparkle = particlePart + binderPart
        sparkle = min(SPARK_MAX, rawSparkle.coerceIn(SPARK_MIN, SPARK_MAX))
    }

    private fun onReset(): LapisState {
        particle = PARTICLE_MIN
        binder = BINDER_MIN
        particleKnown = false
        binderKnown = false
        settled = false
        sparkle = 0f
        rawParticle = null
        rawBinder = null
        degraded = false
        stage = InklapisStage.Empty
        reason = null
        lastMark = InklapisMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InklapisStage.Failed) {
            return
        }
        stage = when {
            !particleKnown -> InklapisStage.Empty
            degraded -> InklapisStage.Degraded
            else -> InklapisStage.Ready
        }
    }

    private fun reject(): LapisState {
        lastMark = InklapisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InklapisStage.Failed
        lastMark = InklapisMark.INVALID
    }

    private fun publish(): LapisState {
        state = LapisState(
            spec = LapisSpec(particleMicron = particle, binderRatio = binder),
            sparkle = sparkle,
            settled = settled,
        )
        return state
    }
}
