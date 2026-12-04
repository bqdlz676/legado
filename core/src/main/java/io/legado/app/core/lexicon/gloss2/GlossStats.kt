package io.legado.app.core.lexicon.gloss2

/**
 * 义项层统计只读快照。
 *
 * @property senseCount 入库义项总数（不含被去重的 dup）
 * @property dupCount 重复义项被拒次数
 * @property wordCount 有义项的词数
 * @property avgSensesPerWord 平均每词义项数；空表为 0.0
 */
data class GlossStats2(
    val senseCount: Int,
    val dupCount: Int,
    val wordCount: Int,
    val avgSensesPerWord: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游拆字段碰空指针。 */
        val Empty: GlossStats2 = GlossStats2(0, 0, 0, 0.0)

        /** 由义项登记表装配快照；空输入全零，不抛。 */
        fun build(registry: SenseRegistry): GlossStats2 {
            val words = registry.words()
            val avg = if (words.isEmpty()) 0.0 else registry.senseCount().toDouble() / words.size
            return GlossStats2(
                senseCount = registry.senseCount(),
                dupCount = registry.dupCount,
                wordCount = words.size,
                avgSensesPerWord = avg,
            )
        }
    }
}
