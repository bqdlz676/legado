package io.legado.app.ui.map.hud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HUD 主控件预算单测（MAP-ENTER-01 四件上限 / MAP-HUD-01 分层预留槽位）。
 * 断言打在 [HudControlBudget] 纯 JVM 口径上，无 assume 跳过。
 */
class HudControlBudgetTest {

    @Test
    fun `default three controls fit four slot budget`() {
        assertTrue(HudControlBudget.fitsBudget(HudControlBudget.DEFAULT_REGISTERED))
        assertTrue(HudControlBudget.DEFAULT_REGISTERED.size <= HudControlBudget.MAX_MAIN_CONTROLS)
    }

    @Test
    fun `five controls exceed budget`() {
        val five = HudControlSlot.entries.toList()
        assertFalse(HudControlBudget.fitsBudget(five))
    }

    @Test
    fun `duplicate slots count as one`() {
        val duplicated = listOf(
            HudControlSlot.SCALE_BAR,
            HudControlSlot.SCALE_BAR,
            HudControlSlot.ZOOM_BAR,
            HudControlSlot.LAYER_TOGGLE,
        )
        assertTrue(HudControlBudget.fitsBudget(duplicated))
    }

    @Test
    fun `empty registration fits budget`() {
        assertTrue(HudControlBudget.fitsBudget(emptyList()))
    }

    @Test
    fun `legend and compass are reserved future slots`() {
        assertTrue(HudControlBudget.isReservedFuture(HudControlSlot.LEGEND))
        assertTrue(HudControlBudget.isReservedFuture(HudControlSlot.COMPASS))
        assertFalse(HudControlBudget.isReservedFuture(HudControlSlot.SCALE_BAR))
        assertFalse(HudControlBudget.isReservedFuture(HudControlSlot.ZOOM_BAR))
    }
}
