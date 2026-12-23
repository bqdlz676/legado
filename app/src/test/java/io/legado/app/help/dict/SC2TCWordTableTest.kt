package io.legado.app.help.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-PARALLEL-01 词级简繁词表单测：词表命中、未命中保留原字并标注、双向转换、单字表兜底。
 */
class SC2TCWordTableTest {

    @Test
    fun `词组命中转繁体`() {
        val r = SC2TCWordTable.toTrad("头发云雾")
        assertEquals("頭髮雲霧", r.text)
        assertFalse(r.hasMiss)
    }

    @Test
    fun `繁体回简体`() {
        val r = SC2TCWordTable.toSimp("頭髮雲霧")
        assertEquals("头发云雾", r.text)
        assertFalse(r.hasMiss)
    }

    @Test
    fun `未命中字保留原字并显式标注`() {
        val r = SC2TCWordTable.toTrad("面包龘")
        // 面包命中「麵包」；龘词表 / 单字表均无，保留原字并进 missed
        assertEquals("麵包龘", r.text)
        assertTrue(r.hasMiss)
        assertEquals('龘', r.missed.single().char)
        assertEquals("麵包〔龘〕", r.markedText())
    }

    @Test
    fun `单字映射兜底命中不记未命中`() {
        val charMap = mapOf('后' to '後')
        val r = SC2TCWordTable.toTrad("后面", charMap)
        // 词表「后面」已命中；再验单字兜底：给一个词表外的字
        val single = SC2TCWordTable.toTrad("后", charMap)
        assertEquals("後", single.text)
        assertFalse(single.hasMiss)
    }

    @Test
    fun `空白与非汉字原样保留`() {
        val r = SC2TCWordTable.toTrad("A1 ，。")
        assertEquals("A1 ，。", r.text)
        assertFalse(r.hasMiss)
    }

    @Test
    fun `空文本回落空结论`() {
        val r = SC2TCWordTable.toTrad("")
        assertTrue(r.text.isEmpty())
        assertFalse(r.hasMiss)
    }
}
