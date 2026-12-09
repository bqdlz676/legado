package io.legado.app.ui.skin.spec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装帧规格桥接缝单测（纯 JVM，无容器 / 时钟依赖）。
 *
 * 每条断言两类等价：
 *  - 桥确实被调：分桥探针在 invoke 后累加，重复调用再累加；
 *  - 展示值与 core 快照一致：展示行逐项对照 core Host 回读值（尺寸 / 比率 / 角度 / 间距 / 孔位）。
 */
class SpecBookBridgeTest {

    private fun row(entry: SpecEntry, label: String): String =
        entry.rows.first { it.label == label }.value

    private fun loadAll(): List<SpecEntry> =
        SpecBookBridge(defaultSpecBridges()).load()

    @Test
    fun `aggregate load calls every bridge once and keeps nine entries`() {
        val entries = loadAll()
        assertEquals(9, entries.size)
        entries.forEach { entry ->
            assertEquals("桥必须经 invoke 调到 core", 1, entry.probes)
            assertTrue("条目必须带 Host 类名", entry.hostName.isNotBlank())
            assertTrue("条目必须带规格参数行", entry.rows.isNotEmpty())
        }
    }

    @Test
    fun `meander blank bridge snapshot matches core`() {
        val bridge = MeanderBlankSpecBridge()
        val first = bridge.invoke()
        assertEquals(1, bridge.probes())
        bridge.invoke()
        assertEquals(2, bridge.probes())
        assertEquals("24", row(first, "边宽"))
        assertEquals("12", row(first, "单元边长"))
        assertEquals("2", row(first, "线宽"))
        assertEquals("有效", row(first, "校验"))
    }

    @Test
    fun `meander gap bridge snapshot matches core`() {
        val bridge = MeanderGapSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("6", row(entry, "单元间隙"))
        assertEquals("2", row(entry, "线宽"))
        assertEquals("6", row(entry, "建议间隙"))
        assertEquals("8", row(entry, "单格占宽"))
        assertEquals("否", row(entry, "笔画粘连"))
    }

    @Test
    fun `silver blank bridge snapshot matches core`() {
        val bridge = SilverBlankSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("120", row(entry, "版心宽"))
        assertEquals("10", row(entry, "线距"))
        assertEquals("4", row(entry, "转折点"))
        assertEquals("有效", row(entry, "校验"))
    }

    @Test
    fun `silver rule bridge snapshot matches core`() {
        val bridge = SilverRuleSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("118", row(entry, "版心宽"))
        assertEquals("10", row(entry, "线距"))
        assertEquals("11", row(entry, "可排线条"))
        assertEquals("18", row(entry, "余量"))
        assertEquals("9", row(entry, "首边距"))
        assertEquals("9", row(entry, "末边距"))
        assertEquals("9", row(entry, "较小边距"))
        assertEquals("否", row(entry, "需缩线距"))
    }

    @Test
    fun `bind gap bridge snapshot matches core`() {
        val bridge = BindgapSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("20", row(entry, "单帖厚"))
        assertEquals("400", row(entry, "张力"))
        assertEquals("12", row(entry, "帖间缝"))
        assertEquals("是", row(entry, "需加衬"))
        assertEquals("3", row(entry, "衬条数"))
        assertEquals("600", row(entry, "松弛千分比"))
    }

    @Test
    fun `bind stitch bridge snapshot matches core`() {
        val bridge = BindstitchSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("120", row(entry, "书脊高"))
        assertEquals("15", row(entry, "针距"))
        assertEquals("8", row(entry, "针孔数"))
        assertEquals("0", row(entry, "末孔余量"))
        assertEquals("否", row(entry, "需补一针"))
        assertEquals("105", row(entry, "末孔位"))
    }

    @Test
    fun `keystone bridge snapshot matches core`() {
        val bridge = KeystoneSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("5", row(entry, "拱顶石数"))
        assertEquals("0.80", row(entry, "嵌紧度"))
        assertEquals("0.68", row(entry, "合拢应力"))
        assertEquals("否", row(entry, "错位"))
    }

    @Test
    fun `polyspaston bridge snapshot matches core`() {
        val bridge = PolyspastonSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("4", row(entry, "承重绳数"))
        assertEquals("120 mm", row(entry, "轮径"))
        assertEquals("0.59", row(entry, "提升力"))
        assertEquals("否", row(entry, "卡死"))
    }

    @Test
    fun `bracket angle bridge snapshot matches core`() {
        val bridge = BracketAngleSpecBridge()
        val entry = bridge.invoke()
        assertEquals(1, bridge.probes())
        assertEquals("100", row(entry, "格板进深"))
        assertEquals("60", row(entry, "书高"))
        assertEquals("40°", row(entry, "倾角"))
        assertEquals("是", row(entry, "倾倒"))
        assertEquals("是", row(entry, "需前挡"))
    }

    @Test
    fun `every entry host name matches its registered core host`() {
        val entries = loadAll()
        val expected = setOf(
            "MeanderBlankHost",
            "MeanderGapHost",
            "SilverBlankHost",
            "SilverRuleHost",
            "BindgapHost",
            "BindstitchHost",
            "ShelfkeystoneHost",
            "ShelfpolyspastonHost",
            "AngleHost",
        )
        assertEquals(expected, entries.map { it.hostName }.toSet())
    }
}
