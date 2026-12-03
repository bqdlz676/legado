package io.legado.app.core.lexicon.allusion

/**
 * 同句多典故排序：只定先后，不做取舍。
 *
 * 排序口径（逐级，平手才落下一级）：
 *  1. 出典锚齐全者优先：sourceBook / sourceLine / sourceQuote 非空计数高者在前；
 *  2. 典面越长越前：该条目在本匹配中挂接的最长典面在前；
 *  3. 仍平手：按 id 字典序定先后，保证同输入两次排序逐字段一致。
 *
 * 同名多义（同 name 不同 id）不硬选：两条都留在结果里，第 3 级只定展示次序，
 * 上下文裁决交上层（句读窗口 / 共现人物书名），本层不替上层判义。
 */
object AllusionRank {

    /** 排序候选：条目 + 本匹配中挂到它的典面。 */
    data class Candidate(
        val allusion: Allusion,
        val surfaces: List<String>,
    ) {
        /** 最长典面跨度；无典面挂接记 0。 */
        val longestSurface: Int get() = surfaces.maxOfOrNull { it.length } ?: 0
    }

    /** 排序入口：返回新列表，不改入参；空表返空表。 */
    fun rank(candidates: List<Candidate>): List<Candidate> {
        if (candidates.isEmpty()) return emptyList()
        return candidates.sortedWith(
            compareBy(
                { -it.allusion.anchorCompleteness },
                { -it.longestSurface },
                { it.allusion.id },
            ),
        )
    }
}
