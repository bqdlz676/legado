package io.legado.app.core.a2.trie2

/**
 * 前缀树画像只读快照：轮次 + 三类操作计数 + 当前词数 + 三态分桶计数。
 *
 * 为什么用不可变快照：词表链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param insertCount 插入次数
 * @param queryCount 前缀 / 最长前缀查询次数
 * @param deleteCount 删除次数
 * @param wordCount 净留存词数（PLAIN 插入 +1，PLAIN 删除 -1）
 * @param assumedCount 推定态条数（重复插入）
 * @param clampedCount 钳制态条数（删除仅命中前缀）
 * @param invalidCount 非法态条数（空白入参 / 路径不存在）
 */
data class TrieStats2(
    val rounds: Int,
    val insertCount: Int,
    val queryCount: Int,
    val deleteCount: Int,
    val wordCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: TrieStats2 = TrieStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；字符路径与终端标记管理归 [PrefixTrie2]。
 */
class TrieStats2Recorder {

    private var rounds = 0
    private var inserts = 0
    private var queries = 0
    private var deletes = 0
    private var words = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: TrieMark2) {
        when (mark) {
            TrieMark2.ASSUMED -> assumed++
            TrieMark2.CLAMPED -> clamped++
            TrieMark2.INVALID -> invalid++
            TrieMark2.PLAIN -> Unit
        }
    }

    /** 上报一次插入；新词净增一词。 */
    fun recordInsert(mark: TrieMark2) {
        rounds++
        inserts++
        if (mark == TrieMark2.PLAIN) words++
        bump(mark)
    }

    /** 上报一次前缀 / 最长前缀查询。 */
    fun recordQuery(query: TrieQuery2) {
        rounds++
        queries++
        bump(query.mark)
    }

    /** 上报一次删除；命中终端净减一词。 */
    fun recordDelete(mark: TrieMark2) {
        rounds++
        deletes++
        if (mark == TrieMark2.PLAIN) words--
        bump(mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TrieStats2 =
        TrieStats2(
            rounds = rounds,
            insertCount = inserts,
            queryCount = queries,
            deleteCount = deletes,
            wordCount = words,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
