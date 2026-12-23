package io.legado.app.core.host.inkpararealgar

import kotlin.math.min

/**
 * 雌黄显色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿粉 / 日照钳制、
 * 明黄显色折算与转橙判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① powderRatio 钳到 [0, 1]，越界计 clamped。
 * - ② sunlightHours 钳到 [0, 24]，越界计 clamped。
 * - ③ yellow = min(1, 矿粉×0.75 + (24-日照)/24×0.25)，钳到 [0, 1]。
 * - ④ sunlightHours > 16 时 orangeShift=true，计 orangeShift。
 * - ⑤ 同粉同日幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / orangeShift）/ Empty（未设矿粉）/ Failed。
 */
class InkpararealgarHost {

    private companion object {
        /** 矿粉比例下限（判据①）。 */
        const val POWDER_MIN = 0f

        /** 矿粉比例上限（判据①）。 */
        const val POWDER_MAX = 1f

        /** 日照时数下限（小时，判据②）。 */
        const val SUN_MIN = 0

        /** 日照时数上限（小时，判据②）。 */
        const val SUN_MAX = 24

        /** 日照折算基准：满日照 24 小时（判据③）。 */
        const val SUN_BASE = 24f

        /** 矿粉项权重（判据③）。 */
        const val POWDER_WEIGHT = 0.75f

        /** 日照项权重（判据③）。 */
        const val SUN_WEIGHT = 0.25f

        /** 显色归一上限（判据③）。 */
        const val YELLOW_MAX = 1f

        /** 转橙日照闸门：日照严格大于该值判转橙（判据④）。 */
        const val ORANGE_SUN_GATE = 16
    }

    /** 当前雌黄快照（不可变，外部只读）。 */
    var state: PararealgarState = PararealgarState(
        spec = PararealgarSpec(powderRatio = POWDER_MIN, sunlightHours = SUN_MIN),
        yellow = 0f,
        orangeShift = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpararealgarStage = InkpararealgarStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpararealgarMark = InkpararealgarMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpararealgarStats = InkpararealgarStats.Empty
        private set

    /** 当前矿粉比例（已钳制）。 */
    private var powder: Float = POWDER_MIN

    /** 当前日照时数（已钳制）。 */
    private var sun: Int = SUN_MIN

    /** 是否已设矿粉（判据⑥ Empty 口径）。 */
    private var powderKnown: Boolean = false

    /** 是否已设日照；未设前不触发转橙标记，避免空数据误报。 */
    private var sunKnown: Boolean = false

    /** 当前转橙标记（快照回读）。 */
    private var orangeShift: Boolean = false

    /** 当前明黄显色（快照回读）。 */
    private var yellow: Float = 0f

    /** 上一条原始矿粉比例；用于判据⑤幂等比对。 */
    private var rawPowder: Float? = null

    /** 上一条原始日照时数；用于判据⑤幂等比对。 */
    private var rawSun: Int? = null

    /** 降级置位：发生过 clamped / orangeShift 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpararealgarEvent): PararealgarState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpararealgarEvent.SetPowder -> onSetPowder(event.v)
            is InkpararealgarEvent.SetSun -> onSetSun(event.n)
            InkpararealgarEvent.Reset -> onReset()
        }
    }

    private fun onSetPowder(v: Float): PararealgarState {
        if (stage == InkpararealgarStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("矿粉比例非有限值：$v")
            return state
        }
        powderKnown = true

        // 判据⑤：另一维度未设时按本维度重复口径计幂等；已设则须两维都与上次原始入参一致。
        val idempotent = rawPowder != null && rawPowder == v && (rawSun == null || rawSun == sun)
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpararealgarMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < POWDER_MIN || v > POWDER_MAX
        powder = v.coerceIn(POWDER_MIN, POWDER_MAX)
        rawPowder = v

        recomputeYellow()
        // 转橙归属日照维度：矿粉事件只回读标记，不重复累计 orangeShiftCount，避免同态双计。
        orangeShift = sunKnown && sun > ORANGE_SUN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpararealgarMark.CLAMPED
            }
            orangeShift -> {
                degraded = true
                lastMark = InkpararealgarMark.ORANGESHIFT
            }
            else -> lastMark = InkpararealgarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSun(n: Int): PararealgarState {
        if (stage == InkpararealgarStage.Failed) {
            return reject()
        }
        // 判据⑥：未设矿粉时日照上报被拒，快照保持 Empty。
        if (!powderKnown) {
            return reject()
        }
        sunKnown = true

        // 判据⑤：连续同日同粉幂等，早退不改状态。
        val idempotent = rawPowder != null && rawSun != null && rawSun == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpararealgarMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SUN_MIN || n > SUN_MAX
        sun = n.coerceIn(SUN_MIN, SUN_MAX)
        rawSun = n

        recomputeYellow()
        orangeShift = sun > ORANGE_SUN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpararealgarMark.CLAMPED
            }
            orangeShift -> {
                degraded = true
                stats = stats.copy(orangeShiftCount = stats.orangeShiftCount + 1)
                lastMark = InkpararealgarMark.ORANGESHIFT
            }
            else -> lastMark = InkpararealgarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：显色 = min(1, 矿粉×0.75 + (24-日照)/24×0.25)，再钳到 [0, 1]。 */
    private fun recomputeYellow() {
        val powderPart = powder * POWDER_WEIGHT
        val sunPart = (SUN_BASE - sun.toFloat()) / SUN_BASE * SUN_WEIGHT
        val rawYellow = powderPart + sunPart
        yellow = min(YELLOW_MAX, rawYellow.coerceIn(0f, YELLOW_MAX))
    }

    private fun onReset(): PararealgarState {
        powder = POWDER_MIN
        sun = SUN_MIN
        powderKnown = false
        sunKnown = false
        orangeShift = false
        yellow = 0f
        rawPowder = null
        rawSun = null
        degraded = false
        stage = InkpararealgarStage.Empty
        reason = null
        lastMark = InkpararealgarMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpararealgarStage.Failed) {
            return
        }
        stage = when {
            !powderKnown -> InkpararealgarStage.Empty
            degraded -> InkpararealgarStage.Degraded
            else -> InkpararealgarStage.Ready
        }
    }

    private fun reject(): PararealgarState {
        lastMark = InkpararealgarMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkpararealgarStage.Failed
        lastMark = InkpararealgarMark.INVALID
    }

    private fun publish(): PararealgarState {
        state = PararealgarState(
            spec = PararealgarSpec(powderRatio = powder, sunlightHours = sun),
            yellow = yellow,
            orangeShift = orangeShift,
        )
        return state
    }
}
