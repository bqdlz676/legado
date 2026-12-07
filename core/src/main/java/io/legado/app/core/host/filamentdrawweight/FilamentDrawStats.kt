package io.legado.app.core.host.filamentdrawweight

/**
 * 单批次排序结果行：总分与两段贡献分解并列存放。
 *
 * @param batchId 批次编号。
 * @param score 综合得分；出丝段为正贡献，断头段为扣减项，区间约 [-1, 1]。
 * @param drawShare 出丝段占比，0.0–1.0；该批次在出丝指标上贡献的份额。
 * @param breakShare 断头段占比，0.0–1.0；该批次在断头指标上被扣减的份额。
 * @param rank 名次，1 起；并列时按批次编号升序兜底，名次仍连续。
 * @param band 档位标注：优 / 中 / 次，按名次三分位给出。
 */
data class FilamentDrawRow(
    val batchId: String,
    val score: Double,
    val drawShare: Double,
    val breakShare: Double,
    val rank: Int,
    val band: String
)

/**
 * 排序批次汇总结果。
 *
 * @param rows 全量排序行，按名次升序。
 * @param topK 前 K 名切片；K 非法时返回空表，不抛异常。
 * @param schemeUsed 实际采用的权重方案。
 * @param averageScore 全批平均总分；空批记 0。
 * @param averageDraw 全批平均出丝率；空批记 0。
 * @param averageBreak 全批平均断头率；空批记 0。
 * @param bestId 名次第一的批次号；空批记空串。
 * @param worstId 名次最后的批次号；空批记空串。
 * @param bandCounts 各档位计数：优 / 中 / 次。
 * @param topIds TopK 批次号列表，与 topK 同序。
 * @param scoreSpread 最高分减最低分；空批记 0。
 * @param entryCount 参与排序的条目数。
 * @param schemeWeightLabel 方案权重口径文案，如 "出丝 0.5 / 断头 0.5"。
 * @param errorCode 0 正常；5 含非数值；6 批次为空；7 指标为负。
 * @param note 人话说明。
 */
data class FilamentDrawStats(
    val rows: List<FilamentDrawRow>,
    val topK: List<FilamentDrawRow>,
    val schemeUsed: FilamentDrawScheme,
    val averageScore: Double,
    val averageDraw: Double,
    val averageBreak: Double,
    val bestId: String,
    val worstId: String,
    val bandCounts: Map<String, Int>,
    val topIds: List<String>,
    val scoreSpread: Double,
    val entryCount: Int,
    val schemeWeightLabel: String,
    val errorCode: Int,
    val note: String
) {

    companion object {
        const val OK = 0
        const val ERR_NON_FINITE = 5
        const val ERR_EMPTY = 6
        const val ERR_NEGATIVE_METRIC = 7

        /** 空结果工厂：行列与 TopK 均为空表，方案原样回传。 */
        fun empty(
            code: Int,
            note: String,
            scheme: FilamentDrawScheme
        ): FilamentDrawStats =
            FilamentDrawStats(
                rows = emptyList(),
                topK = emptyList(),
                schemeUsed = scheme,
                averageScore = 0.0,
                averageDraw = 0.0,
                averageBreak = 0.0,
                bestId = "",
                worstId = "",
                bandCounts = emptyMap(),
                topIds = emptyList(),
                scoreSpread = 0.0,
                entryCount = 0,
                schemeWeightLabel = "",
                errorCode = code,
                note = note
            )
    }

    /** 是否有可采用的排序结果。 */
    val hasResult: Boolean
        get() = errorCode == OK && rows.isNotEmpty()
}
