package io.legado.app.core.a2.trie2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * trie2 三件（PrefixTrie2 / Model / TrieStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：插入终端置位；前缀查询字典序升序；最长前缀匹配取末个
 * 终端词；删除回收空叶链、保留分叉；重复插入 ASSUMED；前缀命中 CLAMPED；空白与
 * 路径不存在 INVALID。
 */
class Trie2Test {

    /** 正例：插入「山」后命中，词数 1。 */
    @Test
    fun insertContainsPositive() {
        val trie = PrefixTrie2()
        assertEquals(TrieMark2.PLAIN, trie.insert("山"))
        assertTrue(trie.contains("山"))
        assertEquals(1, trie.size)
    }

    /** 边界：空表查询任意词均不命中。 */
    @Test
    fun containsMissingFalse() {
        val trie = PrefixTrie2()
        assertFalse(trie.contains("山"))
    }

    /** 非法：空串与纯空白插入均 INVALID，表仍为空。 */
    @Test
    fun blankInsertInvalid() {
        val trie = PrefixTrie2()
        assertEquals(TrieMark2.INVALID, trie.insert(""))
        assertEquals(TrieMark2.INVALID, trie.insert("   "))
        assertEquals(0, trie.size)
    }

    /** 推定：重复插入已存在词，第二次 ASSUMED，词数不重复计。 */
    @Test
    fun duplicateInsertAssumed() {
        val trie = PrefixTrie2()
        trie.insert("山")
        assertEquals(TrieMark2.ASSUMED, trie.insert("山"))
        assertEquals(1, trie.size)
    }

    /** 正例：前缀「山」下三词按字典序返回 [山河, 山光, 山水]。 */
    @Test
    fun keysWithPrefixAll() {
        val trie = PrefixTrie2()
        trie.insert("山水")
        trie.insert("山河")
        trie.insert("山光")
        val query = trie.keysWithPrefix("山")
        assertEquals(listOf("山光", "山水", "山河"), query.matched)
        assertEquals("山光", query.longest)
        assertEquals(TrieMark2.PLAIN, query.mark)
    }

    /** 边界：前缀路径不存在，空回执 PLAIN。 */
    @Test
    fun keysWithPrefixMissing() {
        val trie = PrefixTrie2()
        trie.insert("山水")
        val query = trie.keysWithPrefix("水")
        assertTrue(query.matched.isEmpty())
        assertNull(query.longest)
        assertEquals(TrieMark2.PLAIN, query.mark)
    }

    /** 非法：空前缀查询 INVALID，空回执。 */
    @Test
    fun blankPrefixQueryInvalid() {
        val trie = PrefixTrie2()
        val query = trie.keysWithPrefix("")
        assertTrue(query.matched.isEmpty())
        assertEquals(TrieMark2.INVALID, query.mark)
    }

    /** 正例：最长前缀匹配，「春眠」命中「春」，「春秋笔法」命中「春秋」。 */
    @Test
    fun longestPrefixOf() {
        val trie = PrefixTrie2()
        trie.insert("春")
        trie.insert("春秋")
        assertEquals("春", trie.longestPrefixOf("春眠"))
        assertEquals("春秋", trie.longestPrefixOf("春秋笔法"))
    }

    /** 边界：查询串无任何前缀命中，回 null，PLAIN。 */
    @Test
    fun longestPrefixNone() {
        val trie = PrefixTrie2()
        trie.insert("春")
        assertNull(trie.longestPrefixOf("夏"))
        assertEquals(TrieMark2.PLAIN, trie.lastMark)
    }

    /** 正例：删除「abc」不影响兄弟分支「abd」。 */
    @Test
    fun deleteExistingKeepsSibling() {
        val trie = PrefixTrie2()
        trie.insert("abc")
        trie.insert("abd")
        assertEquals(TrieMark2.PLAIN, trie.delete("abc"))
        assertFalse(trie.contains("abc"))
        assertTrue(trie.contains("abd"))
        assertEquals(1, trie.size)
    }

    /** 非法：删除路径在表内完全不存在，INVALID，不改表。 */
    @Test
    fun deleteAbsentPathInvalid() {
        val trie = PrefixTrie2()
        trie.insert("abc")
        assertEquals(TrieMark2.INVALID, trie.delete("xyz"))
        assertEquals(1, trie.size)
    }

    /** 钳制：删除只命中非终端前缀「ab」，CLAMPED，子树「abc」保留。 */
    @Test
    fun deleteNonTerminalClamped() {
        val trie = PrefixTrie2()
        trie.insert("abc")
        assertEquals(TrieMark2.CLAMPED, trie.delete("ab"))
        assertTrue(trie.contains("abc"))
        assertEquals(1, trie.size)
    }

    /** 回收：删除叶唯一词后空链路摘除；分叉节点保留，兄弟词仍可查。 */
    @Test
    fun emptyNodeReclaimed() {
        val trie = PrefixTrie2()
        trie.insert("abc")
        trie.insert("abd")
        trie.delete("abc")
        assertEquals(listOf("abd"), trie.keysWithPrefix("ab").matched)
        trie.insert("林")
        trie.delete("林")
        assertTrue(trie.keysWithPrefix("林").matched.isEmpty())
    }

    /** 混合生命周期：插入四词删一词，前缀查询与词数同步反映。 */
    @Test
    fun mixedLifecycle() {
        val trie = PrefixTrie2()
        listOf("甲", "乙", "丙", "丁").forEach { trie.insert(it) }
        trie.delete("乙")
        assertEquals(3, trie.size)
        assertFalse(trie.contains("乙"))
        assertTrue(trie.contains("甲") && trie.contains("丙") && trie.contains("丁"))
    }

    /** 统计快照三态分桶对账：insert 4、query 2、delete 3，净词 1，assumed 1、clamped 1、invalid 3。 */
    @Test
    fun snapshotBuckets() {
        val recorder = TrieStats2Recorder()
        val trie = PrefixTrie2()
        recorder.recordInsert(trie.insert("山"))
        recorder.recordInsert(trie.insert("水"))
        recorder.recordInsert(trie.insert("山"))
        recorder.recordInsert(trie.insert(""))
        recorder.recordQuery(trie.keysWithPrefix("山"))
        recorder.recordQuery(trie.keysWithPrefix(""))
        trie.insert("abc")
        recorder.recordDelete(trie.delete("水"))
        recorder.recordDelete(trie.delete("ab"))
        recorder.recordDelete(trie.delete("zzz"))
        val snap = recorder.snapshot()
        assertEquals(9, snap.rounds)
        assertEquals(4, snap.insertCount)
        assertEquals(2, snap.queryCount)
        assertEquals(3, snap.deleteCount)
        assertEquals(1, snap.wordCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(3, snap.invalidCount)
    }
}
