package io.legado.app.core.permdeepen.denyreport

/**
 * 拒绝原因聚合入口：同原因合并计数、按影响面排序、出一句话人读汇总。
 *
 * 〔口径〕
 * 1. 合并主键 = 原因编码（去首尾空白、转小写）；空白编码归「未标注原因」桶；
 * 2. 组内影响面取最高权重层；说明取首条非空白，全空白回落编码；样例去重保首见顺序；
 * 3. 排序：影响面权重降序 → 命中次数降序 → 编码升序，保证同一份输入排序结果可复现；
 * 4. 空集汇总固定「无需授权」，总命中数 0，分组空表；
 * 5. 纯函数：同一组条目两次聚合逐字段一致；不联网、不读时钟、不持随机源、不记日志。
 */
object DenyAggregator {

    /** 空集人读结论：任何非空回执不得使用本句。 */
    private const val EMPTY_SUMMARY: String = "无需授权"

    /** 空白原因编码的兜底桶名；拼汇总句时也作为说明回落值。 */
    private const val BLANK_CODE: String = "未标注原因"

    /**
     * 聚合一轮被拒条目。
     *
     * @param items 被拒条目序列；顺序不影响分组与排序结果
     */
    fun aggregate(items: List<DenyItem>): DenyReport {
        if (items.isEmpty()) {
            // 空集：无授权被拒，汇总固定兜底句，不出任何分组。
            return DenyReport(groups = emptyList(), summary = EMPTY_SUMMARY, totalCount = 0)
        }

        val byCode = LinkedHashMap<String, MutableList<DenyItem>>()
        items.forEach { item ->
            val code = item.reason.code.trim().lowercase().ifBlank { BLANK_CODE }
            byCode.getOrPut(code) { mutableListOf() } += item
        }

        val groups = byCode.map { (code, list) ->
            val surface = list.map { it.reason.surface }.maxBy { it.weight }
            val message = list.map { it.reason.message.trim() }.firstOrNull { it.isNotEmpty() } ?: code
            val samples = list.map { it.sample.trim() }.filter { it.isNotEmpty() }.distinct()
            DenyGroup(
                code = code,
                surface = surface,
                count = list.size,
                message = message,
                samples = samples,
            )
        }.sortedWith(
            compareByDescending<DenyGroup> { it.surface.weight }
                .thenByDescending { it.count }
                .thenBy { it.code },
        )

        val totalCount = items.size
        val summary = "共 $totalCount 项授权被拒：" +
            groups.joinToString("、") { "${it.message}×${it.count}" }
        return DenyReport(groups = groups, summary = summary, totalCount = totalCount)
    }
}
