package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 附录 M deity 史源 / 红线过滤单测：小说史源拦下、红线词拦下、合法神话接入。纯 JVM。
 */
class DeitySourceFilterTest {

    @Test
    fun `上古神话通过`() {
        val entry = DeityEntry("d1", "句芒", "上古", "月令五方佐", "吕氏春秋.txt", "其神句芒")
        assertTrue(DeitySourceFilter.allowed(entry))
        assertNull(DeitySourceFilter.rejectReason(entry))
    }

    @Test
    fun `小说来源拦下`() {
        val entry = DeityEntry("d2", "某小说人物", "小说", "演义人物", "某小说.txt", "")
        assertFalse(DeitySourceFilter.allowed(entry))
        assertTrue(DeitySourceFilter.rejectReason(entry)?.contains("史源") == true)
    }

    @Test
    fun `红线词拦下`() {
        val entry = DeityEntry("d3", "某神", "民间", "祈福许愿", "民间.txt", "保佑平安")
        assertFalse(DeitySourceFilter.allowed(entry))
        assertTrue(DeitySourceFilter.rejectReason(entry)?.contains("红线词") == true)
    }

    @Test
    fun `批量过滤只留通过项`() {
        val list = listOf(
            DeityEntry("a", "句芒", "上古", "佐", "吕", ""),
            DeityEntry("b", "小说神", "小说", "演义", "小", ""),
            DeityEntry("c", "某神", "民间", "占卜", "民", "起卦"),
        )
        val kept = DeitySourceFilter.filter(list)
        assertEquals(1, kept.size)
        assertEquals("a", kept.first().id)
    }
}
