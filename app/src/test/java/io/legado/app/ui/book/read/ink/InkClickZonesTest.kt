package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 九宫格分区与动作映射单测（离线 JVM）。
 */
class InkClickZonesTest {

    private companion object {
        const val W = 1000f
        const val H = 1600f
        const val INSET = 20f
    }

    @Test
    fun `上排三槽分区正确`() {
        assertEquals(ClickZone.TL, InkClickZones.classify(100f, 100f, W, H, INSET))
        assertEquals(ClickZone.TC, InkClickZones.classify(500f, 100f, W, H, INSET))
        assertEquals(ClickZone.TR, InkClickZones.classify(900f, 100f, W, H, INSET))
    }

    @Test
    fun `中排三槽分区正确`() {
        assertEquals(ClickZone.ML, InkClickZones.classify(100f, 800f, W, H, INSET))
        assertEquals(ClickZone.MC, InkClickZones.classify(500f, 800f, W, H, INSET))
        assertEquals(ClickZone.MR, InkClickZones.classify(900f, 800f, W, H, INSET))
    }

    @Test
    fun `下排三槽分区正确`() {
        assertEquals(ClickZone.BL, InkClickZones.classify(100f, 1500f, W, H, INSET))
        assertEquals(ClickZone.BC, InkClickZones.classify(500f, 1500f, W, H, INSET))
        assertEquals(ClickZone.BR, InkClickZones.classify(900f, 1500f, W, H, INSET))
    }

    @Test
    fun `左右内缩带内不命中任何槽位`() {
        assertNull(InkClickZones.classify(5f, 800f, W, H, INSET))
        assertNull(InkClickZones.classify(W - 5f, 800f, W, H, INSET))
    }

    @Test
    fun `退化尺寸与 NaN 回落 null 不崩`() {
        assertNull(InkClickZones.classify(10f, 10f, 0f, H, INSET))
        assertNull(InkClickZones.classify(Float.NaN, 10f, W, H, INSET))
    }

    @Test
    fun `默认映射九槽动作与旧 AppConfig 默认一致`() {
        val map = ClickActionMap.DEFAULT
        assertEquals(ClickAction.PREV_PAGE, map.actionFor(ClickZone.TL))
        assertEquals(ClickAction.MENU, map.actionFor(ClickZone.MC))
        assertEquals(ClickAction.NEXT_PAGE, map.actionFor(ClickZone.BR))
    }

    @Test
    fun `九宫全无菜单时兜底把中间槽恢复为菜单`() {
        val noneMenu = ClickActionMap(
            TL = ClickAction.NEXT_PAGE, TC = ClickAction.NEXT_PAGE, TR = ClickAction.NEXT_PAGE,
            ML = ClickAction.NEXT_PAGE, MC = ClickAction.NEXT_PAGE, MR = ClickAction.NEXT_PAGE,
            BL = ClickAction.NEXT_PAGE, BC = ClickAction.NEXT_PAGE, BR = ClickAction.NEXT_PAGE,
        )
        val fixed = ClickActionMap.restoreMenuSlot(noneMenu)
        assertEquals(ClickAction.MENU, fixed.actionFor(ClickZone.MC))
    }

    @Test
    fun `已有菜单槽位时兜底映射保持原样`() {
        val fixed = ClickActionMap.restoreMenuSlot(ClickActionMap.DEFAULT)
        assertEquals(ClickActionMap.DEFAULT, fixed)
    }
}
