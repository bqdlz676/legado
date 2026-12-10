// W1071 戥子制秤工艺注记 · 双权重排序包
// 口径：按称量灵敏度与杆长余量双权重排戥次；两套权重方案可切，逐条贡献可分解。
package io.legado.app.core.host.markweight

// 权重方案：均衡两参各半；灵敏优先压到灵敏度七成、余量三成。
// 为什么留两套：复核场景要两参持平，选型场景要优先挑读数稳的戥子。
enum class MarkWeightScheme(
    val code: String,
    val wSens: Double,    // 灵敏度权重
    val wMargin: Double   // 杆长余量权重
) {
    BALANCED("balanced", 0.5, 0.5),
    SENS_FIRST("sens_first", 0.7, 0.3);

    companion object {
        // 按码取方案：未知码回落均衡，避免外部脏码崩排序。
        fun fromCode(code: String): MarkWeightScheme {
            return values().firstOrNull { it.code == code } ?: BALANCED
        }
    }
}

// 错误码：0 有效；1 灵敏度非法；2 余量非法；两参可同时为非法。
object MarkWeightCode {
    const val OK = 0
    const val SENS_INVALID = 1
    const val MARGIN_INVALID = 2
}

// 分段档位：0–0.33 弱、0.33–0.66 中、0.66–1 强；
// 为什么三分：排序之外还要看短板落在哪一段，便于挑补强项。
object MarkBand {
    const val WEAK = "弱"
    const val MID = "中"
    const val STRONG = "强"

    // 数值落段：边界 0.33/0.66 归上段（含），与分阶包“临界从严”口径一致。
    fun of(value: Double): String {
        return when {
            value >= 0.66 -> STRONG
            value >= 0.33 -> MID
            else -> WEAK
        }
    }
}

// 排序候选入注：灵敏度与杆长余量均归一到 0–1，越大越好。
data class MarkWeightInput(
    val id: String,        // 戥次编号/名，等值时按它升序破并列
    val sensitivity: Double, // 称量灵敏度：越能分辨小差值越高
    val margin: Double      // 杆长余量：距形制上限的宽裕度，越大越从容
)

// 排序结果模型：总分 + 两段贡献占比，占比之和在有效项上为 1。
data class MarkWeightModel(
    val id: String,
    val sensitivity: Double,
    val margin: Double,
    val schemeCode: String,       // 所用权重方案码
    val score: Double,            // 加权总分 0–1
    val sensShare: Double,        // 灵敏度段占比 0–1
    val marginShare: Double,      // 杆长段占比 0–1
    val sensBand: String,         // 灵敏度分段
    val marginBand: String,       // 余量分段
    val rank: Int,                // 名次，1 起；非法项排在有效项之后
    val errorCode: Int,
    val note: String
)

// 两方案对照记录：同一候选在两套方案下的分差与取向；
// 为什么留对照：选型时要看出换方案会不会翻盘，分差大小说明稳健度。
data class MarkSchemeDiff(
    val id: String,
    val balancedScore: Double,
    val sensFirstScore: Double,
    val diff: Double,             // 灵敏优先减均衡，正为偏灵敏取向
    val note: String
)
