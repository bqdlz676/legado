package io.legado.app.core.text.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TermDictionary] 装载单测：简繁折叠、同键去重、冲突留痕、坏行不抛。
 */
class TermDictionaryTest {

    /** 繁简折叠：繁体「國」入键折叠为简体「国」，原写法保留在条目上。 */
    @Test
    fun `traditional term folds to simplified canonical form`() {
        val dict = TermDictionary.parseTsv("p1\t國\t地名")
        assertEquals(1, dict.entries.size)
        assertEquals("国", dict.entries.first().folded)
        assertEquals("國", dict.entries.first().term)
    }

    /** 同折叠词形同类别只留首个 id，后进 id 进冲突清单，不静默丢弃。 */
    @Test
    fun `duplicate same kind keeps first id and records conflict`() {
        val tsv = listOf("a1\t国\t地名", "a2\t国\t地名", "a3\t國\t地名")
        val dict = TermDictionary.parseTsv(tsv)
        assertEquals(1, dict.entries.size)
        assertEquals("a1", dict.entries.first().termId)
        assertEquals(1, dict.conflicts.size)
        assertEquals(listOf("a2", "a3"), dict.conflicts.first().discardedIds)
    }

    /** 同形不同类别不去重：典故与人物各留一条，供裁决层按优先级选。 */
    @Test
    fun `same folded text different kind both retained`() {
        val tsv = listOf("x1\t青莲\t典故", "x2\t青莲\t人物")
        val dict = TermDictionary.parseTsv(tsv)
        assertEquals(2, dict.entries.size)
        assertTrue(dict.conflicts.isEmpty())
    }

    /** 列数不足 / kind 未识别 / 空 id 全部进冲突清单，有效词条集不含坏行。 */
    @Test
    fun `malformed rows go to conflicts instead of throwing`() {
        val tsv = listOf("only-one-column", "b1\t\t地名", "c1\t泰山\t星系")
        val dict = TermDictionary.parseTsv(tsv)
        assertTrue(dict.entries.isEmpty())
        assertEquals(3, dict.conflicts.size)
    }

    /** 注释行与空行跳过，不进词条也不进冲突。 */
    @Test
    fun `comment and blank lines are skipped`() {
        val tsv = listOf("# 台账头", "", "d1\t黄河\t地名")
        val dict = TermDictionary.parseTsv(tsv)
        assertEquals(1, dict.entries.size)
        assertTrue(dict.conflicts.isEmpty())
    }

    /** 空输入：空词典、空冲突，maxTermLength 为零，不抛。 */
    @Test
    fun `empty input gives empty dictionary`() {
        val dict = TermDictionary.parseTsv(emptyList())
        assertTrue(dict.entries.isEmpty())
        assertTrue(dict.conflicts.isEmpty())
        assertEquals(0, dict.maxTermLength)
    }

    /** 英文别名 kind 同样可识别；未登记别名落冲突。 */
    @Test
    fun `kind english alias resolves`() {
        val dict = TermDictionary.parseTsv("e1\t李白\tperson")
        assertEquals(TermDictionary.TermKind.PERSON, dict.entries.first().kind)
        assertFalse(dict.conflicts.any { it.kind == null })
    }
}
