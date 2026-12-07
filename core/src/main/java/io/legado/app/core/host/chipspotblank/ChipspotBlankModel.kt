package io.legado.app.core.host.chipspotblank

/**
 * 镇纸兜底纯计算模型：六种异常输入各返回确定对象，禁止 null、禁止抛异常。
 *
 * 为什么兜底也要收口为对象：上层接线不能对每批数据先判空再判坏；模型把空、零、负、
 * NaN、极巨、极微六种情形都落到确定归因与折算值，下游只按归因码分支即可。
 * 适用条件：面积平方毫米、高度毫米、密度克每立方厘米；纯 JVM，无平台依赖。
 */

/** 兜底归因枚举：EMPTY 空镇纸；ZERO_AREA 零底面积；NEGATIVE_HEIGHT 负高度；
 *  ALL_NAN 参数全 NaN；OVERSIZE 极巨超上限；UNDERSIZE 极微低于下限；READY 正常；INVALID 兜底非法。 */
enum class ChipspotBlankReason {
    EMPTY,
    ZERO_AREA,
    NEGATIVE_HEIGHT,
    ALL_NAN,
    OVERSIZE,
    UNDERSIZE,
    READY,
    INVALID,
}

/** 兜底严重度：LOW 正常；MID 可现场补录修正；HIGH 须退回登记重测。 */
enum class ChipspotSeverity(val level: Int) {
    LOW(1),
    MID(2),
    HIGH(3),
}

/** 兜底折算边界常数：与形制包同一套石料量程，便于坏数据按同一口径夹回可用区间。 */
object ChipspotBlankBounds {
    /** 底面积下限（平方毫米）。 */
    const val MIN_AREA_MM2 = 200.0
    /** 底面积上限（平方毫米）。 */
    const val MAX_AREA_MM2 = 20000.0
    /** 高度下限（毫米）。 */
    const val MIN_HEIGHT_MM = 8.0
    /** 高度上限（毫米）。 */
    const val MAX_HEIGHT_MM = 120.0
    /** 密度下限（克每立方厘米）。 */
    const val MIN_DENSITY = 1.8
    /** 密度上限（克每立方厘米）。 */
    const val MAX_DENSITY = 3.2
}

/**
 * 兜底结论（不可变；数值字段均有确定默认值，禁止 null 兜底）。
 *
 * @property reason 归因码；@property recovered 是否经夹取折算；
 * @property severity 严重度；@property fatal 是否须退回登记；
 * @property messageKey 提示文案键；@property adviceKey 处置建议键；
 * @property areaMm2 折算后底面积；@property heightMm 折算后高度；@property density 折算后密度。
 */
data class ChipspotBlankResult(
    val reason: ChipspotBlankReason = ChipspotBlankReason.INVALID,
    val recovered: Boolean = false,
    val severity: ChipspotSeverity = ChipspotSeverity.LOW,
    val fatal: Boolean = false,
    val recoveredCount: Int = 0,
    val messageKey: String = "",
    val adviceKey: String = "",
    val areaMm2: Double = 0.0,
    val heightMm: Double = 0.0,
    val density: Double = 0.0,
)

/** 纯计算模型：无状态、不读系统钟、不做 IO，便于逐条对照单测。 */
object ChipspotBlankModel {

    /** 任一参数为 NaN 即按非数收口：NaN 参与大小比较恒假，先拦截避免漏进极巨极微判定。 */
    fun hasNaN(areaMm2: Double, heightMm: Double, density: Double): Boolean =
        areaMm2.isNaN() || heightMm.isNaN() || density.isNaN()

    /** 三个参数全为零：登记表整行留空，按空镇纸收口。 */
    fun allZero(areaMm2: Double, heightMm: Double, density: Double): Boolean =
        areaMm2 == 0.0 && heightMm == 0.0 && density == 0.0

    /** 三项是否都在量程内：供主判定与兜底分支共用同一套边界口径，避免两处各写一套。 */
    fun inBounds(areaMm2: Double, heightMm: Double, density: Double): Boolean =
        areaMm2 in ChipspotBlankBounds.MIN_AREA_MM2..ChipspotBlankBounds.MAX_AREA_MM2 &&
            heightMm in ChipspotBlankBounds.MIN_HEIGHT_MM..ChipspotBlankBounds.MAX_HEIGHT_MM &&
            density in ChipspotBlankBounds.MIN_DENSITY..ChipspotBlankBounds.MAX_DENSITY

    /** 夹取到区间内：越界值压回最近边界；NaN 先落下限避免传出非数。 */
    fun clamp(value: Double, lo: Double, hi: Double): Double = when {
        value.isNaN() -> lo
        value < lo -> lo
        value > hi -> hi
        else -> value
    }

