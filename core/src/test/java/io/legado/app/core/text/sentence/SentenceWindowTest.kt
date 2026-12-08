package io.legado.app.core.text.sentence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SentenceWindow] 偏移落句单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：句中 / 首句首字 / 末句末字精确命中；越界与标点偏移回最近合法句并标 approx；
 * 空句列返回 null。改坏最近邻取舍或近似标记口径，对应用例即红。
 */
class SentenceWindowTest {

    private val sentences = SentenceSplitter()
        .split("甲句。乙句。丙句。")

    @Test
    fun `hits middle sentence and boundary sentences exactly`() {
        // 句中偏移 → 中间句；首句首字、末句末字均在正文区间内，精确命中。
        val middle = assertNotNull(SentenceWindow.locate(sentences, 4))
        assertEquals("乙句", middle.sentence.text)
        assertFalse(middle.approx)

        val first = assertNotNull(SentenceWindow.locate(sentences, 0))
        assertEquals("甲句", first.sentence.text)
        assertFalse(first.approx)

        val last = assertNotNull(SentenceWindow.locate(sentences, 7))
        assertEquals("丙句", last.sentence.text)
        assertFalse(last.approx)
    }

    @Test
    fun `out of range offset falls back to nearest end sentence with approx`() {
        // 负偏移夹到首句；超大偏移夹到末句；两者都属近似命中。
        val beforeStart = assertNotNull(SentenceWindow.locate(sentences, -3))
        assertEquals("甲句", beforeStart.sentence.text)
        assertTrue(beforeStart.approx)

        val pastEnd = assertNotNull(SentenceWindow.locate(sentences, 99))
        assertEquals("丙句", pastEnd.sentence.text)
        assertTrue(pastEnd.approx)
    }

    @Test
    fun `offset on punctuation falls back to nearest sentence with approx`() {
        // 偏移 2 落在首句尾标点「。」位（句间空隙）：距前句尾界 0、距后句首界 1，归前句。
        val hit = assertNotNull(SentenceWindow.locate(sentences, 2))
        assertEquals("甲句", hit.sentence.text)
        assertTrue(hit.approx)
    }

    @Test
    fun `empty sentence list returns null`() {
        // 无合法句可回退：不造占位句，交上层按空数据兜底。
        assertNull(SentenceWindow.locate(emptyList(), 0))
    }
}
