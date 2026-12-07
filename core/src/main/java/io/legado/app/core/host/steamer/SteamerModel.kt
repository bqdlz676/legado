package io.legado.app.core.host.steamer

/**
 * 火候阶注记模型：把温度归入五档火候之一。
 *
 * 五档次序（由弱到强）：微火、文火、中火、武火、猛火。
 * 区间口径为左闭右开：恰在边界值上时归入高阶（达到门槛即按该档计），
 * 理由写在 [SteamerHost.resolve] 的边界注释里。
 */
data class SteamerModel(
    val temperature: Double,
    val stepIndex: Int,
    val stepName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val code: Int,
    val note: String
) {

    /** 落阶是否有效：code 为 0 且阶索引在 0..4 之间。 */
    val isResolved: Boolean
        get() = code == CODE_OK && stepIndex in 0..4

    /** 区间文案：左闭右开，供界面直出；未决阶返回空串。 */
    val rangeLabel: String
        get() = if (isResolved) "[$lowerBound, $upperBound)" else ""

    /** 是否旺火：武火、猛火记为旺火；未决阶记 false。 */
    val isHot: Boolean
        get() = stepIndex >= 3

    /** 是否文火：微火、文火记为温和；未决阶记 false。 */
    val isGentle: Boolean
        get() = stepIndex <= 1 && isResolved

    companion object {
        const val CODE_OK = 0
        const val CODE_NONFINITE = 1
        const val CODE_OUT_OF_RANGE = 2

        // 温度有效区间（摄氏度）：低于下限视为冷态器物，高于上限超出炉灶口径；
        // 越界仍返回兜底对象，由 code 标注，不抛异常。
        const val MIN_TEMP = -20.0
        const val MAX_TEMP = 500.0

        // 四档边界：把温度轴切成五段；索引 i 的段为 [boundaries[i-1], boundaries[i])。
        // 边界值归属：左闭右开，边界点归右侧高阶。
        val BOUNDARIES: List<Double> = listOf(120.0, 180.0, 240.0, 300.0)

        val STEP_NAMES: List<String> = listOf("微火", "文火", "中火", "武火", "猛火")

        /** 兜底对象：阶索引置 -1 表示未定阶，区间边界留零，字段全部非空。 */
        fun fallback(code: Int, note: String): SteamerModel = SteamerModel(
            temperature = 0.0,
            stepIndex = -1,
            stepName = "未定阶",
            lowerBound = 0.0,
            upperBound = 0.0,
            code = code,
            note = note
        )
    }
}
