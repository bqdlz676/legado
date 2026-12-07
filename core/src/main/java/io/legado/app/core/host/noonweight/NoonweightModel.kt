package io.legado.app.core.host.noonweight

/**
 * 段亮度双权重模型（纯数学，不取系统钟、不做 IO）。
 *
 * 每个段给两个原始量：minutes 持续分钟数（≥0），intensity 平均光强（≥0，有限数）。
 * 权重方案可切换：时长权重、光强权重、时长×光强双权重。排序与贡献分解都在 Host 完成。
 */

/** 待排序条目：segment 为段名，minutes 为段时长，intensity 为段内平均光强。 */
data class WeightEntry(
    val segment: String,
    val minutes: Int,
    val intensity: Double,
) {
    /** 时长必须非负；负时长说明上游边界算错，直接判非法。 */
    fun minutesValid(): Boolean = minutes >= 0

    /** 光强必须有限且非负；NaN 与负值都不参与加权。 */
    fun intensityValid(): Boolean = intensity.isFinite() && intensity >= 0.0

    /** 双权重原始乘积：Host 的 DUAL 方案直接复用，避免两处各写一遍乘法。 */
    fun dualProduct(): Double = minutes.toDouble() * intensity

    /** 条目口述描述：供日志展示，不参与排序。 */
    fun describe(): String = "$segment(${minutes}分, 光强 $intensity)"

    /** 是否零贡献条目：时长或光强任一为 0，双权重下必然零分。 */
    fun isZero(): Boolean = minutes == 0 || intensity == 0.0

    /** 归一化光强钳回 0..1：入参光强假设已在该区间，越界则按边界截断，不外溢。 */
    fun normalizedIntensity(): Double = intensity.coerceIn(0.0, 1.0)

    /** 光强是否为零：零光强段在光强与双权重方案下都沉底。 */
    fun zeroIntensity(): Boolean = intensity == 0.0
}

/** 三套可切权重方案；display 仅作展示，排序逻辑只看枚举。 */
enum class WeightScheme(val display: String) {
    /** 只按段时长加权，光强高但短暂的段不会靠前。 */
    DURATION("时长权重"),

    /** 只按光强加权，长而暗淡的段不会靠前。 */
    INTENSITY("光强权重"),

    /** 时长与光强乘积加权，兼顾持续久与亮度高。 */
    DUAL("双权重"),
    ;

    companion object {
        /** 按名取方案：未知名回 DUAL 兜底，保证方案切换永不落空。 */
        fun byName(name: String): WeightScheme =
            values().firstOrNull { it.name == name } ?: DUAL
    }
}

/** 排序后的单条结果：score 为该方案下的得分，contributionPct 为占总分百分比（0..100）。 */
data class WeightItem(
    val segment: String,
    val minutes: Int,
    val intensity: Double,
    val score: Double,
    val contributionPct: Double,
) {
    /** 贡献占比小数形式：0..1，供进度条等直接按比例渲染。 */
    val contributionFraction: Double
        get() = if (contributionPct <= 0.0) 0.0 else contributionPct / 100.0

    /** 是否零分条目：得分非正即记零分，排序时沉底。 */
    val isZeroScore: Boolean
        get() = score <= 0.0

    /** 得分是否为正：正分条目才参与前排比较。 */
    val scorePositive: Boolean
        get() = score > 0.0

    /** 贡献百分比取整：仅展示用，不回写原始分解值。 */
    fun roundedSharePct(): Double = Math.round(contributionPct).toDouble()
}

/** 错误码：0 成功，1 空条目，2 时长非法，3 光强非法，4 TopK 非法。 */
object WeightCode {
    const val OK = 0
    const val EMPTY = 1
    const val BAD_MINUTES = 2
    const val BAD_INTENSITY = 3
    const val BAD_TOPK = 4

    /** 错误码转中文提示：上层直接展示，不再另维护码表。 */
    fun message(code: Int): String = when (code) {
        OK -> "正常"
        EMPTY -> "条目为空"
        BAD_MINUTES -> "时长为负"
        BAD_INTENSITY -> "光强非法"
        BAD_TOPK -> "TopK 小于 1"
        else -> "未知错误"
    }
}

/** 加权排序结果；条目列表与 TopK 都给确定列表，非法时为空列表而非 null。 */
data class WeightResult(
    val code: Int,
    val scheme: WeightScheme,
    val items: List<WeightItem>,
    val topK: List<WeightItem>,
    val totalScore: Double,
    val note: String,
) {
    val isOk: Boolean
        get() = code == WeightCode.OK

    /** 全量条目数；非法结果为 0。 */
    val size: Int
        get() = items.size

    /** TopK 条目数；非法结果为 0。 */
    val topKSize: Int
        get() = topK.size

    /** 榜首条目；无有效结果回 null 之外用零值条目兜底。 */
    val topItem: WeightItem
        get() = topK.firstOrNull()
            ?: WeightItem("", 0, 0.0, 0.0, 0.0)

    /** 第一名段名；空结果回空串，不抛异常。 */
    val firstSegment: String
        get() = topItem.segment

    /** 是否含条目：非法或空列表都记无条目，下游据此走空态。 */
    val hasEntries: Boolean
        get() = items.isNotEmpty()

    companion object {
        /** 非法结果兜底：总分 0、列表空，字段非空。 */
        fun invalid(code: Int, scheme: WeightScheme, note: String): WeightResult = WeightResult(
            code = code,
            scheme = scheme,
            items = emptyList(),
            topK = emptyList(),
            totalScore = 0.0,
            note = note,
        )
    }
}
