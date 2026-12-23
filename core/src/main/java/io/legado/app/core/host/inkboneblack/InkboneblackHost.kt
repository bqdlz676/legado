package io.legado.app.core.host.inkboneblack

import kotlin.math.min

/**
 * 骨黑墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，骨炭钳制、
 * 哑黑深度折算与返灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① boneCharG 钳到 [0, 100]，越界计 clamped。
 * - ② calcineMinutes 钳到 [0, 180]，越界计 clamped。
 * - ③ depth = min(1, 骨炭/100×0.5 + 时长/180×0.5)，钳到 [0, 1]。
 * - ④ calcineMinutes < 40 时 ashen=true，计 ashen。
 * - ⑤ 同骨炭同时长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / ashen）/ Empty（未设骨炭）/ Failed。
 */
class InkboneblackHost {

    private companion object {
        /** 骨炭下限（判据①）。 */
        const val CHAR_MIN = 0f

        /** 骨炭上限（判据①）。 */
        const val CHAR_MAX = 100f

        /** 骨炭折算基准：满哑黑对应骨炭 100g（判据③）。 */
        const val CHAR_BASE = 100f

        /** 时长下限（判据②）。 */
        const val MIN_MIN = 0

        /** 时长上限（判据②）。 */
        const val MIN_MAX = 180

        /** 时长折算基准：满哑黑对应时长 180 分钟（判据③）。 */
        const val MIN_BASE = 180f

        /** 骨炭项权重（判据③）。 */
        const val CHAR_WEIGHT = 0.5f

        /** 时长项权重（判据③）。 */
        const val MIN_WEIGHT = 0.5f

        /** 哑黑归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 返灰闸门：时长严格小于 40 分钟判返灰（判据④）。 */
        const val ASHEN_GATE = 40
    }

    /** 当前骨黑墨快照（不可变，外部只读）。 */
    var state: BoneblackState = BoneblackState(
        spec = BoneblackSpec(boneCharG = 0f, calcineMinutes = 0),
        depth = 0f,
        ashen = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkboneblackStage = InkboneblackStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkboneblackMark = InkboneblackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkboneblackStats = InkboneblackStats.Empty
        private set

    /** 当前骨炭量（已钳制）。 */
    private var charG: Float = 0f

    /** 当前煅烧时长（已钳制）。 */
    private var minutes: Int = 0

    /** 是否已设骨炭（判据⑥ Empty 口径）。 */
    private var charKnown: Boolean = false

    /** 是否已设时长；未设前不触发返灰标记，避免空数据误报。 */
    private var minutesKnown: Boolean = false

    /** 当前返灰标记（快照回读）。 */
    private var ashen: Boolean = false

    /** 当前哑黑深度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始骨炭；用于判据⑤幂等比对。 */
    private var rawChar: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / ashen 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkboneblackEvent): BoneblackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkboneblackEvent.SetChar -> onSetChar(event.g)
            is InkboneblackEvent.SetMinutes -> onSetMinutes(event.m)
            InkboneblackEvent.Reset -> onReset()
        }
    }

    private fun onSetChar(g: Float): BoneblackState {
        if (stage == InkboneblackStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("骨炭非有限值：$g")
            return state
        }
        charKnown = true

        // 判据⑤：连续同骨炭同时长幂等，早退不改状态，避免重复累加返灰 / 钳制计数。
        val idempotent = rawChar != null && rawChar == g && rawMinutes != null && rawMinutes == minutes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < CHAR_MIN || g > CHAR_MAX
        charG = g.coerceIn(CHAR_MIN, CHAR_MAX)
        rawChar = g
        rawMinutes = minutes

        recomputeDepth()
        // 返灰由时长闸门判定：骨炭事件只回读快照标记，不重复累计返灰计数，避免同态双计。
        ashen = minutes < ASHEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkboneblackMark.CLAMPED
        } else {
            lastMark = InkboneblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): BoneblackState {
        if (stage == InkboneblackStage.Failed) {
            return reject()
        }
        // 判据⑥：未设骨炭时时长上报被拒，快照保持 Empty。
        if (!charKnown) {
            return reject()
        }
        minutesKnown = true

        // 判据⑤：连续同时长同骨炭幂等，早退不改状态。
        val idempotent = rawChar != null && rawMinutes != null && rawMinutes == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MIN_MIN || m > MIN_MAX
        minutes = m.coerceIn(MIN_MIN, MIN_MAX)
        rawMinutes = m

        recomputeDepth()
        ashen = minutes < ASHEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkboneblackMark.CLAMPED
            }
            ashen -> {
                degraded = true
                stats = stats.copy(ashenCount = stats.ashenCount + 1)
                lastMark = InkboneblackMark.ASHEN
            }
            else -> lastMark = InkboneblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：哑黑 = min(1, 骨炭/100×0.5 + 时长/180×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val charPart = charG / CHAR_BASE * CHAR_WEIGHT
        val minutePart = minutes.toFloat() / MIN_BASE * MIN_WEIGHT
        val rawDepth = charPart + minutePart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(0f, DEPTH_MAX))
    }

    private fun onReset(): BoneblackState {
        charG = 0f
        minutes = 0
        charKnown = false
        minutesKnown = false
        ashen = false
        depth = 0f
        rawChar = null
        rawMinutes = null
        degraded = false
        stage = InkboneblackStage.Empty
        reason = null
        lastMark = InkboneblackMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkboneblackStage.Failed) {
            return
        }
        stage = when {
            !charKnown -> InkboneblackStage.Empty
            degraded -> InkboneblackStage.Degraded
            else -> InkboneblackStage.Ready
        }
    }

    private fun reject(): BoneblackState {
        lastMark = InkboneblackMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkboneblackStage.Failed
        lastMark = InkboneblackMark.INVALID
    }

    private fun publish(): BoneblackState {
        state = BoneblackState(
            spec = BoneblackSpec(boneCharG = charG, calcineMinutes = minutes),
            depth = depth,
            ashen = ashen,
        )
        return state
    }
}
