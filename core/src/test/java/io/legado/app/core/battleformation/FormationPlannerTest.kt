package io.legado.app.core.battleformation

import io.legado.app.core.battleformation.formation.FormationKind
import io.legado.app.core.battleformation.formation.FormationPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * formation 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：空阵兜底、间距归一与钳制、人数不足降级、三种形制格位数与几何、间距均分、形制解析。
 * 浮点比较容差 ε=1e-9（坐标为间距四则结果，误差只来自 Double 表示）。
 */
class FormationPlannerTest {

    private val eps = 1e-9

    @Test
    fun `兵力为零出空阵`() {
        val layout = FormationPlanner.plan(0, 1.0, FormationKind.SQUARE)
        assertTrue(layout.isEmpty())
        assertEquals(0, layout.slotCount())
        assertEquals("兵力为零", layout.reason)
        assertFalse(layout.degraded)
    }

    @Test
    fun `负兵力按零计`() {
        val layout = FormationPlanner.plan(-5, 1.0, FormationKind.SPEARHEAD)
        assertEquals(0, layout.soldiers)
        assertTrue(layout.isEmpty())
    }

    @Test
    fun `NaN 间距回退默认间距`() {
        val layout = FormationPlanner.plan(9, Double.NaN, FormationKind.SQUARE)
        assertEquals(FormationPlanner.DEFAULT_SPACING, layout.spacing, eps)
    }

    @Test
    fun `越上限间距钳到上限`() {
        val layout = FormationPlanner.plan(9, 99.0, FormationKind.SQUARE)
        assertEquals(FormationPlanner.MAX_SPACING, layout.spacing, eps)
    }

    @Test
    fun `非正间距回退默认`() {
        val layout = FormationPlanner.plan(9, -2.0, FormationKind.SQUARE)
        assertEquals(FormationPlanner.DEFAULT_SPACING, layout.spacing, eps)
    }

    @Test
    fun `方阵人数不足降级单列纵队`() {
        val layout = FormationPlanner.plan(2, 1.0, FormationKind.SQUARE)
        assertTrue(layout.degraded)
        assertEquals(1, layout.cols)
        assertEquals(2, layout.rows)
        assertEquals("人数不足降级为单列纵队", layout.reason)
    }

    @Test
    fun `方阵成阵格位数等于兵力`() {
        val layout = FormationPlanner.plan(9, 1.0, FormationKind.SQUARE)
        assertEquals(9, layout.slotCount())
        assertFalse(layout.degraded)
    }

    @Test
    fun `方阵九人排成三行三列`() {
        val layout = FormationPlanner.plan(9, 1.0, FormationKind.SQUARE)
        assertEquals(3, layout.cols)
        assertEquals(3, layout.rows)
    }

    @Test
    fun `雁行成阵格位数等于兵力`() {
        val layout = FormationPlanner.plan(8, 1.0, FormationKind.WILD_GOOSE)
        assertEquals(8, layout.slotCount())
        assertFalse(layout.degraded)
    }

    @Test
    fun `雁行奇数行横位错半间距`() {
        val layout = FormationPlanner.plan(8, 2.0, FormationKind.WILD_GOOSE)
        val secondRow = layout.slots.filter { it.row == 1 }
        assertTrue(secondRow.isNotEmpty())
        assertEquals(1.0, secondRow.first().x, eps) // 半间距偏移 = 2.0/2
    }

    @Test
    fun `锋矢成阵格位数等于兵力`() {
        val layout = FormationPlanner.plan(10, 1.0, FormationKind.SPEARHEAD)
        assertEquals(10, layout.slotCount())
        assertFalse(layout.degraded)
    }

    @Test
    fun `锋矢前锋居中 x 为零`() {
        val layout = FormationPlanner.plan(10, 1.0, FormationKind.SPEARHEAD)
        assertEquals(0.0, layout.slots.first().x, eps)
        assertEquals(0, layout.slots.first().row)
    }

    @Test
    fun `方阵同行相邻横距等于间距`() {
        val layout = FormationPlanner.plan(6, 1.5, FormationKind.SQUARE)
        val firstRow = layout.slots.filter { it.row == 0 }.sortedBy { it.col }
        assertEquals(1.5, firstRow[1].x - firstRow[0].x, eps)
    }

    @Test
    fun `相邻行纵距等于间距`() {
        val layout = FormationPlanner.plan(6, 1.5, FormationKind.SQUARE)
        val firstCol = layout.slots.filter { it.col == 0 }.sortedBy { it.row }
        assertEquals(1.5, firstCol[1].y - firstCol[0].y, eps)
    }

    @Test
    fun `降级纵队逐人纵排`() {
        val layout = FormationPlanner.plan(3, 2.0, FormationKind.SPEARHEAD)
        assertEquals(0.0, layout.slots[0].y, eps)
        assertEquals(2.0, layout.slots[1].y, eps)
        assertEquals(4.0, layout.slots[2].y, eps)
    }

    @Test
    fun `形制解析未知返回 null`() {
        assertNull(FormationKind.parse("鸳鸯阵"))
        assertEquals(FormationKind.SPEARHEAD, FormationKind.parse("锋矢"))
        assertEquals(FormationKind.WILD_GOOSE, FormationKind.parse("wild_goose"))
    }
}
