package io.legado.app.core.host.inkturquoise

import io.legado.app.core.host.inkturquoise.InkturquoiseEvent
import io.legado.app.core.host.inkturquoise.InkturquoiseMark
import io.legado.app.core.host.inkturquoise.InkturquoiseStage
import io.legado.app.core.host.inkturquoise.InkturquoiseStats
import io.legado.app.core.host.inkturquoise.TurquoiseSpec
import io.legado.app.core.host.inkturquoise.TurquoiseState
import kotlin.math.min

/**
 * 绿松石成色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒度 / 铜比钳制、
 * 饱和度折算与失透判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grain 钳到 [0, 1]，越界计 clamped。
 * - ② copperRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ saturation = min(1, 粒度×0.35 + 铜比×0.65)，钳到 [0, 1]。
 * - ④ copperRatio < 0.1 时 dulled=true，计 dulled。
 * - ⑤ 同粒度同铜比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dulled）/ Empty（未设粒度）/ Failed。
 */
class InkturquoiseHost {

    private companion object {
        /** 粒度下限（判据①）。 */
        const val GRAIN_MIN = 0f

        /** 粒度上限（判据①）。 */
        const val GRAIN_MAX = 1f

        /** 粒度项权重（判据③）。 */
        const val GRAIN_WEIGHT = 0.35f

        /** 铜盐比例下限（判据②）。 */
        const val COPPER_MIN = 0f

        /** 铜盐比例上限（判据②）。 */
        const val COPPER_MAX = 1f

        /** 铜比项权重（判据③）。 */
        const val COPPER_WEIGHT = 0.65f

        /** 饱和归一下限（判据③）。 */
        const val SAT_MIN = 0f

        /** 饱和归一上限（判据③）。 */
        const val SAT_MAX = 1f

        /** 失透闸门：铜盐比例严格小于 0.1 才判失透（判据④）。 */
        const val DULLED_GATE = 0.1f
    }

    /** 当前松石快照（不可变，外部只读）。 */
    var state: TurquoiseState = TurquoiseState(
        spec = TurquoiseSpec(grain = GRAIN_MIN, copperRatio = COPPER_MIN),
        saturation = 0f,
        dulled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkturquoiseStage = InkturquoiseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkturquoiseMark = InkturquoiseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkturquoiseStats = InkturquoiseStats.Empty
        private set

    /** 当前石粉粒度（已钳制）。 */
    private var grain: Float = GRAIN_MIN

    /** 当前铜盐比例（已钳制）。 */
    private var copper: Float = COPPER_MIN

    /** 是否已设粒度（判据⑥ Empty 口径）。 */
    private var grainKnown: Boolean = false

    /** 是否已设铜比；未设前不触发失透标记，避免空数据误报。 */
    private var copperKnown: Boolean = false

    /** 当前失透标记（快照回读）。 */
    private var dulled: Boolean = false

    /** 当前天青饱和度（快照回读）。 */
    private var saturation: Float = 0f

    /** 上一条原始粒度；用于判据⑤幂等比对。 */
    private var rawGrain: Float? = null

    /** 上一条原始铜比；用于判据⑤幂等比对。 */
    private var rawCopper: Float? = null

    /** 降级置位：发生过 clamped / dulled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkturquoiseEvent): TurquoiseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkturquoiseEvent.SetGrain -> onSetGrain(event.v)
            is InkturquoiseEvent.SetCopper -> onSetCopper(event.v)
            InkturquoiseEvent.Reset -> onReset()
        }
    }

    private fun onSetGrain(v: Float): TurquoiseState {
        if (stage == InkturquoiseStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("石粉粒度非有限值：$v")
            return state
        }
        grainKnown = true

        // 判据⑤：连续同粒度同铜比幂等，早退不改状态，避免重复累加失透 / 钳制计数。
        val idempotent = rawGrain != null && rawGrain == v &&
            rawCopper != null && rawCopper == copper
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkturquoiseMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < GRAIN_MIN || v > GRAIN_MAX
        grain = v.coerceIn(GRAIN_MIN, GRAIN_MAX)
        rawGrain = v
        rawCopper = copper

        recomputeSaturation()
        // 失透由铜比闸门判定；铜比未齐套前不据默认零值误判，且只在 false→true 跃迁落账一次。
        val wasDulled = dulled
        val dulledNow = copperKnown && copper < DULLED_GATE
        dulled = dulledNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkturquoiseMark.CLAMPED
            }
            dulledNow -> {
                degraded = true
                if (!wasDulled) {
                    stats = stats.copy(dulledCount = stats.dulledCount + 1)
                }
                lastMark = InkturquoiseMark.DULLED
            }
            else -> lastMark = InkturquoiseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCopper(v: Float): TurquoiseState {
        if (stage == InkturquoiseStage.Failed) {
            return reject()
        }
        // 判据⑥：未设粒度时铜比上报被拒，快照保持 Empty。
        if (!grainKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铜盐比例非有限值：$v")
            return state
        }
        copperKnown = true

        // 判据⑤：连续同铜比同粒度幂等，早退不改状态。
        val idempotent = rawGrain != null && rawCopper != null && rawCopper == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkturquoiseMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < COPPER_MIN || v > COPPER_MAX
        copper = v.coerceIn(COPPER_MIN, COPPER_MAX)
        rawCopper = v

        recomputeSaturation()
        val wasDulled = dulled
        val dulledNow = copper < DULLED_GATE
        dulled = dulledNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkturquoiseMark.CLAMPED
        } else if (dulledNow) {
            degraded = true
            if (!wasDulled) {
                stats = stats.copy(dulledCount = stats.dulledCount + 1)
            }
            lastMark = InkturquoiseMark.DULLED
        } else {
            lastMark = InkturquoiseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：饱和 = min(1, 粒度×0.35 + 铜比×0.65)，再钳到 [0, 1]。 */
    private fun recomputeSaturation() {
        val grainPart = grain * GRAIN_WEIGHT
        val copperPart = copper * COPPER_WEIGHT
        val rawSaturation = grainPart + copperPart
        saturation = min(SAT_MAX, rawSaturation.coerceIn(SAT_MIN, SAT_MAX))
    }

    private fun onReset(): TurquoiseState {
        grain = GRAIN_MIN
        copper = COPPER_MIN
        grainKnown = false
        copperKnown = false
        dulled = false
        saturation = 0f
        rawGrain = null
        rawCopper = null
        degraded = false
        stage = InkturquoiseStage.Empty
        reason = null
        lastMark = InkturquoiseMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkturquoiseStage.Failed) {
            return
        }
        stage = when {
            !grainKnown -> InkturquoiseStage.Empty
            degraded -> InkturquoiseStage.Degraded
            else -> InkturquoiseStage.Ready
        }
    }

    private fun reject(): TurquoiseState {
        lastMark = InkturquoiseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkturquoiseStage.Failed
        lastMark = InkturquoiseMark.INVALID
    }

    private fun publish(): TurquoiseState {
        state = TurquoiseState(
            spec = TurquoiseSpec(grain = grain, copperRatio = copper),
            saturation = saturation,
            dulled = dulled,
        )
        return state
    }
}
