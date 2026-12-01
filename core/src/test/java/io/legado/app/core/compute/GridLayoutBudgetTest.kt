package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [GridLayoutBudget] 栅格布局预算单测（纯 JVM）。
 *
 * 断言回源生产件 KDoc 口径：触控下限 48px 约束、负值兜底、单列兜底；数值按
 * `n ≤ (usable + gap) / (touch + gap)` 现场复算，每条标注改坏推演。
 */
class GridLayoutBudgetTest {

    @Test
    fun `正常路径按触控下限与间隙算列数行数与格尺寸`() {
        // 红点：列数公式改错（未扣间隙 / 未守触控下限），5 列 / 10 行 / 56×50 断言会红。
        val bounds = GridBounds(widthPx = 360f, heightPx = 640f, paddingPx = 16f)
        val plan = GridLayoutBudget.plan(bounds, gapPx = 12f, minTouchPx = 48f)
        assertEquals(5, plan.columns)   // floor((328+12)/(48+12)) = floor(340/60)
        assertEquals(10, plan.rows)     // floor((608+12)/(48+12)) = floor(620/60)
        assertEquals(56f, plan.cellWidthPx, 0.0001f)  // (328 - 4*12) / 5
        assertEquals(50f, plan.cellHeightPx, 0.0001f) // (608 - 9*12) / 10
    }

    @Test
    fun `多列方案每格宽高均不低于触控下限`() {
        // 反例必失败用例：若实现不顾触控下限硬塞列数，cell 尺寸跌破 48，本断言红。
        val bounds = GridBounds(widthPx = 360f, heightPx = 640f, paddingPx = 16f)
        val plan = GridLayoutBudget.plan(bounds, gapPx = 12f, minTouchPx = 48f)
        if (plan.columns > 1) assertEquals(true, plan.cellWidthPx >= 48f)
        if (plan.rows > 1) assertEquals(true, plan.cellHeightPx >= 48f)
    }

    @Test
    fun `边界一零宽容器兜底单列格宽为零`() {
        // 红点：零宽未兜底成负数列 / 负格宽，断言会红。
        val plan = GridLayoutBudget.plan(GridBounds(0f, 640f, 16f), gapPx = 12f)
        assertEquals(1, plan.columns)
        assertEquals(0f, plan.cellWidthPx, 0.0001f)
        assertEquals(10, plan.rows)
    }

    @Test
    fun `边界二内边距超过容器宽高可用空间为零`() {
        // 红点：padding 未 clamp 导致可用宽高为负、列数计算下溢，单列零格断言会红。
        val plan = GridLayoutBudget.plan(GridBounds(100f, 100f, 80f), gapPx = 12f)
        assertEquals(1, plan.columns)
        assertEquals(1, plan.rows)
        assertEquals(0f, plan.cellWidthPx, 0.0001f)
        assertEquals(0f, plan.cellHeightPx, 0.0001f)
    }

    @Test
    fun `边界三负间隙与非正触控下限按兜底口径处理`() {
        // 红点：负值未 clamp（间隙负号参与除法 / 触控下限取负），列数与格宽断言会红。
        val plan = GridLayoutBudget.plan(
            bounds = GridBounds(360f, 640f, 16f),
            gapPx = -8f,
            minTouchPx = 0f,
        )
        assertEquals(0f, plan.gapPx, 0.0001f)
        // 触控下限回退默认 48：无间隙时 cols = floor(328/48) = 6。
        assertEquals(6, plan.columns)
    }

    @Test
    fun `边界四容器装不下一个触控块时退化单列不硬凑列数`() {
        // 红点：装不下仍按公式算出 0 列或负列，兜底单列断言会红。
        val plan = GridLayoutBudget.plan(GridBounds(40f, 40f, 0f), gapPx = 0f, minTouchPx = 48f)
        assertEquals(1, plan.columns)
        assertEquals(1, plan.rows)
        assertEquals(40f, plan.cellWidthPx, 0.0001f)
    }
}
