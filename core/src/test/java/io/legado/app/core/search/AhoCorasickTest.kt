package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AhoCorasick] 单测（FU-130；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖规格点名六组：重叠命中、最左最长、空表、重复模式、未命中、单字符模式。
 * 每条断言都是具体 patternId / 起终点；改坏失败链、输出链、重叠裁决或重复归并时
 * 对应用例必须红。
 */
class AhoCorasickTest {

    @Test
    fun `重叠命中同模式两次出现分别吐出`() {
        // 红点：失败链 / 输出链断掉，第二次出现漏吐，命中序列断言红。
        val ac = AhoCorasick.build(listOf("他说"))
        val hits = ac.scan("他说他说", overlap = true)
        assertEquals(
            listOf(
                Hit(0, 0, 2),
                Hit(0, 2, 4),
            ),
            hits,
        )
    }

    @Test
    fun `最左最长同起点压到最长一条`() {
        // 红点：非重叠模式下短命中压不下长命中，或贪心区间裁决错位，命中序列断言红。
        val ac = AhoCorasick.build(listOf("他说", "他说他说"))
        val hits = ac.scan("他说他说", overlap = false)
        assertEquals(listOf(Hit(1, 0, 4)), hits)
    }

    @Test
    fun `空模式表可扫描空机不抛`() {
        // 红点：空表 build 抛异常，或 scan 吐出臆造命中；本表必须为空且不抛。
        val ac = AhoCorasick.build(emptyList())
        assertEquals(0, ac.scan("随便什么文字").size)
        assertEquals(0, ac.scan("").size)
    }

    @Test
    fun `重复模式串按首个 patternId 归并`() {
        // 红点：重复串挂了第二个 id，结果出现 patternId 1，本用例红。
        val ac = AhoCorasick.build(listOf("他说", "他说"))
        val hits = ac.scan("他说他说")
        assertEquals(
            listOf(
                Hit(0, 0, 2),
                Hit(0, 2, 4),
            ),
            hits,
        )
        assertTrue(hits.none { it.patternId == 1 })
    }

    @Test
    fun `未出现的模式绝不返回命中`() {
        // 红点：失败链误吐不存在的词，本表非空即红。
        val ac = AhoCorasick.build(listOf("李白", "长安"))
        assertEquals(0, ac.scan("杜甫作诗").size)
    }

    @Test
    fun `单字符模式逐字符命中`() {
        // 红点：单字符 Trie 分支或 fail 链漏挂，对应位置命中断言红。
        val ac = AhoCorasick.build(listOf("他"))
        val hits = ac.scan("他说他")
        assertEquals(
            listOf(
                Hit(0, 0, 1),
                Hit(0, 2, 3),
            ),
            hits,
        )
    }
}
