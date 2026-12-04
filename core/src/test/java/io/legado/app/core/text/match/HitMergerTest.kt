package io.legado.app.core.text.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HitMerger] 裁决单测：最长优先、kind 优先序、等长平手定序、纯函数不改入参。
 */
class HitMergerTest {

    private fun hit(
        start: Int,
        end: Int,
        id: String,
        kind: TermDictionary.TermKind,
        term: String = id,
    ) = HitMerger.TermHit(start, end, id, term, kind)

    /** 最长优先：「中国人」压住叠在其上的「中国」，胜者跨度更大。 */
    @Test
    fun `longer hit wins over shorter overlapping hit`() {
        val hits = listOf(
            hit(0, 2, "cn", TermDictionary.TermKind.PLACE, "中国"),
            hit(0, 3, "cny", TermDictionary.TermKind.PLACE, "中国人"),
        )
        val result = HitMerger.resolve(hits)
        assertEquals(listOf("cny"), result.winners.map { it.termId })
        assertEquals(listOf("cn"), result.suppressed.map { it.termId })
    }

    /** 等长跨 kind：典故优先于人物，人物优先于地名，依此类推。 */
    @Test
    fun `same length resolves by kind priority`() {
        val hits = listOf(
            hit(0, 2, "person", TermDictionary.TermKind.PERSON, "青莲"),
            hit(0, 2, "allusion", TermDictionary.TermKind.ALLUSION, "青莲"),
        )
        val result = HitMerger.resolve(hits)
        assertEquals("allusion", result.winners.first().termId)
        assertEquals("person", result.suppressed.first().termId)
    }

    /** 优先级序：人物 > 地名 > 名物 > 度量，逐级压过。 */
    @Test
    fun `kind priority order person place object measure`() {
        val hits = listOf(
            hit(1, 3, "measure", TermDictionary.TermKind.MEASURE),
            hit(1, 3, "object", TermDictionary.TermKind.OBJECT),
            hit(1, 3, "place", TermDictionary.TermKind.PLACE),
            hit(1, 3, "person", TermDictionary.TermKind.PERSON),
        )
        val winner = HitMerger.resolve(hits).winners.first()
        assertEquals("person", winner.termId)
    }

    /** 不重叠的命中全部保留，抑制清单为空。 */
    @Test
    fun `non overlapping hits all retained`() {
        val hits = listOf(
            hit(0, 2, "a", TermDictionary.TermKind.PLACE),
            hit(2, 4, "b", TermDictionary.TermKind.PLACE),
        )
        val result = HitMerger.resolve(hits)
        assertEquals(2, result.winners.size)
        assertTrue(result.suppressed.isEmpty())
    }

    /** 端点相接不算重叠：[0,2) 与 [2,4) 可并存。 */
    @Test
    fun `touching endpoints do not overlap`() {
        val hits = listOf(
            hit(0, 2, "a", TermDictionary.TermKind.ALLUSION),
            hit(2, 4, "b", TermDictionary.TermKind.ALLUSION),
        )
        assertEquals(2, HitMerger.resolve(hits).winners.size)
    }

    /** 纯函数：入参列表不被改写；重复调用结果一致。 */
    @Test
    fun `resolver does not mutate input and is deterministic`() {
        val hits = listOf(
            hit(0, 3, "long", TermDictionary.TermKind.PLACE),
            hit(0, 2, "short", TermDictionary.TermKind.ALLUSION),
        )
        val before = hits.map { it.termId }
        val first = HitMerger.resolve(hits)
        val second = HitMerger.resolve(hits)
        assertEquals(before, hits.map { it.termId })
        assertEquals(first.winners.map { it.termId }, second.winners.map { it.termId })
        assertEquals(first.suppressed.map { it.termId }, second.suppressed.map { it.termId })
    }

    /** 空输入直接给双空。 */
    @Test
    fun `empty input gives empty result`() {
        val result = HitMerger.resolve(emptyList())
        assertTrue(result.winners.isEmpty())
        assertTrue(result.suppressed.isEmpty())
    }
}
