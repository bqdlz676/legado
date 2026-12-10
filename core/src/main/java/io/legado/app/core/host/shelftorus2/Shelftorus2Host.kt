package io.legado.app.core.host.shelftorus2

import kotlin.math.min

/**
 * 圆环线脚第二版状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，系数 /
 * 珠串数钳制与成珠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型、不启协程、不做 IO）。
 *
 * 同名消歧：本类与无后缀 torus 包的 Host 分属两个包，互不 import（见 Model KDoc）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bulgeFactor 钳到 [0, 1]，越界计 clamped。
 * - ② beadCount 钳到 [1, 12]，越界计 clamped。
 * - ③ bulge = min(1, factor×0.7 + beads×0.025)，钳到 [0, 1]。
 * - ④ beads 为奇数且 bulge > 0.6（严格大于）判 Beaded，计 beaded。
 * - ⑤ 同 spec 同 stage 再入幂等，bulge 不变，计 idempotent。
 * - ⑥ 四态 Flat / Bulged / Beaded / Reset 穷尽。
 *
 * @param initial 构造入参规格；两维越界在构造时先钳到合法区间，后续事件在此基线上迁移。
 */
class Shelftorus2Host(initial: Torus2Spec) {

    private companion object {
        /** 鼓出系数下限（判据①）。 */
        const val FACTOR_MIN = 0f

        /** 鼓出系数上限（判据①）。 */
        const val FACTOR_MAX = 1f

        /** 珠串数下限（判据②）。 */
        const val BEAD_MIN = 1

        /** 珠串数上限（判据②）。 */
        const val BEAD_MAX = 12

        /** 鼓度归一上限（判据③）。 */
        const val BULGE_MAX = 1f

        /** 系数在鼓度中的权重（判据③）。 */
        const val FACTOR_WEIGHT = 0.7f

        /** 每颗珠串贡献的鼓度（判据③）。 */
        const val BEAD_UNIT = 0.025f

        /** 成珠鼓度阈值（判据④，严格大于）。 */
        const val BEADED_GATE = 0.6f
    }

    /** 构造基线系数（钳制后），Reset 不清基线。 */
    private val baseFactor: Float = initial.bulgeFactor.coerceIn(FACTOR_MIN, FACTOR_MAX)

    /** 构造基线珠串数（钳制后），Reset 不清基线。 */
    private val baseBeads: Int = initial.beadCount.coerceIn(BEAD_MIN, BEAD_MAX)

    /** 当前鼓出系数（钳制后）。 */
    private var factor: Float = baseFactor

    /** 当前珠串数（钳制后）。 */
    private var beads: Int = baseBeads

    /** 是否收到过非复位事件；未收到落 Flat（判据⑥）。 */
    private var everSet: Boolean = false

    /** 是否处于复位态；Reset 后置位，下一条 Set 事件清除（判据⑥ Reset）。 */
    private var resetFlag: Boolean = false

    /** 上一条原始系数；用于判据⑤幂等比对。 */
    private var lastRawFactor: Float? = null

    /** 上一条原始珠串数；用于判据⑤幂等比对。 */
    private var lastRawBeads: Int? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同 stage 再入」比对。 */
    private var lastStage: Torus2Stage? = null

    /** 上一帧成珠状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasBeaded: Boolean = false

    /** 当前环线快照（不可变，外部只读）。 */
    var state: Torus2State = Torus2State(
        spec = Torus2Spec(bulgeFactor = factor, beadCount = beads),
        bulge = computeBulge(),
        lastBead = beads,
    )
        private set

