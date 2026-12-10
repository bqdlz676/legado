package io.legado.app.core.a2.highlight2

/**
 * 高亮词条纯数据快照。
 *
 * @param word 待高亮词；空白拒收，不进扫描序列
 * @param style 样式标识（样式名或令牌键）；本层不解析样式内容，只透传
 * @param priority 裁决优先级；同词多条词条时大者胜，同级先入保留
 */
data class HighlightTerm(
    val word: String,
    val style: String,
    val priority: Int,
)

/** 词条校验结论：有效词条与拒收词条互斥；拒收词条留原因，不进合并序列。 */
sealed interface TermStatus {

    /** 词条可用：词非空白。 */
    data class Valid(val term: HighlightTerm) : TermStatus

    /**
     * 词条拒收：不参与高亮。
     *
     * @param term 原始词条，保留备查，便于上层回写修正
     * @param reason 拒收原因（词空白）；只留结论字符串，不抛异常到内核边界
     */
    data class Rejected(val term: HighlightTerm, val reason: String) : TermStatus
}

/**
 * 合并后的词条回执。
 *
 * @param word 词条词面
 * @param style 胜出词条的样式标识
 * @param priority 胜出词条的优先级
 * @param merged 同词多条合并为一的标记；单条词条为 false
 * @param sourceCount 合并自几条原始词条；单条为 1
 */
data class MergedTerm(
    val word: String,
    val style: String,
    val priority: Int,
    val merged: Boolean,
    val sourceCount: Int,
)

/**
 * 整批词条合并报告。
 *
 * @param terms 合并去重后的词条序列，顺序按首次出现
 * @param mergedCount 发生同词合并的词面数（不是被合并掉的条目数）
 * @param rejectedCount 词空白被拒收的原始词条数
 */
data class TermMergeReport(
    val terms: List<MergedTerm>,
    val mergedCount: Int,
    val rejectedCount: Int,
)

/**
 * 词条校验与合并器。
 *
 * 为什么同词先合并再扫描：同一词面挂多条样式时，扫描期会重复命中同一段文本，区间互相
 * 覆盖；先按词面裁决成一条，扫描链路只面对无重复词面的序列，重叠裁决逻辑才不被自相
 * 重复的命中干扰。
 */
object Terms {

    /** 校验单条词条：词在任何样式下都必须有可见字面量，纯空白判 Rejected。 */
    fun validate(term: HighlightTerm): TermStatus {
        if (term.word.isBlank()) {
            return TermStatus.Rejected(term, "词空白")
        }
        return TermStatus.Valid(term)
    }

    /**
     * 整批词条校验 + 同词合并。
     *
     * 同词多条取优先级高者；优先级相同保留先入者。被合并掉的条目不计入 terms，但
     * sourceCount 保留原始条数，供上层回溯合并来源。
     */
    fun merge(terms: List<HighlightTerm>): TermMergeReport {
        val accepted = mutableListOf<HighlightTerm>()
        var rejectedCount = 0
        for (term in terms) {
            when (val status = validate(term)) {
                is TermStatus.Valid -> accepted.add(status.term)
                is TermStatus.Rejected -> rejectedCount++
            }
        }

        val byWord = LinkedHashMap<String, MutableList<HighlightTerm>>()
        for (term in accepted) {
            byWord.getOrPut(term.word.trim()) { mutableListOf() }.add(term)
        }

        val merged = mutableListOf<MergedTerm>()
        var mergedCount = 0
        for ((word, list) in byWord) {
            if (list.size == 1) {
                val only = list.first()
                merged.add(MergedTerm(word, only.style, only.priority, merged = false, sourceCount = 1))
            } else {
                mergedCount++
                val winner = list.reduce { a, b -> if (b.priority > a.priority) b else a }
                merged.add(MergedTerm(word, winner.style, winner.priority, merged = true, sourceCount = list.size))
            }
        }
        return TermMergeReport(terms = merged, mergedCount = mergedCount, rejectedCount = rejectedCount)
    }
}
