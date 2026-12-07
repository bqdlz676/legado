// 文件：BookstackweightStats.kt
// 职责：排序结果与逐条贡献分解的落盘对象；只承载得分与占比，不含归一化流程。
package io.legado.app.core.host.bookstackweight

/**
 * 单条书院得分。
 * 为什么同时存段得分、加权贡献与占比：段得分看原始规模位次，贡献看加权后分量，
 * 占比看本条总分里席与藏书各占几成，三层口径分别可验收。
 */
data class BookstackweightScore(
    val rank: Int,            // 总分名次：从 1 起编
    val id: String,           // 书院标识
    val name: String,          // 书院名
    val seats: Int,            // 截零后的席数
    val books: Int,            // 截零后的藏书量
    val seatScore: Double,     // 座席段归一化得分，0 到 1
    val bookScore: Double,      // 藏书段归一化得分，0 到 1
    val seatContrib: Double,    // 座席段加权贡献：权重乘段得分
    val bookContrib: Double,    // 藏书段加权贡献
    val seatShare: Double,      // 座席段占本条总贡献的比例
    val bookShare: Double,      // 藏书段占本条总贡献的比例
    val total: Double,           // 加权总分：两段贡献之和
    val seatRank: Int,          // 座席段组内名次：按段得分降序，从 1 起编
    val bookRank: Int,          // 藏书段组内名次：口径同座席段
    val grade: String,          // 总分等级：优 / 中 / 弱
    val seatPercent: Double,    // 座席段贡献占比，百分数 0 到 100
    val bookPercent: Double,    // 藏书段贡献占比，百分数 0 到 100
    val seatGap: Double,        // 距组内最高座席段得分之差，0 即为段首
    val bookGap: Double,        // 距组内最高藏书段得分之差，口径同座席段
    val seatLeader: Boolean,     // 是否为座席段组内第一
    val bookLeader: Boolean,      // 是否为藏书段组内第一
    val clamped: Boolean,        // 原始计数是否经过截零或上限截断
    val entryLabel: String       // 条目口径标签：席藏俱备 / 有席 / 有藏 / 席藏俱无
)

/**
 * 排序汇总结果。
 * 为什么空列表也回确定对象：禁止 null；空结果的 scores 为空表，issueCode 标注空列表口径。
 */
data class BookstackweightResult(
    val schemeLabel: String,                // 所用权重方案名
    val schemeDescription: String,           // 方案适用口径说明
    val weightSeat: Double,                  // 方案座席段权重，便于回查口径
    val weightBook: Double,                   // 方案藏书段权重
    val topK: Int,                            // 实际截取条数
    val entryCount: Int,                      // 原始条目数：截取前后可对照
    val clampedCount: Int,                    // 经过截零或截断的条目数
    val leaderCount: Int,                      // 拿下座席段或藏书段第一的条目数
    val scores: List<BookstackweightScore>,   // TopK 得分逐条明细
    val issueCode: Int,                        // 错误码，0 为通过
    val note: String                           // 排序口径注记
) {
    // 是否有效：空列表为有效但无明细；其余错误码下结果不可采用
    val valid: Boolean
        get() = issueCode == BookstackweightIssue.OK ||
            issueCode == BookstackweightIssue.EMPTY_ENTRIES

    companion object {
        // 兜底结果对象：方案名留空、明细为空表，注记写明原因
        fun invalid(code: Int, message: String): BookstackweightResult = BookstackweightResult(
            schemeLabel = "",
            schemeDescription = "",
            weightSeat = 0.0,
            weightBook = 0.0,
            topK = 0,
            entryCount = 0,
            clampedCount = 0,
            leaderCount = 0,
            scores = emptyList(),
            issueCode = code,
            note = message
        )

        // 合法排序结果对象：由 Host 填齐方案、权重、条数与明细
        fun ok(
            schemeLabel: String,
            schemeDescription: String,
            weightSeat: Double,
            weightBook: Double,
            topK: Int,
            entryCount: Int,
            clampedCount: Int,
            leaderCount: Int,
            scores: List<BookstackweightScore>,
            note: String
        ): BookstackweightResult = BookstackweightResult(
            schemeLabel = schemeLabel,
            schemeDescription = schemeDescription,
            weightSeat = weightSeat,
            weightBook = weightBook,
            topK = topK,
            entryCount = entryCount,
            clampedCount = clampedCount,
            leaderCount = leaderCount,
            scores = scores,
            issueCode = BookstackweightIssue.OK,
            note = note
        )
    }
}
