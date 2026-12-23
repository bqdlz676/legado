package io.legado.app.core.host.bmkimport

/**
 * 书签导入统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 解析条数 = 成功入列的书签条目总数；
 * - 坏行总数 = 非空但不合规、被跳过的行总数；
 * - 空行总数 = 纯空白行跳过次数；
 * - 空输入次数 = 收到空文本的次数；
 * - 复位次数 = Reset 事件累计。
 */
data class BmkimportStats(
    val eventTotal: Int = 0,
    val parsedCount: Int = 0,
    val badCount: Int = 0,
    val emptyLineCount: Int = 0,
    val emptyInputCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "parsedCount" to parsedCount,
        "badCount" to badCount,
        "emptyLineCount" to emptyLineCount,
        "emptyInputCount" to emptyInputCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BmkimportStats = BmkimportStats()
    }
}
