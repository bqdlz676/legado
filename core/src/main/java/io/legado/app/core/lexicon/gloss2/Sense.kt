package io.legado.app.core.lexicon.gloss2

/** 义项入账回执：ADDED 新义项；DUP 同词同义项重复；REJECTED 脏输入。 */
enum class DupResult { ADDED, DUP, REJECTED }

/**
 * 义项登记表：词 → 义项列表；同词同义项去重并标 dup。
 *
 * 口径：
 * - 义项按首见序保留；重复加入完全相同的义项不二次入库，dupCount +1。
 * - 空白词、空白义项判 REJECTED，不入索引、不计 dup。
 * - 不同词的义项互不串表；义项排序另走 [Rank2]。
 */
class SenseRegistry {

    private val senses = mutableMapOf<String, MutableList<String>>()

    /** 重复义项被拒累计次数。 */
    var dupCount = 0
        private set

    /**
     * 登记一条义项。
     *
     * @return ADDED 新入账；DUP 同词已有同义项；REJECTED 输入不合法
     */
    fun add(word: String, sense: String): DupResult {
        if (word.isBlank() || sense.isBlank()) return DupResult.REJECTED
        val list = senses.getOrPut(word) { mutableListOf() }
        if (list.contains(sense)) {
            dupCount++
            return DupResult.DUP
        }
        list.add(sense)
        return DupResult.ADDED
    }

    /** 取某词义项，按首见序；无登记返空表。 */
    fun sensesOf(word: String): List<String> = senses[word]?.toList().orEmpty()

    /** 全部有义项的词。 */
    fun words(): Set<String> = senses.keys.toSet()

    /** 入库义项总数（不含被去重的 dup）。 */
    fun senseCount(): Int = senses.values.sumOf { it.size }
}
