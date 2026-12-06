package io.legado.app.core.text.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AhoCorasick] 引擎单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖点：①经典 AC 样例 he/she/his/hers；③失败链与 output 链跳转正确；
 * ④空词典 / 空文本 / 全无命中。每条用例注释标出改坏哪条生产规则会让它红。
 */
class AhoCorasickTest {

    private fun engine(vararg terms: Pair<Int, String>): AhoCorasick =
        AhoCorasick.build(terms.map { AhoCorasick.Term(it.first, it.second) })

    /** ①经典样例：文本 ahishers 上 his/she/he/hers 四条命中，区间不得互相错位。 */
    @Test
    fun `classic sample emits his she he hers at correct spans`() {
        val engine = engine(
            0 to "he",
            1 to "she",
            2 to "his",
            3 to "hers",
        )
        val hits = engine.match("ahishers").toList()
        val byId = hits.associateBy { it.termId }

        assertEquals(AhoCorasick.Hit(1, 4, 2), byId[2])  // his
        assertEquals(AhoCorasick.Hit(3, 6, 1), byId[1])  // she
        assertEquals(AhoCorasick.Hit(4, 6, 0), byId[0])  // he
        assertEquals(AhoCorasick.Hit(4, 8, 3), byId[3])  // hers
    }

    /** ③失败链把后缀交回祖先节点：she 命中时沿 fail 链补出后缀 he 的 output。 */
    @Test
    fun `fail chain merges suffix output he under she`() {
        val engine = engine(0 to "he", 1 to "she")
        val hits = engine.match("she").toList()
        val spans = hits.map { it.start to it.end }.toSet()
        assertTrue("she [0,3) 应命中", spans.contains(0 to 3))
        assertTrue("后缀 he [1,3) 应经失败链补出", spans.contains(1 to 3))
    }

    /** ③前缀共享：同一状态按字符下行，回退只走失败链不回溯文本指针。 */
    @Test
    fun `shared prefix walks down without backtracking text`() {
        val engine = engine(0 to "cat", 1 to "car", 2 to "ca")
        val hits = engine.match("car").toList()
        val byId = hits.associateBy { it.termId }
        assertEquals(AhoCorasick.Hit(0, 2, 2), byId[2])  // ca
        assertEquals(AhoCorasick.Hit(0, 3, 1), byId[1])  // car
    }

    /** ④空词典：任何文本都不给命中，不抛。 */
    @Test
    fun `empty dictionary yields no hits`() {
        val engine = engine()
        assertTrue(engine.match("anything").toList().isEmpty())
    }

    /** ④空文本：直接给空序列，不走进状态机。 */
    @Test
    fun `empty text yields no hits`() {
        val engine = engine(0 to "he")
        assertTrue(engine.match("").toList().isEmpty())
    }

    /** ④文本与词条无交集：空命中。 */
    @Test
    fun `unrelated text yields no hits`() {
        val engine = engine(0 to "he", 1 to "she")
        assertTrue(engine.match("xyz").toList().isEmpty())
    }

    /** 区间越界钳位：from/to 非法时按空区间处理，不抛下标异常。 */
    @Test
    fun `clamped range avoids index errors`() {
        val engine = engine(0 to "he")
        assertTrue(engine.match("he", from = 5, to = 1).toList().isEmpty())
        assertTrue(engine.match("he", from = -3, to = -1).toList().isEmpty())
    }
}
