package io.legado.app.core.timeline

import io.legado.app.core.timeline.label.LabelLayoutResult.Empty
import io.legado.app.core.timeline.label.LabelLayoutResult.Invalid
import io.legado.app.core.timeline.label.LabelLayoutResult.Success
import io.legado.app.core.timeline.label.LabelMetrics
import io.legado.app.core.timeline.label.LabelPlacer
import io.legado.app.core.timeline.label.LabelSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LabelPlacer] / [LabelMetrics] 标签避让纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空输入出空布局、单标签落位、字符宽估算（全角 1em / 拉丁 0.55em /
 * 空白 0.3em）、左右交错、越界钳边、超宽隐藏、重叠推移不相交、全方位失败降级隐藏并记原因、
 * 空 / 重复 id 非法、字号画布间距非法、锚点越界钳回、隐藏不计入摆放。浮点比较带容差。
 */
class LabelTest {

    /** 夹具快捷构造标签。 */
    private fun lab(id: String, x: Double, y: Double, text: String) = LabelSpec(id, x, y, text)

    @Test
    fun `空输入出空布局不崩溃`() {
        val result = LabelPlacer.place(emptyList(), 10.0, 300.0, 200.0, 2.0)
        assertEquals(true, result is Empty)
        assertTrue((result as Empty).reason.isNotBlank())
    }

    @Test
    fun `单标签摆放成功`() {
        val result = LabelPlacer.place(listOf(lab("a", 50.0, 50.0, "事件")), 10.0, 300.0, 200.0, 2.0)
        val success = result as Success
        assertEquals(1, success.placed.size)
        assertEquals(0, success.hidden.size)
    }

    @Test
    fun `字符宽估算全角一倍拉丁零点五五空白零点三`() {
        assertEquals(10.0, LabelMetrics.textWidth("汉", 10.0), 1e-9)
        assertEquals(5.5, LabelMetrics.textWidth("a", 10.0), 1e-9)
        assertEquals(3.0, LabelMetrics.textWidth(" ", 10.0), 1e-9)
        assertEquals(13.5, LabelMetrics.lineHeight(10.0), 1e-9)
    }

    @Test
    fun `相邻标签左右交错方位不同`() {
        val result = LabelPlacer.place(
            listOf(lab("a", 50.0, 50.0, "甲"), lab("b", 60.0, 50.0, "乙")),
            10.0, 400.0, 200.0, 2.0,
        )
        val placed = (result as Success).placed
        assertEquals(2, placed.size)
        assertTrue(placed[0].side != placed[1].side)
    }

    @Test
    fun `右边界越界标签钳回画布内`() {
        val result = LabelPlacer.place(
            listOf(lab("a", 380.0, 50.0, "甲乙丙丁")),
            10.0, 400.0, 200.0, 2.0,
        )
        val placed = (result as Success).placed[0]
        assertTrue(placed.x >= 0.0)
        assertTrue(placed.x + placed.width <= 400.0 + 1e-9)
    }

    @Test
    fun `标签宽于画布降级隐藏并记原因`() {
        val result = LabelPlacer.place(
            listOf(lab("a", 10.0, 10.0, "甲乙丙丁戊己庚辛")),
            10.0, 60.0, 200.0, 2.0,
        )
        val success = result as Success
        assertEquals(0, success.placed.size)
        assertEquals(1, success.hidden.size)
        assertTrue(success.hidden[0].reason.isNotBlank())
    }

    @Test
    fun `重叠标签推移后两两不相交`() {
        val result = LabelPlacer.place(
            listOf(
                lab("a", 50.0, 50.0, "甲"),
                lab("b", 50.0, 50.0, "乙"),
                lab("c", 50.0, 50.0, "丙"),
            ),
            10.0, 400.0, 300.0, 2.0,
        )
        val placed = (result as Success).placed
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                val p = placed[i]
                val q = placed[j]
                val overlapX = p.x < q.x + q.width && p.x + p.width > q.x
                val overlapY = p.y < q.y + q.height && p.y + p.height > q.y
                assertTrue(!(overlapX && overlapY))
            }
        }
    }

    @Test
    fun `画布内无可避让位置降级隐藏并记原因`() {
        // 画布宽高仅容一行一枚、间距 0：两侧与上下方位钳边后都回到同一矩形，第二枚避让失败。
        val result = LabelPlacer.place(
            listOf(lab("a", 5.0, 0.0, "甲"), lab("b", 5.0, 0.0, "乙")),
            10.0, 10.0, 13.5, 0.0,
        )
        val success = result as Success
        assertEquals(1, success.placed.size)
        assertEquals(1, success.hidden.size)
        assertTrue(success.hidden[0].reason.contains("无可避让"))
    }

    @Test
    fun `重复id判非法`() {
        val result = LabelPlacer.place(
            listOf(lab("a", 1.0, 1.0, "甲"), lab("a", 2.0, 2.0, "乙")),
            10.0, 300.0, 200.0, 2.0,
        )
        assertEquals(true, result is Invalid)
        assertTrue((result as Invalid).badIds.contains("a"))
    }

    @Test
    fun `空id判非法`() {
        val result = LabelPlacer.place(listOf(lab("", 1.0, 1.0, "甲")), 10.0, 300.0, 200.0, 2.0)
        assertEquals(true, result is Invalid)
    }

    @Test
    fun `字号画布间距非法分别判非法`() {
        assertEquals(true, LabelPlacer.place(listOf(lab("a", 1.0, 1.0, "甲")), 0.0, 300.0, 200.0, 2.0) is Invalid)
        assertEquals(true, LabelPlacer.place(listOf(lab("a", 1.0, 1.0, "甲")), 10.0, 0.0, 200.0, 2.0) is Invalid)
        assertEquals(true, LabelPlacer.place(listOf(lab("a", 1.0, 1.0, "甲")), 10.0, 300.0, 200.0, -1.0) is Invalid)
    }

    @Test
    fun `锚点越界标签钳回画布内`() {
        val result = LabelPlacer.place(
            listOf(lab("a", -50.0, -30.0, "甲")),
            10.0, 300.0, 200.0, 2.0,
        )
        val placed = (result as Success).placed[0]
        assertTrue(placed.x >= 0.0)
        assertTrue(placed.y >= 0.0)
        assertTrue(placed.x + placed.width <= 300.0 + 1e-9)
        assertTrue(placed.y + placed.height <= 200.0 + 1e-9)
    }
}
