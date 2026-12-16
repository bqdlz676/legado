package io.legado.app.core.text.layout.chronicle

/** 节气所属季；每季六节。 */
enum class Season(val label: String) {
    SPRING("春"), SUMMER("夏"), AUTUMN("秋"), WINTER("冬")
}

/**
 * 单个节气。
 *
 * @property index 立春起序位 0–23。
 * @property name 节气名。
 * @property longitude 分界黄经，归一到 [0, 360)。
 * @property season 所属季。
 */
data class SolarTerm(
    val index: Int,
    val name: String,
    val longitude: Double,
    val season: Season,
)

/**
 * 黄经归一结论。
 *
 * @property value 归一后的黄经 [0, 360)；非法输入归 0。
 * @property normalized 发生过回卷归一（原值不在 [0, 360)）。
 * @property invalid 输入非有限（NaN / ±Infinity）。
 * @property assumed 非法输入兜底归 0 留痕。
 */
data class NormalizedLongitude(
    val value: Double,
    val normalized: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
)

/**
 * 黄经落节结论。
 *
 * @property term 命中的节气；越界 / 非法时为 null。
 * @property invalid 黄经非有限或归一位次越界。
 */
data class TermMatch(val term: SolarTerm?, val invalid: Boolean)

/** 二十四节气表：立春 315° 起每 15° 一节，春夏秋冬各六。 */
val Terms: List<SolarTerm> = buildList {
    val rows = listOf(
        Triple("立春", 315.0, Season.SPRING),
        Triple("雨水", 330.0, Season.SPRING),
        Triple("惊蛰", 345.0, Season.SPRING),
        Triple("春分", 0.0, Season.SPRING),
        Triple("清明", 15.0, Season.SPRING),
        Triple("谷雨", 30.0, Season.SPRING),
        Triple("立夏", 45.0, Season.SUMMER),
        Triple("小满", 60.0, Season.SUMMER),
        Triple("芒种", 75.0, Season.SUMMER),
        Triple("夏至", 90.0, Season.SUMMER),
        Triple("小暑", 105.0, Season.SUMMER),
        Triple("大暑", 120.0, Season.SUMMER),
        Triple("立秋", 135.0, Season.AUTUMN),
        Triple("处暑", 150.0, Season.AUTUMN),
        Triple("白露", 165.0, Season.AUTUMN),
        Triple("秋分", 180.0, Season.AUTUMN),
        Triple("寒露", 195.0, Season.AUTUMN),
        Triple("霜降", 210.0, Season.AUTUMN),
        Triple("立冬", 225.0, Season.WINTER),
        Triple("小雪", 240.0, Season.WINTER),
        Triple("大雪", 255.0, Season.WINTER),
        Triple("冬至", 270.0, Season.WINTER),
        Triple("小寒", 285.0, Season.WINTER),
        Triple("大寒", 300.0, Season.WINTER),
    )
    rows.forEachIndexed { i, (name, lon, season) ->
        add(SolarTerm(i, name, normalizeDegrees(lon), season))
    }
}

/** 按黄经基位（0, 15, …, 345）索引的快查表；基位 = floor(lon / 15)。 */
private val termByBase: List<SolarTerm> = Terms.sortedBy { it.longitude }

/**
 * 归一黄经到 [0, 360)。
 *
 * 非有限输入不抛异常：归 0，同时标 [NormalizedLongitude.invalid] 与
 * [NormalizedLongitude.assumed]，供上层统计兜底次数。
 */
fun normalizeLongitude(lon: Double): NormalizedLongitude {
    if (!lon.isFinite()) {
        return NormalizedLongitude(value = 0.0, normalized = false, invalid = true, assumed = true)
    }
    val wrapped = normalizeDegrees(lon)
    val normalized = lon < 0.0 || lon >= 360.0
    return NormalizedLongitude(value = wrapped, normalized = normalized, invalid = false, assumed = false)
}

/**
 * 取黄经落在哪一节；区间左闭右开 [lon_i, lon_i + 15)。
 *
 * 例：315.0 归立春、330.0 归雨水；329.999 仍归立春。非法黄经判 [TermMatch.invalid]。
 */
fun termAt(lon: Double): TermMatch {
    val norm = normalizeLongitude(lon)
    if (norm.invalid) return TermMatch(term = null, invalid = true)
    val base = (norm.value / 15.0).toInt()
    if (base < 0 || base >= termByBase.size) return TermMatch(term = null, invalid = true)
    return TermMatch(term = termByBase[base], invalid = false)
}
