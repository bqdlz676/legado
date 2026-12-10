package io.legado.app.core.host.quetiweight

/**
 * 单件构件的排序条目。
 *
 * 同时保留原始量与分解分量：件数占比、跨度占比、合成得分。
 * 分解分量落 [0,1]，合成得分由两套权重加权得出，便于回看高分从哪一项来。
 */
data class QuetiWeightEntry(
    /** 名次 1 起算；并列时按件数、名分定先后。 */
    val rank: Int,
    /** 构件名分回显。 */
    val name: String,
    /** 原始件数。 */
    val count: Int,
    /** 原始跨度（尺）。 */
    val span: Double,
    /** 件数占比：件数 / 总件数；总量为 0 时落 0.0。 */
    val countShare: Double,
    /** 跨度占比：跨度 / 总跨度；总量为 0 时落 0.0。 */
    val spanShare: Double,
    /** 合成得分：权重加权后的分量和。 */
    val score: Double
) {

    // 总分量回看：两项占比相加，供核对分解是否闭合。
    val shareSum: Double
        get() = countShare + spanShare
}

/**
 * 双权重排序结果。
 *
 * 全量条目与 TopK 分开存放：TopK 供前台展示，全量表供回看与复核。
 * 非法入参回确定对象：条目落空表、错误码上行，绝不返回 null。
 */
data class QuetiWeightStats(
    /** 所用方案名分回显。 */
    val scheme: String,
    /** 参与排序的构件总数；非法落 0。 */
    val totalComponents: Int,
    /** TopK 条目，按名次排；K 大于总量时即全量。 */
    val topK: List<QuetiWeightEntry>,
    /** 全量排序条目。 */
    val entries: List<QuetiWeightEntry>,
    /** 件数总量（原始）；非法落 0。 */
    val totalCount: Int,
    /** 跨度总量（原始）；非法落 0.0。 */
    val totalSpan: Double,
    /** 第一名名分；空表回空文本。 */
    val topName: String,
    /** 全表平均得分；空表落 0.0。 */
    val averageScore: Double,
    /** 件数占比合计是否闭合到 1；全零维度时为 false。 */
    val countShareClosed: Boolean,
    /** 错误码：0 合法；1 空列表；2 件数全非正；3 跨度全非正；4 含 NaN；5 K 非法。 */
    val errorCode: Int,
    /** 状态说明文本，恒非空。 */
    val note: String
) {

    val valid: Boolean
        get() = errorCode == ERR_OK

    companion object {
        const val ERR_OK = 0
        const val ERR_EMPTY = 1
        const val ERR_COUNT = 2
        const val ERR_SPAN = 3
        const val ERR_NAN = 4
        const val ERR_K = 5

        // 非法回退对象：空表、零值、说明文本固定，下游可直接渲染空态。
        fun invalid(scheme: String, code: Int, note: String): QuetiWeightStats =
            QuetiWeightStats(
                scheme = scheme,
                totalComponents = 0,
                topK = emptyList(),
                entries = emptyList(),
                totalCount = 0,
                totalSpan = 0.0,
                topName = "",
                averageScore = 0.0,
                countShareClosed = false,
                errorCode = code,
                note = note
            )

        // 合法结果装配口：宿主算好分量与名次，组装统一走这里。
        fun ok(
            scheme: String,
            entries: List<QuetiWeightEntry>,
            topK: List<QuetiWeightEntry>,
            totalCount: Int,
            totalSpan: Double,
            topName: String,
            averageScore: Double,
            countShareClosed: Boolean,
            note: String
        ): QuetiWeightStats =
            QuetiWeightStats(
                scheme = scheme,
                totalComponents = entries.size,
                topK = topK,
                entries = entries,
                totalCount = totalCount,
                totalSpan = totalSpan,
                topName = topName,
                averageScore = averageScore,
                countShareClosed = countShareClosed,
                errorCode = ERR_OK,
                note = note
            )
    }
}
