package io.legado.app.core.host.leafgradeblank

/**
 * 六种兜底（leafgradeblank）数据模型。
 * 空茶焙、零含水率、负鲜叶重、参数全 NaN、极巨超上限、极微低于下限
 * 六种输入各返回确定对象：不返回 null、不抛异常、量值归一到合法边界内。
 * 只做工艺注记，不与出汤、茶马包交叉引用。
 */

/** 兜底类别枚举；code 即台账上落库的类别码。 */
enum class LeafgradeblankFallback(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_ROAST(1, "空茶焙"),
    ZERO_MOISTURE(2, "零含水率"),
    NEGATIVE_WEIGHT(3, "负鲜叶重"),
    ALL_NAN(4, "参数全NaN"),
    OVER_LIMIT(5, "极巨超上限"),
    BELOW_LIMIT(6, "极微低于下限");

    companion object {
        /** 按 code 反查；查不到回 NORMAL，保证返回值非空。 */
        fun byCode(code: Int): LeafgradeblankFallback =
            values().firstOrNull { it.code == code } ?: NORMAL

        /** 全部类别码升序表，供遍历兜底口径与测试对照。 */
        fun allCodes(): List<Int> = values().map { it.code }
    }
}

/**
 * 归一后的兜底记录。
 * repairedWeightKg 为钳到合法区间内的鲜叶重，供下游在缺料时先挂账使用；
 * reason 写明触发哪一类兜底，便于复盘录入环节。
 *
 * @param usable 修复后是否可挂账：修复重为正且在合法区间内
 */
data class LeafgradeblankRecord(
    val freshLeafWeightKg: Double,
    val moistureRate: Double,
    val leafThicknessCm: Double,
    val fallbackCode: Int,
    val fallbackLabel: String,
    val reason: String,
    val repairedWeightKg: Double,
    val usable: Boolean
)

/** 一批兜底记录的汇总：各类计数、已修复条数、可挂账条数、兜底占比。 */
data class LeafgradeblankStatsSummary(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val repairedCount: Int,
    val usableCount: Int,
    val emptyCount: Int,
    val avgRepairedWeightKg: Double,
    val breakdown: Map<Int, Int>
)

/** 兜底判定常量；区间与形制包保持同一工艺口径，但本包独立持有，不跨包引用。 */
object LeafgradeblankConst {
    const val FRESH_WEIGHT_MIN_KG = 0.0
    const val FRESH_WEIGHT_MAX_KG = 500.0
    const val MOISTURE_MIN = 0.0
    const val MOISTURE_MAX = 0.95
    const val THICKNESS_MIN_CM = 0.5
    const val THICKNESS_MAX_CM = 15.0

    // 极微下限：鲜叶重低于 0.01 kg 视为投料微乎其微，不成一焙。
    const val WEIGHT_FLOOR_KG = 0.01

    // 可挂账修复重下限：修复重必须为正，零修复重只能挂空焙账。
    const val USABLE_WEIGHT_MIN_KG = 0.0

    // NaN 兜底替换默认值：取常见鲜叶状态，使修复记录可直接挂账。
    const val DEFAULT_WEIGHT_KG = 1.0
    const val DEFAULT_MOISTURE = 0.75
    const val DEFAULT_THICKNESS_CM = 2.0

    // 六类兜底的工艺口径注记，供台账展示与测试对照；键即兜底类别码。
    // 注意：Map 不能声明 const，仅作普通 val 持有。
    val FALLBACK_NOTES: Map<Int, String> = mapOf(
        LeafgradeblankFallback.EMPTY_ROAST.code to "投料记录整体缺失，按空焙挂账",
        LeafgradeblankFallback.ZERO_MOISTURE.code to "鲜叶含水率为零，偏干易脆碎",
        LeafgradeblankFallback.NEGATIVE_WEIGHT.code to "鲜叶重为负，称重或录入有误",
        LeafgradeblankFallback.ALL_NAN.code to "关键参数均为 NaN，数据源异常",
        LeafgradeblankFallback.OVER_LIMIT.code to "参数超上限或无穷大，单焙超负载",
        LeafgradeblankFallback.BELOW_LIMIT.code to "参数低于下限，投料微乎其微不成焙"
    )
}
