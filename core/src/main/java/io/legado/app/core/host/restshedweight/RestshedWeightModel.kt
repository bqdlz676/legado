package io.legado.app.core.host.restshedweight

/**
 * 双权重方案：待客数与里程间距两套口径合成驿亭排序分。
 * 两套方案权重和均为 1，可切换；待客段与间距段分别落库，便于逐条分解。
 */
enum class WeightScheme(
    // 方案名：供图鉴侧标注当前采用哪套口径
    val label: String,
    // 待客段权重：待客数归一化后乘此系数
    val guestWeight: Double,
    // 间距段权重：临近度归一化后乘此系数，与待客段权重互补
    val distanceWeight: Double
) {
    // 均衡方案：待客与临近各占大头，适合干线驿亭对照
    BALANCED("均衡", 0.6, 0.4),
    // 待客优先方案：偏重接待能力，适合旺季补点选址
    GUEST_FIRST("待客优先", 0.8, 0.2)
}

/**
 * 待排序条目：一座驿亭的原始注记，待客数与间距均为测算前原值。
 * 适用条件：id 非空、待客数非负、间距非负为有效条目；非法条目进排序表但记错误码。
 */
data class RestshedWeightEntry(
    // 亭名或编号：并列时按 id 升序兜底，保证排序结果稳定
    val id: String,
    // 可待客人数：来自形制测算，越大待客段得分越高
    val guests: Int,
    // 距上一亭间距（里）：越小临近度越高，间距段得分越高
    val distanceLi: Double
)

/**
 * 排序结果条目：含合成总分与两段贡献分解，错误码区分有效与非法。
 * 适用条件：总分为两段贡献之和；非法条目各段记 0，不参与 TopK。
 */
data class RestshedWeightRanked(
    // 亭名或编号：与入参条目一致
    val id: String,
    // 原始待客数：保留原值便于回溯得分构成
    val guests: Int,
    // 原始间距（里）：保留原值，不被归一化覆盖
    val distanceLi: Double,
    // 采用的权重方案：分解段按本方案系数算出
    val scheme: WeightScheme,
    // 合成总分：待客段贡献加间距段贡献，范围约 [0,1]
    val totalScore: Double,
    // 待客段贡献：方案待客权重乘待客归一化分
    val guestContrib: Double,
    // 间距段贡献：方案间距权重乘临近度归一化分
    val distanceContrib: Double,
    // 名次：从 1 起；非法条目记 0
    val rank: Int,
    // 错误码：0 有效；1 条目非法（id 空、待客数负或间距负）
    val errorCode: Int
) {

    /** 是否有效：错误码为 0 才进入 TopK 与主导段统计。 */
    fun isValid(): Boolean = errorCode == ERROR_OK

    companion object {
        // 有效：三项入参均落在允许范围
        const val ERROR_OK: Int = 0
        // 条目非法：id 空白、待客数为负或间距为负，归一化会失真
        const val ERROR_ENTRY: Int = 1

        /** 非法条目占位：各段记 0、名次记 0，仍返回确定对象。 */
        fun invalid(entry: RestshedWeightEntry, scheme: WeightScheme): RestshedWeightRanked =
            RestshedWeightRanked(
                id = entry.id,
                guests = entry.guests,
                distanceLi = entry.distanceLi,
                scheme = scheme,
                totalScore = 0.0,
                guestContrib = 0.0,
                distanceContrib = 0.0,
                rank = 0,
                errorCode = ERROR_ENTRY
            )
    }
}
