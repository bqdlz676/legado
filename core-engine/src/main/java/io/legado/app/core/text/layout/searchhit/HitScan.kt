package io.legado.app.core.text.layout.searchhit

/**
 * 全书逐章扫描：在各章正文里找关键词的全部命中区间。
 *
 * 为什么独立成件：检索召回是定位层第一步，只产出 `Hit` 区间列表；上下文切片归
 * [Context]，结果分页归 [HitPage]，统计归 [HitStats]，本件不切窗口、不排序、不起线程。
 *
 * 〔推进口径〕每找到一处命中，游标从命中终点继续往后扫（非重叠推进），不在命中内部
 * 反复自匹配；这保证短关键词在长重复串上不会原地打转。代价是自重叠的串（如「AA」
 * 搜「A」）相邻命中不会重复入列，是否需要重叠召回由上层另定。
 *
 * 〔大小写口径〕`caseSensitive` 为 false 时两侧统一转小写后比较；入列的
 * [Hit.matchedText] 仍取章节原文，不回填小写后的串。
 */
object HitScan {

    /** 扫描结果：命中列表 + 空关键词留痕；空关键词不抛异常，返回空列表并标 [emptyKeyword]。 */
    data class ScanOutcome(
        val hits: List<Hit>,
        val emptyKeyword: Boolean,
    )

    /**
     * 逐章扫描全部命中。
     *
     * @param chapterTexts 各章正文，下标即章节下标；空章跳过。
     * @param keyword 检索词；空串直接返回空结果并标 [ScanOutcome.emptyKeyword]。
     * @param caseSensitive 是否区分大小写。
     *
     * 关键词长于某章正文时跳过该章，不抛异常；章节列表为空同样返回空结果。
     */
    fun scan(
        chapterTexts: List<String>,
        keyword: String,
        caseSensitive: Boolean,
    ): ScanOutcome {
        if (keyword.isEmpty()) return ScanOutcome(emptyList(), emptyKeyword = true)

        val needle = if (caseSensitive) keyword else keyword.lowercase()
        val hits = mutableListOf<Hit>()

        chapterTexts.forEachIndexed { chapterIndex, text ->
            if (needle.length > text.length) return@forEachIndexed
            val haystack = if (caseSensitive) text else text.lowercase()
            var from = 0
            while (true) {
                val idx = haystack.indexOf(needle, from)
                if (idx < 0) break
                val end = idx + needle.length
                hits += Hit(
                    chapterIndex = chapterIndex,
                    charStart = idx,
                    charEnd = end,
                    matchedText = text.substring(idx, end),
                )
                from = end // 非重叠推进：游标落到命中终点，避免自匹配死循环
            }
        }

        return ScanOutcome(hits, emptyKeyword = false)
    }
}
