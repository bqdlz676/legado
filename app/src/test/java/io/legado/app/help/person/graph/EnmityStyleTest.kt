package io.legado.app.help.person.graph

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-EXIST-01 敌对边样式契约单测：敌对朱砂虚线、非敌对铜色实线、线宽随权重封顶。
 */
class EnmityStyleTest {

    @Test
    fun `敌对标签走朱砂虚线`() {
        listOf("敌对", "仇怨", "背叛", "陷害", "征伐").forEach { label ->
            assertTrue(label, EnmityStyle.isHostile(label))
            assertEquals(EnmityStyle.HOSTILE_COLOR_ARGB, EnmityStyle.colorFor(label))
            assertArrayEquals(EnmityStyle.HOSTILE_DASH, EnmityStyle.dashFor(label), 1e-6f)
        }
    }

    @Test
    fun `非敌对标签走铜色实线`() {
        listOf("爱慕", "交游", "亲属", "同现", "救助", "保护").forEach { label ->
            assertFalse(label, EnmityStyle.isHostile(label))
            assertEquals(EnmityStyle.FRIENDLY_COLOR_ARGB, EnmityStyle.colorFor(label))
            assertNull(EnmityStyle.dashFor(label))
        }
    }

    @Test
    fun `线宽随权重增长并封顶`() {
        assertEquals(1f, EnmityStyle.strokeWidth(0), 1e-6f)
        assertEquals(1.15f, EnmityStyle.strokeWidth(1), 1e-6f)
        // 权重超 10 封顶
        assertEquals(EnmityStyle.strokeWidth(10), EnmityStyle.strokeWidth(99), 1e-6f)
    }
}
