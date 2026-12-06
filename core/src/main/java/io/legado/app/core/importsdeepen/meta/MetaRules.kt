package io.legado.app.core.importsdeepen.meta

/**
 * 元数据标签规则：书名 / 作者 / 简介三类标签的中英文前缀表与取值清洗。
 *
 * 为什么集中在此：标签别名表是抽取口径的唯一出处，抽取器只读本表；以后新增别名只改本表，
 * 不动判定流程，避免规则散落在抽取器里到处改。
 */
object MetaRules {

    /** 书名标签：中文在前，英文小写在后；比较时行先 trim、英文再小写化。 */
    val titleLabels: List<String> = listOf("书名", "标题", "作品名", "title", "name")

    /** 作者标签：含「著」单字兜底；作者 / 著者 / 编著 同义归一路。 */
    val authorLabels: List<String> = listOf("作者", "著者", "编著", "author", "著")

    /** 简介标签：内容简介 / 摘要 / 提要 / 概述 归为简介一路。 */
    val introLabels: List<String> = listOf("简介", "内容简介", "摘要", "内容提要", "概述", "intro", "description")

    /** 标签与取值之间的分隔符：中文冒号、英文冒号、空格、两类横线；按第一刀切开。 */
    private val separators = listOf("：", ":", " ", "-", "—")

    /**
     * 命中标签则返回清洗后的取值；未命中返回 null。
     * 为什么先 trim：首尾空白是排版噪声，不参与标签判定；取值空串由上层走兜底。
     */
    fun matchLabel(line: String, labels: List<String>): String? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        for (label in labels) {
            val after = indexAfterLabel(trimmed, label)
            if (after >= 0) return cleanValue(trimmed.substring(after))
        }
        return null
    }

    /** 标签必须后接分隔符（或独占一行），避免「作者简介」被「作者」误中。 */
    private fun indexAfterLabel(line: String, label: String): Int {
        val cmp = line.lowercase()
        val lc = label.lowercase()
        if (!cmp.startsWith(lc)) return -1
        val after = lc.length
        if (after == line.length) return after // 标签独占一行：取值留空，命中仍记一笔由上层兜底
        val sep = line[after].toString()
        return if (separators.contains(sep)) after + 1 else -1
    }

    /** 取值清洗：去两端空白、去成对引号；清洗后为空串视为无值。 */
    private fun cleanValue(raw: String): String {
        var v = raw.trim()
        val pairs = listOf("\"" to "\"", "'" to "'", "“" to "”", "「" to "」")
        for (pair in pairs) {
            if (v.length >= 2 && v.startsWith(pair.first) && v.endsWith(pair.second)) {
                v = v.substring(1, v.length - 1).trim()
            }
        }
        return v
    }
}
