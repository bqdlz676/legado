package io.legado.app.core.host.inkstickweight

// 排序错误码：入参越界回传 code，不抛异常；调用方按 code 分支。
// 适用条件：本包只做墨样双权重注记排序，不接数据库、不读平台。
enum class WeightErrorCode(val code: Int, val reason: String) {
    OK(0, "样例与 TopK 参数有效"),
    NON_FINITE(1, "样例或 TopK 含 NaN 或无穷大"),
    CONCENTRATION_INVALID(2, "浓度必须落在 0 到 1"),
    AMOUNT_INVALID(3, "墨量必须为非负有限数"),
    K_INVALID(4, "TopK 必须为非负有限整数"),
    ;

    companion object {
        // 按 code 反查枚举：报表还原文案用，避免两处文案漂移。
        fun byCode(code: Int): WeightErrorCode = entries.firstOrNull { it.code == code } ?: OK
    }
}

// 两套权重方案：BALANCED 浓度墨量各半；DARK_PRIOR 浓墨优先，浓度占七成。
// 为什么两套可切：清单页有时看“墨色够不够焦”，有时看“墨量够不够写”，权重取向不同。
enum class WeightScheme(
    val label: String,
    val weightConcentration: Double,
    val weightAmount: Double
) {
    BALANCED("均权", 0.5, 0.5),
    DARK_PRIOR("浓墨优先", 0.7, 0.3),
    ;

    companion object {
        // 按 label 反查方案；未知名归均权，保证调用方有兜底。
        fun byLabel(label: String): WeightScheme = entries.firstOrNull { it.label == label } ?: BALANCED
    }
}

// 墨样记录：id 为样例编号；concentration 为 0 到 1 浓度；amount 为墨量相对毫升数。
data class WeightSample(
    val id: String,
    val concentration: Double,
    val amount: Double
)

// 逐条贡献分解：concPart 为浓度项得分，amountPart 为墨量项得分，total 为合计。
data class WeightContribution(
    val concPart: Double,
    val amountPart: Double,
    val total: Double
)

// 排行行：样例、贡献分解与名次（1 起）。
data class RankedRow(
    val sample: WeightSample,
    val contribution: WeightContribution,
    val rank: Int
)

// 排序出口：ok 为真时 rows 为 TopK 结果；ok 为假时 rows 为空表，不返 null。
data class RankOutcome(
    val ok: Boolean,
    val code: Int,
    val reason: String,
    val scheme: WeightScheme,
    val rows: List<RankedRow>
)

// 方案对比结果：两套方案各自榜首与榜首是否一致；贡献占比为合法样例均值。
data class SchemeComparison(
    val balancedTopId: String,
    val darkPriorTopId: String,
    val topAgreed: Boolean,
    val avgConcShare: Double,
    val avgAmountShare: Double
)

// 排序常量：有效区间与兜底口径集中维护。
object WeightConstants {
    // 浓度下界：0 记最淡。
    const val MIN_CONCENTRATION = 0.0
    // 浓度上界：1 记最焦。
    const val MAX_CONCENTRATION = 1.0
    // 墨量下界：0 记空墨样。
    const val MIN_AMOUNT = 0.0
    // 墨量上限：单次注记超过一万毫升视为录入错误。
    const val MAX_AMOUNT = 10000.0
    // 空表兜底榜首编号：无合法样例时占位，不返 null。
    const val EMPTY_TOP_ID = "empty"
}
