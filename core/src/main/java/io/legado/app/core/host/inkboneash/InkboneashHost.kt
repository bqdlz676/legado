package io.legado.app.core.host.inkboneash

import kotlin.math.min

/**
 * 骨白状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、
 * 暖白柔光折算与发黄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ashRatio 钳到 [0, 1]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ cream = min(1, 骨灰×0.6 + 胶量×0.4)，钳到 [0, 1]。
 * - ④ binderRatio > 0.75 时 yellowed=true，计 yellowed。
 * - ⑤ 同灰同胶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / yellowed）/ Empty（未设骨灰）/ Failed。
 */
class InkboneashHost {

    private companion object {
        /** 骨灰比例下限（判据①）。 */
        const val ASH_MIN = 0f

        /** 骨灰比例上限（判据①）。 */
        const val ASH_MAX = 1f

        /** 胶量比例下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶量比例上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 骨灰项权重（判据③）。 */
        const val ASH_WEIGHT = 0.6f

        /** 胶量项权重（判据③）。 */
        const val BINDER_WEIGHT = 0.4f

        /** 暖白柔光归一上限（判据③）。 */
        const val CREAM_MAX = 1f

        /** 发黄闸门：胶量严格大于 0.75 判发黄（判据④）。 */
        const val YELLOW_GATE = 0.75f
    }

    /** 当前骨白快照（不可变，外部只读）。 */
    var state: BoneashState = BoneashState(
        spec = BoneashSpec(ashRatio = 0f, binderRatio = 0f),
        cream = 0f,
        yellowed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkboneashStage = InkboneashStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkboneashMark = InkboneashMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkboneashStats = InkboneashStats.Empty
        private set

    /** 当前骨灰比例（已钳制）。 */
    private var ash: Float = 0f

    /** 当前胶量比例（已钳制）。 */
    private var binder: Float = 0f

    /** 是否已设骨灰（判据⑥ Empty 口径）。 */
    private var ashKnown: Boolean = false

    /** 是否已设胶量；未设前不触发发黄回读，避免空数据误报。 */
    private var binderKnown: Boolean = false

    /** 当前发黄标记（快照回读）。 */
    private var yellowed: Boolean = false

    /** 当前暖白柔光（快照回读）。 */
    private var cream: Float = 0f

    /** 上一条原始骨灰；用于判据⑤幂等比对。 */
    private var rawAsh: Float? = null

    /** 上一条原始胶量；用于判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 降级置位：发生过 clamped / yellowed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkboneashEvent): BoneashState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkboneashEvent.SetAsh -> onSetAsh(event.v)
            is InkboneashEvent.SetBinder -> onSetBinder(event.v)
            InkboneashEvent.Reset -> onReset()
        }
    }

    private fun onSetAsh(v: Float): BoneashState {
        if (stage == InkboneashStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("骨灰非有限值：$v")
            return state
        }
        ashKnown = true

        // 判据⑤：连续同灰同胶幂等，早退不改状态，避免重复累加发黄 / 钳制计数。
        val idempotent = rawAsh != null && rawAsh == v && rawBinder != null && rawBinder == binder
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneashMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ASH_MIN || v > ASH_MAX
        ash = v.coerceIn(ASH_MIN, ASH_MAX)
        rawAsh = v
        rawBinder = binder

        recomputeCream()
        // 发黄由胶量闸门判定：骨灰事件只回读快照标记，不重复累计发黄计数，避免同态双计。
        yellowed = binder > YELLOW_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkboneashMark.CLAMPED
        } else {
            lastMark = InkboneashMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(v: Float): BoneashState {
        if (stage == InkboneashStage.Failed) {
            return reject()
        }
        // 判据⑥：未设骨灰时胶量上报被拒，快照保持 Empty。
        if (!ashKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶量非有限值：$v")
            return state
        }
        binderKnown = true

        // 判据⑤：连续同胶同灰幂等，早退不改状态。
        val idempotent = rawBinder != null && rawBinder == v && rawAsh != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneashMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BINDER_MIN || v > BINDER_MAX
        binder = v.coerceIn(BINDER_MIN, BINDER_MAX)
        rawBinder = v

        recomputeCream()
        yellowed = binder > YELLOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkboneashMark.CLAMPED
            }
            yellowed -> {
                degraded = true
                stats = stats.copy(yellowedCount = stats.yellowedCount + 1)
                lastMark = InkboneashMark.YELLOWED
            }
            else -> lastMark = InkboneashMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：柔光 = min(1, 骨灰×0.6 + 胶量×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCream() {
        val ashPart = ash * ASH_WEIGHT
        val binderPart = binder * BINDER_WEIGHT
        val rawCream = ashPart + binderPart
        cream = min(CREAM_MAX, rawCream.coerceIn(0f, CREAM_MAX))
    }

    private fun onReset(): BoneashState {
        ash = 0f
        binder = 0f
        ashKnown = false
        binderKnown = false
        yellowed = false
        cream = 0f
        rawAsh = null
        rawBinder = null
        degraded = false
        stage = InkboneashStage.Empty
        reason = null
        lastMark = InkboneashMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkboneashStage.Failed) {
            return
        }
        stage = when {
            !ashKnown -> InkboneashStage.Empty
            degraded -> InkboneashStage.Degraded
            else -> InkboneashStage.Ready
        }
    }

    private fun reject(): BoneashState {
        lastMark = InkboneashMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkboneashStage.Failed
        lastMark = InkboneashMark.INVALID
    }

    private fun publish(): BoneashState {
        state = BoneashState(
            spec = BoneashSpec(ashRatio = ash, binderRatio = binder),
            cream = cream,
            yellowed = yellowed,
        )
        return state
    }
}
