package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AhoCorasick2] 单测（FU-130 对照组；纯 JVM，只用 org.junit，不引 Android / ui）。
 *
 * 覆盖：正例 3 组（经典 AC 样例 / 同前缀最长优先 / 跨起点后缀重叠）、边界 3 组
 * （空模式集与空文本与无交集 / 超长文本 / 全标点）、反例 1 组（不存在的词不命中）。
 * 每条断言都是具体值；改坏失败链、输出链或同起点最长裁决时对应用例必须红。
 */
class AhoCorasick2Test {

    private fun engine(vararg terms: Pair<Int, String>): AhoCorasick2 =
        AhoCorasick2.build(terms.map { AhoCorasick2.Pattern(it.first, it.second) })

    /** 正例①：经典样例 ahishers 上 his / she / hers 命中；同起点的 he 被最长 hers 压下。 */
    @Test
    fun `classic sample emits his she hers with correct spans`() {
        val hits = engine(0 to "he", 1 to "she", 2 to "his", 3 to "hers")
            .scan("ahishers")

        assertEquals(
            listOf(
                AhoCorasick2.Hit(2, 1, 4),
                AhoCorasick2.Hit(1, 3, 6),
                AhoCorasick2.Hit(3, 4, 8),
            ),
            hits,
        )
    }

    /** 正例②：同前缀 ca / car 在 car 上同起点只留最长 car，短的 ca 压下。 */
    @Test
    fun `same start keeps longest match`() {
        val hits = engine(0 to "ca", 1 to "car").scan("car")

        assertEquals(listOf(AhoCorasick2.Hit(1, 0, 3)), hits)
    }

    /** 正例③：跨起点后缀重叠保留——she 命中时后缀 he 起点不同，两条都吐出。 */
    @Test
    fun `overlapping suffix hits from different starts are retained`() {
        val hits = engine(0 to "he", 1 to "she").scan("she")

        assertEquals(
            listOf(
                AhoCorasick2.Hit(1, 0, 3),
                AhoCorasick2.Hit(0, 1, 3),
            ),
            hits,
        )
    }

    /** 边界①：空模式集 / 空文本 / 文本与模式无交集，一律空命中，不抛。 */
    @Test
    fun `empty dictionary empty text and unrelated text yield no hits`() {
        assertTrue(engine().scan("anything").isEmpty())
        assertTrue(engine(0 to "he").scan("").isEmpty())
        assertTrue(engine(0 to "he", 1 to "she").scan("xyz").isEmpty())
    }

    /** 边界②：超长文本逐段命中不丢不错，首尾偏移钉死全长。 */
    @Test
    fun `very long text reports every occurrence with full span`() {
        val text = "ab".repeat(10_000)
        val hits = engine(0 to "ab").scan(text)

        assertEquals(10_000, hits.size)
        assertEquals(AhoCorasick2.Hit(0, 0, 2), hits.first())
        assertEquals(AhoCorasick2.Hit(0, 19_998, 20_000), hits.last())
    }

    /** 边界③：全标点文本不产出命中。 */
    @Test
    fun `all punctuation yields no hits`() {
        assertTrue(engine(0 to "北京").scan("，。！？、").isEmpty())
    }

    /** 反例：词典外的词不得命中；文本不含任何模式时返回空列表。 */
    @Test
    fun `absent pattern produces no hit`() {
        val hits = engine(0 to "李大钊").scan("张三丰在喝茶")

        assertTrue(hits.isEmpty())
    }
}
