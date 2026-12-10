package io.legado.app.core.a2.dictx2

/**
 * 单条来源释义快照。
 *
 * @param source 来源标识（如词典名 / 篇目）；同词头多源并列时按它区分出处
 * @param weight 来源权重，越大越靠前；本层不规定取值区间，只按数值降序合并
 * @param text 释义正文；空白释义不在这里剔除，词头有效性才是本层判 invalid 的入口
 */
data class DictSense(
    val source: String,
    val weight: Double,
    val text: String,
)

/** 合并结论：有效词条与空词头互斥；空词头显式标 Invalid，不出空壳词条。 */
sealed interface MergeOutcome {

    /**
     * 有效合并结果。
     *
     * @param headword 词头（非空白）
     * @param senses 去重并按权重降序排好的释义序列
     * @param merged 是否发生过跨源重复释义去重；发生过即标 merged，供统计留痕
     * @param duplicateCount 被去重剔除的释义条数
     */
    data class Merged(
        val headword: String,
        val senses: List<DictSense>,
        val merged: Boolean,
        val duplicateCount: Int,
    ) : MergeOutcome

    /** 词头为空白：无词形可索引，整条判 invalid 跳过，不进合并表。 */
    data object Invalid : MergeOutcome
}

/**
 * 同词多源释义合并器：按来源权重排序拼接，归一全等的重复释义去重并标 merged。
 *
 * 排序口径：权重降序；同权重按来源标识升序；仍相同按入参首现顺序稳定保留。
 * 为什么用稳定排序：词典装载顺序本身是来源优先级的兜底线索，权重打平时不能让
 * 排序结果随 JDK 版本漂移，否则同一份语料两次合并顺序不同，对账会对不上。
 *
 * 去重口径委托 [DictDedup]：本件只负责排序、判重与留痕，重复判定规则不写第二份。
 */
object DictMerger {

    /**
     * 合并一个词头下的全部来源释义。
     *
     * @param headword 词头；空白（含纯空白）直接判 Invalid
     * @param senses 该词头的来源释义序列；空序列仍是有效词条，只是释义为空
     */
    fun merge(headword: String, senses: List<DictSense>): MergeOutcome {
        if (headword.isBlank()) {
            return MergeOutcome.Invalid
        }

        val ordered = senses.sortedWith(
            compareByDescending<DictSense> { it.weight }
                .thenBy { it.source }
                .thenBy { it.text },
        )

        val kept = mutableListOf<DictSense>()
        var duplicateCount = 0
        for (sense in ordered) {
            val duplicated = kept.any { DictDedup.areDuplicates(it.text, sense.text) }
            if (duplicated) {
                duplicateCount += 1
            } else {
                kept.add(sense)
            }
        }

        return MergeOutcome.Merged(
            headword = headword.trim(),
            senses = kept,
            merged = duplicateCount > 0,
            duplicateCount = duplicateCount,
        )
    }
}
