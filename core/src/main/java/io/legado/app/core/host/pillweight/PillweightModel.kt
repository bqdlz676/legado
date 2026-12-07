package io.legado.app.core.host.pillweight

// 权重方案：味数主导 / 剂量比例主导 / 各半；两套基础权重可切，方案只改合成系数
enum class WeightScheme(val label: String) {
    TASTE_DOMINANT("味数主导"),
    DOSE_DOMINANT("剂量主导"),
    BALANCED("味量各半"),
}

// 合成系数：tasteWeight 与 doseWeight 和为 1.0；换方案只换这一对系数，不改动归一化口径
data class WeightCoefficient(
    val scheme: WeightScheme,
    val tasteWeight: Double,
    val doseWeight: Double,
)

// 组方条目：tasteCount 为该味在方中出现的味次（配伍味数）；dose 为剂量，同量纲参与比例化
data class PillItem(val name: String, val tasteCount: Int, val dose: Double)

// 组方规格：items 为全方条目；scheme 选权重口径；topK 为保留的前排条数
data class PillweightSpec(
    val items: List<PillItem>,
    val scheme: WeightScheme,
    val topK: Int,
)

enum class PillweightError {
    OK,
    EMPTY_SEQUENCE,
    NON_FINITE_VALUE,
    NEGATIVE_TASTE,
    NEGATIVE_DOSE,
    ZERO_TOTAL_DOSE,
    INVALID_TOP_K,
}

// 排名条目：tasteScore / doseScore 均归一到 0.0..1.0；totalScore 按方案合成
// rawTasteCount 与 doseShare 为归一化前的原始量，tasteShare 为味数占比，保留以便核对贡献分解
data class PillRanked(
    val name: String,
    val rawTasteCount: Int,
    val tasteShare: Double,
    val doseShare: Double,
    val tasteScore: Double,
    val doseScore: Double,
    val totalScore: Double,
    val rank: Int,
)

// 逐条校验报告：留原名、有效标记与错误码，供注记回溯哪一味未过校验
data class PillValidationReport(
    val name: String,
    val valid: Boolean,
    val error: PillweightError,
)

// 状态：ranking 为 TopK 截断后的前排；coefficient 留本次方案系数；总量与均值比例留档
data class PillweightState(
    val itemCount: Int,
    val scheme: WeightScheme,
    val coefficient: WeightCoefficient,
    val totalDose: Double,
    val meanDoseShare: Double,
    val tasteTotal: Int,
    val averageTasteScore: Double,
    val averageDoseScore: Double,
    val reports: List<PillValidationReport>,
    val invalidCount: Int,
    val ranking: List<PillRanked>,
    val error: PillweightError,
)

data class PillweightResult(val state: PillweightState, val error: PillweightError)

sealed class PillweightAction {
    data class Compose(val spec: PillweightSpec) : PillweightAction()
    data object Reset : PillweightAction()
}
