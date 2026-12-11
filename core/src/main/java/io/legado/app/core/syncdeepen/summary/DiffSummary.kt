package io.legado.app.core.syncdeepen.summary

/**
 * 人读差异摘要：计数画像 + 一句话摘要文本；空差固定输出「已是最新」。
 * 纯 JVM 纯函数，不读系统时钟、不做格式化本地化。
 */
object DiffSummarizer {

    /**
     * 由差异条目清单与两侧条目总数归纳摘要。
     *
     * @param entries 本次观测到的差异条目；顺序不影响计数。
     * @param localTotal 本地侧条目总数，不得为负。
     * @param remoteTotal 远端侧条目总数，不得为负。
     * @throws IllegalArgumentException 任一侧总数为负时抛出；不静默兜底成 0。
     */
    fun summarize(entries: List<DiffEntry>, localTotal: Int, remoteTotal: Int): DiffSummaryResult {
        require(localTotal >= 0 && remoteTotal >= 0) { "条目总数不得为负" }

        val byCategory = DiffCategory.values().associateWith { category ->
            entries.count { it.category == category }
        }
        val counts = DiffCounts(localTotal = localTotal, remoteTotal = remoteTotal, byCategory = byCategory)
        val text = if (counts.upToDate) "已是最新" else render(counts)
        return DiffSummaryResult(counts = counts, text = text, upToDate = counts.upToDate)
    }

    /** 拼装人读一句话：非零类别按 新增/更新/删除 顺序列出，后附两侧条数对比。 */
    private fun render(counts: DiffCounts): String {
        val parts = mutableListOf<String>()
        if (counts.added > 0) parts.add("新增 ${counts.added}")
        if (counts.updated > 0) parts.add("更新 ${counts.updated}")
        if (counts.deleted > 0) parts.add("删除 ${counts.deleted}")

        val deltaText = when {
            counts.localRemoteDelta > 0 -> "远端多 ${counts.localRemoteDelta}"
            counts.localRemoteDelta < 0 -> "本地多 ${-counts.localRemoteDelta}"
            else -> "两侧条目数一致"
        }
        val head = if (parts.isEmpty()) "无条目级变更" else parts.joinToString(" · ")
        return "$head；本地 ${counts.localTotal} / 远端 ${counts.remoteTotal}（$deltaText）"
    }
}

/**
 * 摘要结果。
 * @param counts 计数画像，见 [DiffCounts]。
 * @param text 一句话人读摘要；空差为「已是最新」。
 * @param upToDate 是否已是最新，口径同 [DiffCounts.upToDate]。
 */
data class DiffSummaryResult(
    val counts: DiffCounts,
    val text: String,
    val upToDate: Boolean,
)
