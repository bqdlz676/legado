package io.legado.app.core.host.pondblank

import kotlin.math.abs
import kotlin.math.min

/** 宿主状态：Empty 初始；Ready 检出并兜底完成；Failed 本域不抛错，异常输入也落确定结论。 */
enum class PondBlankStage { Empty, Ready, Failed }

/**
 * 病态断面兜底状态机（纯 JVM，不读钟、不 IO）。
 *
 * 六类输入：空断面 / 零坡 / 负宽 / 全 NaN / 极巨 / 极微，每类都折算成有限确定值，
 * 不出 null、不出 NaN、不出无穷、不崩。
 * 为什么类别有固定顺位：同一组输入可能同时踩两类（负宽又巨量），顺位写死保证结论可复算；
 * 顺位为 空断面 → 全 NaN → 负宽 → 零坡 → 极巨 → 极微 → 正常。
 */
class PondblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: PondBlankOutcome = emptyOutcome()
        private set

    /** 宿主状态。 */
    var stage: PondBlankStage = PondBlankStage.Empty
        private set

    /** 最近一次归因码序数；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 只读累计台账。 */
    var stats: PondblankStats = PondblankStats.Empty
        private set

    /** 事件入口：Inspect 检兜底，Reset 回空态。 */
    fun dispatch(event: PondBlankEvent) {
        when (event) {
            is PondBlankEvent.Inspect -> inspect(event)
            is PondBlankEvent.Reset -> reset()
        }
    }

    private fun inspect(e: PondBlankEvent.Inspect) {
        val inp = e.input
        val present = listOfNotNull(inp.width, inp.depth, inp.slope, inp.area, inp.leakage)
        val outcome = when {
            present.isEmpty() -> emptySection()
            present.all { it.isNaN() } -> allNan()
            else -> classifyAndNormalize(inp)
        }
        state = outcome
        stage = PondBlankStage.Ready
        reasonCode = outcome.kind.ordinal
        stats = stats.record(outcome)
    }

    /** 按顺位定类别，并把五个维度逐一折算成有限哨兵值。 */
    private fun classifyAndNormalize(inp: PondBlankInput): PondBlankOutcome {
        val widthNeg = isNegative(inp.width)
        val depthNeg = isNegative(inp.depth)
        val zeroSlope = inp.slope != null && inp.slope == 0.0 && !inp.slope.isNaN()
        val finitePresent = listOfNotNull(inp.width, inp.depth, inp.slope, inp.area, inp.leakage)
            .filter { !it.isNaN() && !it.isInfinite() }
        val huge = finitePresent.any { abs(it) > HUGE_THRESHOLD }
        val tiny = finitePresent.any { it > 0.0 && it < TINY_THRESHOLD }
        val kind = when {
            widthNeg || depthNeg -> BlankKind.NEGATIVE_WIDTH
            zeroSlope -> BlankKind.ZERO_SLOPE
            huge -> BlankKind.HUGE_VALUE
            tiny -> BlankKind.TINY_VALUE
            else -> BlankKind.NORMAL
        }
        val safeWidth = normalizeLinear(inp.width)
        val safeDepth = normalizeLinear(inp.depth)
        val safeSlope = normalizeSlope(inp.slope)
        val safeArea = normalizeLinear(inp.area)
        val safeLeakage = normalizeLeakage(inp.leakage)
        val touched = kind != BlankKind.NORMAL
        val reason = when {
            kind == BlankKind.NORMAL -> BlankReason.READY
            touched -> BlankReason.RECOVERED
            else -> BlankReason.FALLBACK_APPLIED
        }
        return PondBlankOutcome(
            kind = kind,
            reason = reason,
            resolved = true,
            fallbackUsed = touched,
            safeWidth = safeWidth,
            safeDepth = safeDepth,
            safeSlope = safeSlope,
            safeArea = safeArea,
            safeLeakage = safeLeakage,
            messageKey = "pondblank.${kind.name.lowercase()}",
        )
    }

    /** 空断面：五维全缺，全部回零哨兵，resolved 置否，壳层需提示补录。 */
    private fun emptySection(): PondBlankOutcome = PondBlankOutcome(
        kind = BlankKind.EMPTY_SECTION,
        reason = BlankReason.FALLBACK_APPLIED,
        resolved = false,
        fallbackUsed = true,
        safeWidth = 0.0,
        safeDepth = 0.0,
        safeSlope = 0.0,
        safeArea = 0.0,
        safeLeakage = 0.0,
        messageKey = "pondblank.empty",
    )

    /** 全 NaN：与空断面区分归因，值同样回零哨兵。 */
    private fun allNan(): PondBlankOutcome = PondBlankOutcome(
        kind = BlankKind.ALL_NAN,
        reason = BlankReason.FALLBACK_APPLIED,
        resolved = false,
        fallbackUsed = true,
        safeWidth = 0.0,
        safeDepth = 0.0,
        safeSlope = 0.0,
        safeArea = 0.0,
        safeLeakage = 0.0,
        messageKey = "pondblank.allnan",
    )

    /** 当前结论是否五个安全值全部有限；兜底链任一环节漏网都会在这里暴露。 */
    fun allFinite(): Boolean = with(state) {
        safeWidth.isFinite() && safeDepth.isFinite() && safeSlope.isFinite() &&
            safeArea.isFinite() && safeLeakage.isFinite()
    }

    /** 当前渗漏率是否落在合法 0..1；兜底后恒为真，留作壳层断言口径。 */
    fun leakageValid(): Boolean = state.safeLeakage in 0.0..1.0

    /** 当前结论可读摘要；空态回空串。 */
    fun describe(): String {
        if (state.kind == BlankKind.NORMAL && !state.resolved) return ""
        return "${state.kind}：宽 ${state.safeWidth}，深 ${state.safeDepth}，坡 ${state.safeSlope}"
    }

    /** 对外暴露线性维度归一规则；壳层预填表单时可先套同一哨兵口径，避免两套截断阈值。 */
    fun sanitizeLinear(v: Double?): Double = normalizeLinear(v)

    /** 当前结论是否命中任一类病态；正常且已解析为否。 */
    fun hasIssue(): Boolean = state.kind != BlankKind.NORMAL

    /** 当前结论是否经符号/截断恢复，而非原值可用。 */
    fun recovered(): Boolean = state.reason == BlankReason.RECOVERED

    /** 折算后底宽是否落在哨兵量程内；兜底后恒为真，留作量程断言。 */
    fun widthPlausible(): Boolean = state.safeWidth in 0.0..HUGE_CAP

    /** 折算后水深是否落在哨兵量程内。 */
    fun depthPlausible(): Boolean = state.safeDepth in 0.0..HUGE_CAP

    /** 折算后纵坡是否不小于最小坡哨兵。 */
    fun slopePlausible(): Boolean = state.safeSlope >= SLOPE_MIN

    /** 折算后面积是否落在哨兵量程内。 */
    fun areaPlausible(): Boolean = state.safeArea in 0.0..HUGE_CAP

    /** 折算后渗漏率是否落在 0..1 合法区间。 */
    fun leakagePlausible(): Boolean = state.safeLeakage in 0.0..1.0

    /** 五个安全维度是否全部通过量程与区间断言。 */
    fun allPlausible(): Boolean = widthPlausible() && depthPlausible() &&
        slopePlausible() && areaPlausible() && leakagePlausible()

    /** 五个安全维度紧凑表；空态回空表，键名与结论字段对齐。 */
    fun safeSummary(): Map<String, Double> = mapOf(
        "width" to state.safeWidth,
        "depth" to state.safeDepth,
        "slope" to state.safeSlope,
        "area" to state.safeArea,
        "leakage" to state.safeLeakage,
    )

    private fun isNegative(v: Double?): Boolean = v != null && !v.isNaN() && !v.isInfinite() && v < 0.0

    /** 线性维度归一：空/NaN/无穷回零；负值取绝对值；超巨截断；极微抬到最小哨兵。 */
    private fun normalizeLinear(v: Double?): Double {
        if (v == null || v.isNaN() || v.isInfinite()) return 0.0
        val absV = abs(v)
        val capped = min(absV, HUGE_CAP)
        return if (capped > 0.0 && capped < TINY_MIN) TINY_MIN else capped
    }

    /** 纵坡归一：坡必须为正，零坡/负坡抬到最小坡哨兵；极巨截断；极微抬到最小坡。 */
    private fun normalizeSlope(v: Double?): Double {
        if (v == null || v.isNaN() || v.isInfinite()) return SLOPE_MIN
        val absV = abs(v)
        val capped = min(absV, HUGE_CAP)
        return if (capped < SLOPE_MIN) SLOPE_MIN else capped
    }

    /** 渗漏率归一：夹到 0..1；空/NaN 回零；超 1 截断为 1。 */
    private fun normalizeLeakage(v: Double?): Double {
        if (v == null || v.isNaN() || v.isInfinite()) return 0.0
        return abs(v).coerceIn(0.0, 1.0)
    }

    private fun reset() {
        state = emptyOutcome()
        stage = PondBlankStage.Empty
        reasonCode = 0
    }

    private fun emptyOutcome(): PondBlankOutcome = PondBlankOutcome(
        kind = BlankKind.NORMAL,
        reason = BlankReason.READY,
        resolved = false,
        fallbackUsed = false,
        safeWidth = 0.0,
        safeDepth = 0.0,
        safeSlope = 0.0,
        safeArea = 0.0,
        safeLeakage = 0.0,
        messageKey = "pondblank.empty",
    )

    companion object {
        /** 极巨阈值：超过即按巨量截断，避免平方后溢出。 */
        const val HUGE_THRESHOLD = 1.0e12

        /** 极巨截断上限。 */
        const val HUGE_CAP = 1.0e12

        /** 极微阈值：正绝对值小于此值视为噪点。 */
        const val TINY_THRESHOLD = 1.0e-9

        /** 线性维度最小哨兵。 */
        const val TINY_MIN = 1.0e-9

        /** 纵坡最小哨兵：零坡无法算流速，必须抬到正数。 */
        const val SLOPE_MIN = 1.0e-6
    }
}
