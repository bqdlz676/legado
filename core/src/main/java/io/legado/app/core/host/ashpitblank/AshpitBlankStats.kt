package io.legado.app.core.host.ashpitblank

// 统计件：按七类（正常 + 六类兜底）分账，另记修复字段数与严重度分布；
// data class 自带相等性，不手写 copy/equals/hashCode。Empty 兜底永不为 null。

/** 累计计数：每一类命中次数、被替换字段总数与三档严重度分别落账。 */
data class AshpitBlankStats(
    val resolvedCount: Int,
    val validCount: Int,
    val emptyBodyCount: Int,
    val zeroDiameterCount: Int,
    val negativeHeightCount: Int,
    val allNanCount: Int,
    val oversizedCount: Int,
    val undersizedCount: Int,
    val repairedFieldCount: Int,
    val noticeCount: Int,
    val warningCount: Int,
    val severeCount: Int
) {
    /**
     * 快照即自身：统计不可变。
     * 为什么直接返回自身：计数落成 data class 后不会被后续登记改动，外露引用也不会误改累计。
     */
    fun snapshot(): AshpitBlankStats = this

    companion object {
        /**
         * 空态兜底：全零计数。
         * 为什么复用同一零值对象：空台账不必先拼空规格再汇总，调用方直接取零值对照。
         */
        val Empty: AshpitBlankStats = AshpitBlankStats(
            resolvedCount = 0,
            validCount = 0,
            emptyBodyCount = 0,
            zeroDiameterCount = 0,
            negativeHeightCount = 0,
            allNanCount = 0,
            oversizedCount = 0,
            undersizedCount = 0,
            repairedFieldCount = 0,
            noticeCount = 0,
            warningCount = 0,
            severeCount = 0
        )
    }
}
