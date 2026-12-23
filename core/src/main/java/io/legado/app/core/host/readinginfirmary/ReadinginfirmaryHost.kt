package io.legado.app.core.host.readinginfirmary

import kotlin.math.max

/**
 * 阅览室医务所状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制
 * 与劳损 / 投诉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统
 * 时钟、不碰平台类型、不启协程、不做 IO）。
 *
 * 迁移要点（对应派单判据）：
 * - ① restRatio 钳到 [0, 1]，越界计 clamped。
 * - ② complaintCap ∈ [1, 16]，构造入参越界先钳到合法区间。
 * - ③ strain = max(0, strain + 0.25 − r×0.5)，取 0 下界。
 * - ④ complaints > complaintCap（严格大于）判 Strained，计 strained。
 * - ⑤ 同 r 同 stage 再入幂等，strain 不变；complaints 只在 Complain 时 +1。
 * - ⑥ 四态 Fresh / Strained / Treated / Closed 穷尽。
 *
 * @param initial 构造入参规格；投诉上限越界在构造时先钳到 [1, 16]，后续事件在此基线上迁移。
 */
class ReadinginfirmaryHost(initial: InfirmarySpec) {

    private companion object {
        /** 休养比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 休养比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 投诉上限下限（判据②）。 */
        const val CAP_MIN = 1

        /** 投诉上限上限（判据②）。 */
        const val CAP_MAX = 16

        /** 单次休养叠加的基础劳损（判据③）。 */
        const val STRAIN_STEP = 0.25f

        /** 休养比例对劳损的抵消系数（判据③）。 */
        const val RATIO_OFFSET = 0.5f
    }

    /** 构造基线休养比例（钳制后），Reset 不清基线。 */
    private val baseRatio: Float = initial.restRatio.coerceIn(RATIO_MIN, RATIO_MAX)

    /** 构造基线投诉上限（钳制后），运行期不再变更。 */
    private val baseCap: Int = initial.complaintCap.coerceIn(CAP_MIN, CAP_MAX)

    /** 当前休养比例（钳制后）。 */
    private var ratio: Float = baseRatio

    /** 当前投诉上限（构造钳制后）。 */
    private val cap: Int = baseCap

    /** 当前劳损度，下界 0（判据③）。 */
    private var strain: Float = 0f

    /** 累计投诉数，仅 Complain 自增（判据⑤）。 */
    private var complaints: Int = 0

    /** 是否处于诊疗康复态；下一次 Rest / Complain 清除（判据⑥ Treated）。 */
    private var treatedFlag: Boolean = false

    /** 是否处于复位态；Reset 后置位，下一条非复位事件清除（判据⑥ Closed）。 */
    private var closedFlag: Boolean = false

    /** 上一条原始休养比例；用于判据⑤幂等比对。 */
    private var lastRawR: Float? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同 stage 再入」比对。 */
    private var lastStage: InfirmaryStage? = null

    /** 当前医务所快照（不可变，外部只读）。 */
    var state: InfirmaryState = InfirmaryState(
        spec = InfirmarySpec(restRatio = ratio, complaintCap = cap),
        strain = strain,
        complaints = complaints,
    )
        private set

    /** 宿主显式阶段：Fresh / Strained / Treated / Closed。 */
    var stage: InfirmaryStage = InfirmaryStage.Fresh
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InfirmaryMark = InfirmaryMark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinginfirmaryStats = ReadinginfirmaryStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InfirmaryEvent): InfirmaryState {
        stats = stats.bump(ReadinginfirmaryStats.Kind.EVENT)
        return when (event) {
            is InfirmaryEvent.Rest -> onRest(event.r)
            InfirmaryEvent.Complain -> onComplain()
            InfirmaryEvent.markHealthy -> onMarkHealthy()
            InfirmaryEvent.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): InfirmaryState = state

    private fun onRest(r: Float): InfirmaryState {
        if (r.isNaN() || r.isInfinite()) {
            invalidate("休养比例非有限值：$r")
            return state
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        val idempotent = isIdempotent(rawR = r)
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        closedFlag = false
        treatedFlag = false

        // 判据③：非幂等才推劳损；判据⑤：同 r 连入 strain 不变。
        if (!idempotent) {
            strain = max(0f, strain + STRAIN_STEP - ratio * RATIO_OFFSET)
        }

        when {
            clamped -> {
                lastMark = InfirmaryMark.CLAMPED
                stats = stats.bump(ReadinginfirmaryStats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = InfirmaryMark.IDEMPOTENT
                stats = stats.bump(ReadinginfirmaryStats.Kind.IDEMPOTENT)
            }
            else -> lastMark = InfirmaryMark.PLAIN
        }
        stats = stats.bump(ReadinginfirmaryStats.Kind.SUCCESS)
        refreshStage()
        rememberRaw(rawR = r)
        return publish()
    }

    private fun onComplain(): InfirmaryState {
        complaints += 1
        closedFlag = false
        treatedFlag = false

        if (complaints > cap) {
            lastMark = InfirmaryMark.STRAINED
            stats = stats.bump(ReadinginfirmaryStats.Kind.STRAINED)
        } else {
            lastMark = InfirmaryMark.PLAIN
        }
        stats = stats.bump(ReadinginfirmaryStats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onMarkHealthy(): InfirmaryState {
        strain = 0f
        treatedFlag = true
        closedFlag = false
        lastMark = InfirmaryMark.TREATED
        stats = stats.bump(ReadinginfirmaryStats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onReset(): InfirmaryState {
        strain = 0f
        complaints = 0
        treatedFlag = false
        closedFlag = true
        lastRawR = null
        lastStage = null
        reason = null
        stage = InfirmaryStage.Closed
        lastMark = InfirmaryMark.PLAIN
        return publish()
    }

    /** 判据⑤幂等：原始 r 与处置落定 stage 全等再入。 */
    private fun isIdempotent(rawR: Float): Boolean =
        lastRawR != null && lastStage != null && lastRawR == rawR && lastStage == stage

    private fun rememberRaw(rawR: Float) {
        lastRawR = rawR
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            closedFlag -> InfirmaryStage.Closed
            treatedFlag -> InfirmaryStage.Treated
            complaints > cap -> InfirmaryStage.Strained
            else -> InfirmaryStage.Fresh
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = InfirmaryMark.INVALID
        stats = stats.bump(ReadinginfirmaryStats.Kind.REJECTED)
    }

    private fun publish(): InfirmaryState {
        state = InfirmaryState(
            spec = InfirmarySpec(restRatio = ratio, complaintCap = cap),
            strain = strain,
            complaints = complaints,
        )
        return state
    }
}
