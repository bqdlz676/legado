package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月令全谱表单测（纯 JVM）。覆盖 T4（443–449）、冲突 4（133–138）；正例 / 边界 / 非法三类齐。
 */
class YuelingTest {

    @Test
    fun `月令-十二行齐全`() {
        assertEquals(12, Yueling.YUELING_TABLE.size)
    }

    @Test
    fun `月令-月次孟春至季冬`() {
        assertEquals(
            listOf("孟春", "仲春", "季春", "孟夏", "仲夏", "季夏", "孟秋", "仲秋", "季秋", "孟冬", "仲冬", "季冬"),
            Yueling.YUELING_TABLE.map { it.monthName },
        )
    }

    @Test
    fun `出处-每行sourceRef非空且挂礼记行号`() {
        Yueling.YUELING_TABLE.forEach {
            assertTrue(it.sourceRef.isNotEmpty())
            assertTrue(it.sourceRef.contains("礼记.txt:"))
        }
    }

    @Test
    fun `文献宿-每行原文逐字含日在某宿`() {
        Yueling.YUELING_TABLE.forEach {
            assertTrue(it.documentaryXiu.startsWith("日在"))
            assertTrue(it.documentaryXiu.contains("昏"))
            assertTrue(it.documentaryXiu.contains("旦"))
        }
    }

    @Test
    fun `孟春-帝神律数味臭祀照录`() {
        val mc = Yueling.monthOf("孟春")!!
        assertEquals("大皞", mc.emperor)
        assertEquals("句芒", mc.spirit)
        assertEquals("大蔟", mc.soundLü)
        assertEquals("八", mc.number)
        assertEquals("酸", mc.taste)
        assertEquals("膻", mc.odor)
        assertTrue(mc.sacrifice.contains("户"))
    }

    @Test
    fun `季夏-当令五行归土`() {
        val jx = Yueling.monthOf("季夏")!!
        assertEquals("火", jx.element)
        assertEquals("土", jx.dominantElement)
    }

    @Test
    fun `孟秋-帝少皞神蓐收`() {
        val mq = Yueling.monthOf("孟秋")!!
        assertEquals("少皞", mq.emperor)
        assertEquals("蓐收", mq.spirit)
        assertEquals("金", mq.element)
    }

    @Test
    fun `孟冬-帝颛顼神玄冥`() {
        val md = Yueling.monthOf("孟冬")!!
        assertEquals("颛顼", md.emperor)
        assertEquals("玄冥", md.spirit)
        assertEquals("水", md.element)
    }

    @Test
    fun `物候-一期每行仅初候一条`() {
        Yueling.YUELING_TABLE.forEach { assertEquals(1, it.hou.size) }
    }

    @Test
    fun `今测宿-一期距度不足全置null待核`() {
        assertTrue(Yueling.YUELING_TABLE.all { it.todayXiu == null })
    }

    @Test
    fun `查表-月次命中孟春`() {
        assertEquals("孟春", Yueling.monthOf("孟春")!!.monthName)
    }

    @Test
    fun `查表-起首节气反查月令`() {
        assertEquals("立春", Yueling.bySolarTerm("立春")!!.solarTermStart)
        // 立冬起首节气反查命中孟冬行：monthName 为月令名「孟冬」，起首节气字段才是「立冬」。
        assertEquals("孟冬", Yueling.bySolarTerm("立冬")!!.monthName)
        assertEquals("立冬", Yueling.bySolarTerm("立冬")!!.solarTermStart)
    }

    @Test
    fun `非法-未知月名返回null`() {
        assertNull(Yueling.monthOf("十三月"))
    }

    @Test
    fun `非法-未知节气反查返回null`() {
        assertNull(Yueling.bySolarTerm("小暑后"))
    }

    @Test
    fun `全谱-服色谷食行令非空`() {
        Yueling.YUELING_TABLE.forEach {
            assertTrue(it.attireColor.isNotEmpty())
            assertTrue(it.grain.isNotEmpty())
            assertTrue(it.edict.isNotEmpty())
        }
    }

    @Test
    fun `幂等-两次取同月令条目相等`() {
        assertEquals(Yueling.monthOf("仲秋"), Yueling.monthOf("仲秋"))
    }
}
