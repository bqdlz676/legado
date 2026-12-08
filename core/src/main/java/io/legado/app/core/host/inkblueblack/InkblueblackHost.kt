package io.legado.app.core.host.inkblueblack

import kotlin.math.min

/**
 * 蓝黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，五倍子 / 蓝靛钳制、
 * 冷调折算与锈蚀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统
 * 时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gallRatio 钳到 [0, 1]，越界计 clamped。
 * - ② indigoMix 钳到 [0, 1]，越界计 clamped。
 * - ③ coolness = min(1, (1 − 五倍子)×0.45 + 蓝靛×0.55)，钳到 [0, 1]。
 * - ④ gallRatio > 0.8 时 rusty=true，计 rusty。
 * - ⑤ 同五倍子同蓝靛幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / rusty）/ Empty（未设五倍子）/ Failed。
 */
class InkblueblackHost {

    private companion object {
        /** 五倍子占比下限（判据①）。 */
        const val GALL_MIN = 0f

        /** 五倍子占比上限（判据①）。 */
        const val GALL_MAX = 1f

        /** 蓝靛配比下限（判据②）。 */
        const val INDIGO_MIN = 0f

        /** 蓝靛配比上限（判据②）。 */
        const val INDIGO_MAX = 1f

        /** 五倍子项冷调权重：五倍子越低越冷（判据③）。 */
        const val GALL_COOL_WEIGHT = 0.45f

        /** 蓝靛项冷调权重（判据③）。 */
        const val INDIGO_WEIGHT = 0.55f

        /** 冷调下限（判据③）。 */
        const val COOL_MIN = 0f

        /** 冷调上限（判据③）。 */
        const val COOL_MAX = 1f

        /** 锈蚀闸门：五倍子严格大于 0.8 才计入（判据④）。 */
        const val RUSTY_GATE = 0.8f
    }

    /** 当前蓝黑快照（不可变，外部只读）。 */
    var state: BlueblackState = BlueblackState(
        spec = BlueblackSpec(gallRatio = GALL_MIN, indigoMix = INDIGO_MIN),
        coolness = 0f,
        rusty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkblueblackStage = InkblueblackStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkblueblackMark = InkblueblackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkblueblackStats = InkblueblackStats.Empty
        private set

    /** 当前五倍子占比（已钳制）。 */
    private var gall: Float = GALL_MIN

    /** 当前蓝靛配比（已钳制）。 */
    private var indigo: Float = INDIGO_MIN

    /** 是否已设五倍子占比（判据⑥ Empty 口径）。 */
    private var gallKnown: Boolean = false

    /** 是否已设蓝靛；未设前不触发锈蚀标记，避免空数据误报。 */
    private var indigoKnown: Boolean = false

    /** 当前锈蚀标记（快照回读）。 */
    private var rusty: Boolean = false

    /** 当前冷调（快照回读）。 */
    private var coolness: Float = 0f

    /** 上一条原始五倍子；用于判据⑤幂等比对。 */
    private var rawGall: Float? = null

    /** 上一条原始蓝靛；用于判据⑤幂等比对。 */
    private var rawIndigo: Float? = null

    /** 降级置位：发生过 clamped / rusty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkblueblackEvent): BlueblackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkblueblackEvent.SetGall -> onSetGall(event.v)
            is InkblueblackEvent.SetIndigo -> onSetIndigo(event.v)
            InkblueblackEvent.Reset -> onReset()
        }
    }

    private fun onSetGall(v: Float): BlueblackState {
        if (stage == InkblueblackStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("五倍子占比非有限值：$v")
            return state
        }
        gallKnown = true

        // 判据⑤：连续同五倍子同蓝靛幂等，早退不改状态，避免重复累加锈蚀 / 钳制计数。
        val idempotent = rawGall != null && rawGall == v && rawIndigo != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblueblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < GALL_MIN || v > GALL_MAX
        gall = v.coerceIn(GALL_MIN, GALL_MAX)
        rawGall = v

        recomputeCoolness()
        // 判据④：次维蓝靛未上报时不据默认零值判锈蚀；齐套后按 false→true 跃迁落账一次。
        val wasRusty = rusty
        val rustyNow = indigoKnown && gall > RUSTY_GATE
        rusty = rustyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkblueblackMark.CLAMPED
            }
            rustyNow -> {
                degraded = true
                if (!wasRusty) {
                    stats = stats.copy(rustyCount = stats.rustyCount + 1)
                }
                lastMark = InkblueblackMark.RUSTY
            }
            else -> lastMark = InkblueblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIndigo(v: Float): BlueblackState {
        if (stage == InkblueblackStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("蓝靛配比非有限值：$v")
            return state
        }
        // 判据⑥：未设五倍子占比时蓝靛上报被拒，快照保持 Empty。
        if (!gallKnown) {
            return reject()
        }
        indigoKnown = true

        // 判据⑤：连续同蓝靛同五倍子幂等，早退不改状态。
        val idempotent = rawGall != null && rawIndigo != null && rawIndigo == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblueblackMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < INDIGO_MIN || v > INDIGO_MAX
        indigo = v.coerceIn(INDIGO_MIN, INDIGO_MAX)
        rawIndigo = v

        recomputeCoolness()
        val wasRusty = rusty
        val rustyNow = gall > RUSTY_GATE
        rusty = rustyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkblueblackMark.CLAMPED
        } else {
            lastMark = InkblueblackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：冷调 = min(1, (1 − 五倍子)×0.45 + 蓝靛×0.55)，再钳到 [0, 1]。 */
    private fun recomputeCoolness() {
        val gallPart = (GALL_MAX - gall) * GALL_COOL_WEIGHT
        val indigoPart = indigo * INDIGO_WEIGHT
        val rawCool = gallPart + indigoPart
        coolness = min(COOL_MAX, rawCool.coerceIn(COOL_MIN, COOL_MAX))
    }

    private fun onReset(): BlueblackState {
        gall = GALL_MIN
        indigo = INDIGO_MIN
        gallKnown = false
        indigoKnown = false
        rusty = false
        coolness = 0f
        rawGall = null
        rawIndigo = null
        degraded = false
        stage = InkblueblackStage.Empty
        reason = null
        lastMark = InkblueblackMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkblueblackStage.Failed) {
            return
        }
        stage = when {
            !gallKnown -> InkblueblackStage.Empty
            degraded -> InkblueblackStage.Degraded
            else -> InkblueblackStage.Ready
        }
    }

    private fun reject(): BlueblackState {
        lastMark = InkblueblackMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkblueblackStage.Failed
        lastMark = InkblueblackMark.INVALID
    }

    private fun publish(): BlueblackState {
        state = BlueblackState(
            spec = BlueblackSpec(gallRatio = gall, indigoMix = indigo),
            coolness = coolness,
            rusty = rusty,
        )
        return state
    }
}
