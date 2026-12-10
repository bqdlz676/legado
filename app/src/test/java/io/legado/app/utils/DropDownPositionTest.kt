package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 下拉菜单垂直定位的翻折契约守卫。
 *
 * 守的边界：下方放得下就向下贴锚点（留 gap 间距）；下方不足才翻到上方；上方可用空间要扣掉可见框顶边；
 * 恰在「弹层高 + gap == 下方空间」的临界上仍判向下，避免边界来回翻转。
 */
class DropDownPositionTest {

    @Test
    fun `menu stays below when it fits`() {
        assertEquals(
            12,
            resolveDropDownYOffset(200, 80, 300, 0, 2000, 12),
        )
    }

    @Test
    fun `menu flips above a bottom anchor`() {
        assertEquals(
            -392,
            resolveDropDownYOffset(1850, 80, 300, 0, 2000, 12),
        )
    }

    @Test
    fun `menu stays below when above has less room`() {
        assertEquals(
            12,
            resolveDropDownYOffset(50, 80, 1900, 0, 2000, 12),
        )
    }

    @Test
    fun `visible frame top is excluded from space above`() {
        assertEquals(
            8,
            resolveDropDownYOffset(140, 60, 500, 100, 900, 8),
        )
    }

    @Test
    fun `menu stays below when space below equals popup plus gap`() {
        // 恰好在边界上：popupHeight + gap == spaceBelow，仍判向下贴锚点。
        assertEquals(
            12,
            resolveDropDownYOffset(0, 80, 300, 0, 392, 12),
        )
    }
}
