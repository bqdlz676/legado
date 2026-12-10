package io.legado.app.core.a2.dictx2

/**
 * 释义近似重复判定：只做「去标点与空白后全等」一条确定性口径，不引入编辑距离、
 * 子串包含或分词相似度等模糊阈值。
 *
 * 为什么不做模糊匹配：词典释义合并的下游是回源对账与异说并存，一旦把近义但不同的
 * 两条判成重复，被吞掉的那条说法无法从结果里恢复；而阈值取多少没有先验基准，
 * 放宽就误并、收紧就漏并，调参代价会随语料反复发生。全等归一可回归、可人工复核，
 * 边界情形交给上层判，内核不替人下「意思相同」的结论。
 */
object DictDedup {

    /**
     * 归一化：剔除标点与全部空白，只保留字母、数字与汉字等文字数字字符。
     *
     * 为什么按字符类别过滤而不是列一张标点表：标点在全半角、竖排横排、中西文之间
     * 形态很多，列表必然漏网；字符类别判定由 Unicode 标准给口径，新增标点无需改表。
     * 大小写在归一步不折：同词头下两条释义若仅大小写不同，是否并条由来源层决定，
     * 本层只负责把书写噪声抹平，不擅自改词义。
     */
    fun normalize(text: String): String {
        val kept = StringBuilder(text.length)
        for (ch in text) {
            if (ch.isLetterOrDigit() && !ch.isWhitespace()) {
                kept.append(ch)
            }
        }
        return kept.toString()
    }

    /**
     * 两条释义是否重复：归一后全等即重复。
     *
     * 两条都被剔成空串（纯标点纯空白）时也算重复：空释义本身没有区分度，并条后
     * 由统计层记 invalid 支路，不会把一条空白误当成有效异说保留下来。
     */
    fun areDuplicates(a: String, b: String): Boolean = normalize(a) == normalize(b)

    /**
     * 逐条去重：保留每条释义的首现副本，后续与已保留项归一全等的判为重复剔除。
     *
     * 为什么保首现而不是保权重更高的那条：去重是书写层口径，权重排序归 Merge 件；
     * 两个职责拆开后，本件可被任意列表复用，不反向耦合来源权重模型。
     *
     * @param texts 原始释义序列，保持入参顺序
     * @return 去重报告：kept 为首现保留序列，removed 为剔除条数，duplicateCount 为重复判定次数
     */
    fun dedupe(texts: List<String>): DedupReport {
        val kept = mutableListOf<String>()
        val seenNormalized = mutableSetOf<String>()
        var removed = 0
        for (raw in texts) {
            val norm = normalize(raw)
            if (seenNormalized.contains(norm)) {
                removed += 1
            } else {
                seenNormalized.add(norm)
                kept.add(raw)
            }
        }
        return DedupReport(kept = kept, removed = removed, duplicateCount = removed)
    }
}

/**
 * 去重结果快照：保留序列按入参首现顺序；重复条数与重复判定次数同值留痕，
 * 供统计层分别对账「剔了多少条」与「命中了多少次重复」。
 */
data class DedupReport(
    val kept: List<String>,
    val removed: Int,
    val duplicateCount: Int,
)
