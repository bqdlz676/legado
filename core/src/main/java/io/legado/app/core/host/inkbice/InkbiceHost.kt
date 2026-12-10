package io.legado.app.core.host.inkbice

import kotlin.math.min

/**
 * 石青状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿粉 / 胶量钳制、
 * 青碧沉着折算与剥落判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mineralRatio 钳到 [0, 1]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 矿粉×0.7 + 胶量×0.3)，钳到 [0, 1]。
 * - ④ binderRatio < 0.15f 时 flaked=true，计 flaked。
 * - ⑤ 同矿粉同胶量幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / flaked）/ Empty（未设矿粉）/ Failed。
 */
class InkbiceHost {

    private companion object {
        /** 矿粉比例下限（判据①）。 */
        const val MINERAL_MIN = 0f

        /** 矿粉比例上限（判据①）。 */
        const val MINERAL_MAX = 1f

        /** 矿粉项权重（判据③）。 */
        const val MINERAL_WEIGHT = 0.7f

        /** 胶量比例下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶量比例上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 胶量项权重（判据③）。 */
        const val BINDER_WEIGHT = 0.3f

        /** 沉着下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 沉着上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 剥落闸门：胶量比例严格小于 0.15 才计入剥落（判据④）。 */
        const val FLAKE_GATE = 0.15f
    }

    /** 当前石青快照（不可变，外部只读）。 */
    var state: BiceState = BiceState(
        spec = BiceSpec(mineralRatio = MINERAL_MIN, binderRatio = BINDER_MIN),
        depth = 0f,
        flaked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbiceStage = InkbiceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbiceMark = InkbiceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbiceStats = InkbiceStats.Empty
        private set

    /** 当前矿粉比例（已钳制）。 */
    private var mineral: Float = MINERAL_MIN

    /** 当前胶量比例（已钳制）。 */
    private var binder: Float = BINDER_MIN

    /** 是否已设矿粉（判据⑥ Empty 口径）。 */
    private var mineralKnown: Boolean = false

    /** 是否已设胶量；未设前不触发剥落标记，避免空数据误报。 */
    private var binderKnown: Boolean = false

    /** 当前剥落标记（快照回读）。 */
    private var flaked: Boolean = false

    /** 当前青碧沉着（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始矿粉比例；用于判据⑤幂等比对。 */
    private var rawMineral: Float? = null

    /** 上一条原始胶量比例；用于判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 降级置位：发生过 clamped / flaked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbiceEvent): BiceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbiceEvent.SetMineral -> onSetMineral(event.v)
            is InkbiceEvent.SetBinder -> onSetBinder(event.v)
            InkbiceEvent.Reset -> onReset()
        }
    }

    private fun onSetMineral(v: Float): BiceState {
        if (stage == InkbiceStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("矿粉比例非有限值：$v")
            return state
        }
        mineralKnown = true

        // 判据⑤：连续同矿粉同胶量幂等，早退不改状态，避免重复累加剥落 / 钳制计数。
        val idempotent = rawMineral != null && rawMineral == v && rawBinder != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbiceMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < MINERAL_MIN || v > MINERAL_MAX
        mineral = v.coerceIn(MINERAL_MIN, MINERAL_MAX)
        rawMineral = v

        recomputeDepth()
        // 剥落由胶量闸门判定：矿粉事件只回读快照标记，不重复累计剥落计数，避免同态双计。
        flaked = binderKnown && binder < FLAKE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkbiceMark.CLAMPED
        } else {
            lastMark = InkbiceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(v: Float): BiceState {
        if (stage == InkbiceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设矿粉时胶量上报被拒，快照保持 Empty。
        if (!mineralKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶量比例非有限值：$v")
            return state
        }
        binderKnown = true

        // 判据⑤：连续同胶量同矿粉幂等，早退不改状态。
        val idempotent = rawMineral != null && rawBinder != null && rawBinder == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbiceMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BINDER_MIN || v > BINDER_MAX
        binder = v.coerceIn(BINDER_MIN, BINDER_MAX)
        rawBinder = v

        recomputeDepth()
        flaked = binder < FLAKE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbiceMark.CLAMPED
            }
            flaked -> {
                degraded = true
                stats = stats.copy(flakedCount = stats.flakedCount + 1)
                lastMark = InkbiceMark.FLAKED
            }
            else -> lastMark = InkbiceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉着 = min(1, 矿粉×0.7 + 胶量×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val mineralPart = mineral * MINERAL_WEIGHT
        val binderPart = binder * BINDER_WEIGHT
        val rawDepth = mineralPart + binderPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): BiceState {
        mineral = MINERAL_MIN
        binder = BINDER_MIN
        mineralKnown = false
        binderKnown = false
        flaked = false
        depth = 0f
        rawMineral = null
        rawBinder = null
        degraded = false
        stage = InkbiceStage.Empty
        reason = null
        lastMark = InkbiceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkbiceStage.Failed) {
            return
        }
        stage = when {
            !mineralKnown -> InkbiceStage.Empty
            degraded -> InkbiceStage.Degraded
            else -> InkbiceStage.Ready
        }
    }

    private fun reject(): BiceState {
        lastMark = InkbiceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkbiceStage.Failed
        lastMark = InkbiceMark.INVALID
    }

    private fun publish(): BiceState {
        state = BiceState(
            spec = BiceSpec(mineralRatio = mineral, binderRatio = binder),
            depth = depth,
            flaked = flaked,
        )
        return state
    }
}
