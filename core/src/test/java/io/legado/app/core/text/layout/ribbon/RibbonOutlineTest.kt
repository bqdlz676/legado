package io.legado.app.core.text.layout.ribbon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绶带轮廓单测：斜切角与燕尾折点、超宽截到上限、塌陷出空点列。纯 JVM 夹具。
 */
class RibbonOutlineTest {

    private val spec = RibbonSpec.of(28f, 6f, 4f, 200f)

    // ④ 轮廓同时包含斜切角点（顶 / 底沿内退）与燕尾翼角、V 凹底。
    @Test
    fun `outline contains chamfer cuts and swallowtail points`() {
        val outline = RibbonOutlineFactory.outline(spec, 120f)
        assertFalse(outline.collapsed)
        assertFalse(outline.truncated)
        assertEquals(10, outline.points.size)

        // 斜切角点：顶沿左端内退到 x=6。
        assertTrue(outline.points.contains(RibbonPoint(6f, 0f)))
        assertTrue(outline.points.contains(RibbonPoint(6f, 28f)))
        // 燕尾：左上翼角 (0,0) 与左 V 凹底 (4,14)、右 V 凹底 (116,14)。
        assertTrue(outline.points.contains(RibbonPoint(0f, 0f)))
        assertTrue(outline.points.contains(RibbonPoint(4f, 14f)))
        assertTrue(outline.points.contains(RibbonPoint(116f, 14f)))
    }

    // ⑤ 文字宽超带长上限：宽度截到上限并标 truncated。
    @Test
    fun `text over max width is capped and flagged truncated`() {
        val outline = RibbonOutlineFactory.outline(spec, 300f)
        assertTrue(outline.truncated)
        assertEquals(200f, outline.lengthPx, 1e-6f)
    }

    // ⑥ 轮廓净长 ≤0：判 collapsed，点列为空。
    @Test
    fun `zero width outline is collapsed with empty points`() {
        val outline = RibbonOutlineFactory.outline(spec, 0f)
        assertTrue(outline.collapsed)
        assertTrue(outline.points.isEmpty())
    }

    // 竖排：点列坐标 x / y 转置，净长不变。
    @Test
    fun `vertical outline transposes coordinates`() {
        val plain = RibbonOutlineFactory.outline(spec, 120f)
        val vertical = RibbonOutlineFactory.outline(spec, 120f, vertical = true)
        assertEquals(plain.lengthPx, vertical.lengthPx, 1e-6f)
        assertEquals(plain.points.size, vertical.points.size)
        val p = plain.points[0]
        assertEquals(RibbonPoint(p.y, p.x), vertical.points[0])
    }
}
