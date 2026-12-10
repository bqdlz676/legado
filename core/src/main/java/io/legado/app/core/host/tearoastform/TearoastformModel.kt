package io.legado.app.core.host.tearoastform

/**
 * 茶焙形制（tearoastform）数据模型。
 * 本包只做焙茶工艺注记：由鲜叶投料推算可焙干茶量、失水率与需炭量。
 * 刻意绕开泡茶出汤四包（teacake/steepage/liquor/teacup）与茶马四包
 * （teahorseform/brickteastep/caravanweight/passcheckblank），包间零交叉引用。
 */

/**
 * 鲜叶投料入参。
 * @param freshLeafWeightKg 鲜叶重，单位 kg
 * @param moistureRate 含水率，0..1 小数（0.8 即八成含水率）
 * @param leafThicknessCm 摊叶厚度，单位 cm
 */
data class TearoastformInput(
    val freshLeafWeightKg: Double,
    val moistureRate: Double,
    val leafThicknessCm: Double
)

/**
 * 形制推算结果。
 * errorCode 为 [TearoastformConst.OK] 时量值才有效；非 0 时量值一律回 0，
 * 由调用方按错误码分流，不允许把半成品数值带进下一道工序。
 *
 * @param roastableTeaKg 可焙干茶量 kg
 * @param waterLossRate 失水率 0..1
 * @param charcoalKg 需炭量 kg
 * @param yieldRate 成茶得率 = 干茶量 / 鲜叶重
 * @param batchClass 批次档级注记：小焙 / 中焙 / 大焙
 * @param charcoalPerKgTea 炭耗比 = 需炭量 / 干茶量
 */
data class TearoastformResult(
    val input: TearoastformInput,
    val roastableTeaKg: Double,
    val waterLossRate: Double,
    val charcoalKg: Double,
    val yieldRate: Double,
    val batchClass: String,
    val charcoalPerKgTea: Double,
    val errorCode: Int,
    val errorMessage: String
)

/** 一批形制记录的汇总统计，供焙坊台账与趋势图表使用。 */
data class TearoastformStatsSummary(
    val total: Int,
    val okCount: Int,
    val errorCount: Int,
    val roastableSumKg: Double,
    val roastableAvgKg: Double,
    val roastableMinKg: Double,
    val roastableMaxKg: Double,
    val charcoalSumKg: Double,
    val charcoalAvgKg: Double,
    val charcoalMinKg: Double,
    val charcoalMaxKg: Double,
    val yieldAvg: Double,
    val avgLossRate: Double,
    val smallBatch: Int,
    val midBatch: Int,
    val largeBatch: Int,
    val reasonableCharcoalCount: Int,
    val errorCodeBreakdown: Map<Int, Int>
)

/** 形制推算的工艺常量；集中在此便于按不同茶类与焙炉热效调校。 */
object TearoastformConst {
    // 鲜叶重上下限(kg)：低于下限视为投料不足不成一焙，高于上限视为单焙超负载。
    const val FRESH_WEIGHT_MIN_KG = 0.0
    const val FRESH_WEIGHT_MAX_KG = 500.0

    // 鲜叶含水率合法区间(小数)：常见鲜叶 0.60–0.80，两端留少量余量到 0.95。
    const val MOISTURE_MIN = 0.0
    const val MOISTURE_MAX = 0.95

    // 摊叶厚度合法区间(cm)：太薄翻勤易碎叶，太厚闷青不透香。
    const val THICKNESS_MIN_CM = 0.5
    const val THICKNESS_MAX_CM = 15.0

    // 成茶目标含水率：足干茶一般回潮到 6% 左右；低于此易脆碎，高于此易霉变。
    const val TARGET_DRY_MOISTURE = 0.06

    // 基础炭耗：每 kg 干茶参考耗炭 0.18 kg；竹炭/木炭与炉型热效不同可在此调。
    const val CHARCOAL_BASE_RATIO = 0.18

    // 厚度参考值(cm)与偏离惩罚系数：摊层每偏离参考 1cm，炭耗上浮 10%。
    // 厚层需更多热力穿透，薄层散热快也要补火，两头都加炭。
    const val THICKNESS_REFERENCE_CM = 2.0
    const val THICKNESS_PENALTY_PER_CM = 0.10

    // 厚度因子上下钳制，防止极端厚度把炭耗推到失真区间。
    const val THICKNESS_FACTOR_MIN = 0.8
    const val THICKNESS_FACTOR_MAX = 1.6

    // 批次档级阈值(kg)：≤5 小焙，≤20 中焙，其余大焙。
    // 档级只用于注记与台账分组，不改工艺量值本身。
    const val BATCH_SMALL_MAX_KG = 5.0
    const val BATCH_MID_MAX_KG = 20.0

    // 炭耗比参考区间(kg 炭 / kg 干茶)：越界提示复核炉型、炭种或摊层厚度。
    const val CHARCOAL_RATIO_MIN = 0.12
    const val CHARCOAL_RATIO_MAX = 0.26

    // 成茶得率参考区间(干茶 / 鲜叶)：供台账判断投料与失水是否正常。
    const val YIELD_MIN = 0.18
    const val YIELD_MAX = 0.40

    // 档级标签常量，避免各处手写字符串造成不一致。
    const val CLASS_SMALL = "小焙"
    const val CLASS_MID = "中焙"
    const val CLASS_LARGE = "大焙"

    // 错误码：0 正常；1 含非有限数；2 鲜叶重越界；3 含水率越界；4 厚度越界。
    const val OK = 0
    const val ERR_NOT_FINITE = 1
    const val ERR_WEIGHT_OUT = 2
    const val ERR_MOISTURE_OUT = 3
    const val ERR_THICKNESS_OUT = 4
}
