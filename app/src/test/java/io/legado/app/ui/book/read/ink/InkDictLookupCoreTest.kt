package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选词词典归一 / 合法性裁决纯逻辑单测（D02）。
 */
class InkDictLookupCoreTest {

    @Test
    fun `空白与纯标点落选`() {
        assertNull(InkDictLookupCore.normalize(null))
        assertNull(InkDictLookupCore.normalize(""))
        assertNull(InkDictLookupCore.normalize("   "))
        assertNull(InkDictLookupCore.normalize("，。！？"))
        assertFalse(InkDictLookupCore.isLookupable("、"))
    }

    @Test
    fun `首尾标点剥离保留词条`() {
        assertEquals("明月", InkDictLookupCore.normalize("「明月」"))
        assertEquals("红楼梦", InkDictLookupCore.normalize("《红楼梦》"))
        assertEquals("book", InkDictLookupCore.normalize("(book)"))
        assertEquals("词", InkDictLookupCore.normalize(" 词 "))
        assertTrue(InkDictLookupCore.isLookupable("词条"))
    }

    @Test
    fun `超长选词截断到上限短语整体保留`() {
        val long = "字".repeat(60)
        val normalized = InkDictLookupCore.normalize(long)
        assertEquals(InkDictLookupCore.MAX_WORD_LENGTH, normalized?.length)

        val phrase = InkDictLookupCore.normalize(" 床前 明月 ")
        assertEquals("床前 明月", phrase)
    }
}