    /** 需夹取字段数：逐项判断是否越界或非数，返回 0–3，供注记说明坏在几项。 */
    fun clampCount(areaMm2: Double, heightMm2: Double, density: Double): Int {
        val areaBad = areaMm2.isNaN() || areaMm2 < ChipspotBlankBounds.MIN_AREA_MM2 ||
            areaMm2 > ChipspotBlankBounds.MAX_AREA_MM2
        val heightBad = heightMm2.isNaN() || heightMm2 < ChipspotBlankBounds.MIN_HEIGHT_MM ||
            heightMm2 > ChipspotBlankBounds.MAX_HEIGHT_MM
        val densityBad = density.isNaN() || density < ChipspotBlankBounds.MIN_DENSITY ||
            density > ChipspotBlankBounds.MAX_DENSITY
        return listOf(areaBad, heightBad, densityBad).count { it }
    }

    /**
     * 情形判定：按全 NaN → 全零 → 零面积 → 负高度 → 极巨 → 极微 的先后收口。
     * 理由：先收口最缺数据的情形，避免 NaN 参与大小比较误判成极微；
     * 零面积优先于负高度，是因为受压面积为零会让一切压强折算失去分母。
     */
    fun classify(areaMm2: Double, heightMm: Double, density: Double): ChipspotBlankReason {
        if (hasNaN(areaMm2, heightMm, density)) return ChipspotBlankReason.ALL_NAN
        if (allZero(areaMm2, heightMm, density)) return ChipspotBlankReason.EMPTY
        if (areaMm2 == 0.0) return ChipspotBlankReason.ZERO_AREA
        if (heightMm < 0.0) return ChipspotBlankReason.NEGATIVE_HEIGHT
        val oversize = areaMm2 > ChipspotBlankBounds.MAX_AREA_MM2 ||
            heightMm > ChipspotBlankBounds.MAX_HEIGHT_MM ||
            density > ChipspotBlankBounds.MAX_DENSITY
        if (oversize) return ChipspotBlankReason.OVERSIZE
        val undersize = areaMm2 < ChipspotBlankBounds.MIN_AREA_MM2 ||
            heightMm < ChipspotBlankBounds.MIN_HEIGHT_MM ||
            density < ChipspotBlankBounds.MIN_DENSITY
        if (undersize) return ChipspotBlankReason.UNDERSIZE
        return ChipspotBlankReason.READY
    }

    /** 严重度映射：零面积与负高度属录入笔误，可现场补录；空、非数、越界须退回重测。 */
    fun severityOf(reason: ChipspotBlankReason): ChipspotSeverity = when (reason) {
        ChipspotBlankReason.READY -> ChipspotSeverity.LOW
        ChipspotBlankReason.ZERO_AREA, ChipspotBlankReason.NEGATIVE_HEIGHT -> ChipspotSeverity.MID
        else -> ChipspotSeverity.HIGH
    }

    /** 是否致命须退回：MID 及以下可在原记录上修正，HIGH 一律退回登记侧重测。 */
    fun isFatal(reason: ChipspotBlankReason): Boolean =
        severityOf(reason) == ChipspotSeverity.HIGH

    /** 主收口：归因后把三项参数夹回量程，返回确定对象；任何分支都不抛异常、不吐 null。 */
    fun compute(areaMm2: Double, heightMm: Double, density: Double): ChipspotBlankResult {
        val reason = classify(areaMm2, heightMm, density)
        val safeArea = clamp(areaMm2, ChipspotBlankBounds.MIN_AREA_MM2, ChipspotBlankBounds.MAX_AREA_MM2)
        val safeHeight = clamp(heightMm, ChipspotBlankBounds.MIN_HEIGHT_MM, ChipspotBlankBounds.MAX_HEIGHT_MM)
        val safeDensity = clamp(density, ChipspotBlankBounds.MIN_DENSITY, ChipspotBlankBounds.MAX_DENSITY)
        val recovered = reason != ChipspotBlankReason.READY
        val severity = severityOf(reason)
        val fatal = isFatal(reason)
        val recoveredFields = clampCount(areaMm2, heightMm, density)
        return when (reason) {
            ChipspotBlankReason.ALL_NAN -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.nan",
                adviceKey = "chipspot.blank.advice.nan",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.EMPTY -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.empty",
                adviceKey = "chipspot.blank.advice.empty",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.ZERO_AREA -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.area.zero",
                adviceKey = "chipspot.blank.advice.area",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.NEGATIVE_HEIGHT -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.height.negative",
                adviceKey = "chipspot.blank.advice.height",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.OVERSIZE -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.oversize",
                adviceKey = "chipspot.blank.advice.oversize",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.UNDERSIZE -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.undersize",
                adviceKey = "chipspot.blank.advice.undersize",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
            ChipspotBlankReason.READY -> ChipspotBlankResult(
                reason = reason,
                recovered = false,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.ready",
                adviceKey = "chipspot.blank.advice.ready",
                areaMm2 = areaMm2,
                heightMm = heightMm,
                density = density,
            )
            ChipspotBlankReason.INVALID -> ChipspotBlankResult(
                reason = reason,
                recovered = true,
                severity = severity,
                fatal = fatal,
                recoveredCount = recoveredFields,
                messageKey = "chipspot.blank.invalid",
                adviceKey = "chipspot.blank.advice.invalid",
                areaMm2 = safeArea,
                heightMm = safeHeight,
                density = safeDensity,
            )
        }
    }
}
