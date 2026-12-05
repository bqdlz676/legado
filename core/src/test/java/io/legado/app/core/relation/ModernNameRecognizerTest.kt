package io.legado.app.core.relation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D15 现代文人名识别单测：姓氏起手成候选、位区间正确、称谓后缀与停用词剔除、
 * 两字候选口径、同文本两次扫描结果一致。
 */
class ModernNameRecognizerTest {

    @Test
    fun `姓氏加名字识别为候选并带回位区间`() {
        val hits = ModernNameRecognizer.findNames("王明走进房间，李娜随后进来")
        assertEquals(2, hits.size)
        assertEquals("王明", hits[0].name)
        assertEquals(0, hits[0].start)
        assertEquals(2, hits[0].end)
        assertEquals("李娜", hits[1].name)
        assertEquals(7, hits[1].start)
        assertEquals(9, hits[1].end)
    }

    @Test
    fun `称谓后缀不算人名原形`() {
        val hits = ModernNameRecognizer.findNames("王先生推门进来")
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `代词与普通名词停用词不入选`() {
        val hits = ModernNameRecognizer.findNames("我们大家在这个地方说起事情")
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `单字姓氏不成候选`() {
        val hits = ModernNameRecognizer.findNames("王在路边")
        assertTrue(hits.all { it.name.length >= 2 })
    }

    @Test
    fun `同文本两次扫描结果逐位一致`() {
        val text = "赵六与孙七结伴而行，周八随后赶到"
        assertEquals(ModernNameRecognizer.findNames(text), ModernNameRecognizer.findNames(text))
    }

    @Test
    fun `空文本返回空清单`() {
        assertTrue(ModernNameRecognizer.findNames("").isEmpty())
        assertNull(ModernNameRecognizer.findNames("x").firstOrNull())
    }
}