    /** 宿主显式阶段：Flat / Bulged / Beaded / Reset。 */
    var stage: Torus2Stage = Torus2Stage.Flat
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Torus2Mark = Torus2Mark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelftorus2Stats = Shelftorus2Stats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Torus2Event): Torus2State {
        stats = stats.bump(Shelftorus2Stats.Kind.EVENT)
        return when (event) {
            is Torus2Event.SetBulge -> onSetBulge(event.f)
            is Torus2Event.SetBeads -> onSetBeads(event.n)
            Torus2Event.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): Torus2State = state

    private fun onSetBulge(f: Float): Torus2State {
        if (f.isNaN() || f.isInfinite()) {
            invalidate("鼓出系数非有限值：$f")
            return state
        }

        val clamped = f < FACTOR_MIN || f > FACTOR_MAX
        factor = f.coerceIn(FACTOR_MIN, FACTOR_MAX)
        val idempotent = isIdempotent(rawFactor = f, rawBeads = beads)
        everSet = true
        resetFlag = false

        when {
            clamped -> {
                lastMark = Torus2Mark.CLAMPED
                stats = stats.bump(Shelftorus2Stats.Kind.CLAMPED)
            }
            evaluateBeaded() -> lastMark = Torus2Mark.BEADED
            idempotent -> {
                lastMark = Torus2Mark.IDEMPOTENT
                stats = stats.bump(Shelftorus2Stats.Kind.IDEMPOTENT)
            }
            else -> lastMark = Torus2Mark.PLAIN
        }
        stats = stats.bump(Shelftorus2Stats.Kind.SUCCESS)
        refreshStage()
        rememberRaw(rawFactor = f, rawBeads = beads)
        return publish()
    }

    private fun onSetBeads(n: Int): Torus2State {
        val clamped = n < BEAD_MIN || n > BEAD_MAX
        beads = n.coerceIn(BEAD_MIN, BEAD_MAX)
        val idempotent = isIdempotent(rawFactor = factor, rawBeads = n)
        everSet = true
        resetFlag = false

        when {
            clamped -> {
                lastMark = Torus2Mark.CLAMPED
                stats = stats.bump(Shelftorus2Stats.Kind.CLAMPED)
            }
            evaluateBeaded() -> lastMark = Torus2Mark.BEADED
            idempotent -> {
                lastMark = Torus2Mark.IDEMPOTENT
                stats = stats.bump(Shelftorus2Stats.Kind.IDEMPOTENT)
            }
            else -> lastMark = Torus2Mark.PLAIN
        }
        stats = stats.bump(Shelftorus2Stats.Kind.SUCCESS)
        refreshStage()
        rememberRaw(rawFactor = factor, rawBeads = n)
        return publish()
    }

    private fun onReset(): Torus2State {
        resetFlag = true
        everSet = false
        lastRawFactor = null
        lastRawBeads = null
        lastStage = null
        wasBeaded = false
        reason = null
        stage = Torus2Stage.Reset
        lastMark = Torus2Mark.PLAIN
        return publish()
    }

    /** 鼓度 = min(1, factor×0.7 + beads×0.025)，钳到 [0, 1]（判据③）。 */
    private fun computeBulge(): Float {
        val raw = factor * FACTOR_WEIGHT + beads * BEAD_UNIT
        return min(BULGE_MAX, raw.coerceIn(0f, BULGE_MAX))
    }

    /** 成珠判定：珠串奇数且鼓度严格大于 0.6（判据④）。 */
    private fun isBeaded(): Boolean = beads % 2 == 1 && computeBulge() > BEADED_GATE

    /** 合取从属标记：false→true 边沿才累计成珠计数，两个 setter 共用本段判定，同记录不双计。 */
    private fun evaluateBeaded(): Boolean {
        val next = isBeaded()
        if (next && !wasBeaded) {
            stats = stats.bump(Shelftorus2Stats.Kind.BEADED)
        }
        wasBeaded = next
        return next
    }

    /** 判据⑤幂等：原始 factor / beads / 处置落定 stage 三者全等再入。 */
    private fun isIdempotent(rawFactor: Float, rawBeads: Int): Boolean =
        lastRawFactor != null && lastRawBeads != null && lastStage != null &&
            lastRawFactor == rawFactor && lastRawBeads == rawBeads && lastStage == stage

    private fun rememberRaw(rawFactor: Float, rawBeads: Int) {
        lastRawFactor = rawFactor
        lastRawBeads = rawBeads
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            resetFlag -> Torus2Stage.Reset
            isBeaded() -> Torus2Stage.Beaded
            everSet -> Torus2Stage.Bulged
            else -> Torus2Stage.Flat
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = Torus2Mark.INVALID
        stats = stats.bump(Shelftorus2Stats.Kind.REJECTED)
    }

    private fun publish(): Torus2State {
        state = Torus2State(
            spec = Torus2Spec(bulgeFactor = factor, beadCount = beads),
            bulge = computeBulge(),
            lastBead = beads,
        )
        return state
    }
}
