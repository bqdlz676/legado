package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剧场退出按钮热区规格的纯 JVM 单测。
 *
 * 判据来源：`reports/沙盘推演-GOTY级规格-候选AB-20261218.md` §7「剧场退出：热区矩形边长
 * ≥ 48dp，测试覆盖窄屏 320dp 下仍可点」与 §6 第 9 条「剧场模式退出热区扩到 48dp 最小可点区」。
 *
 * 不挂 Compose 运行时：只守 [theaterExitHitBounds] 纯函数与 [THEATER_EXIT_TOUCH_DP] 常量；
 * 边界值由函数按 token 外间距算回，测试不写死猜的 dp 数字。
 */
class SandboxTheaterExitTest {

    private companion object {
        /** 规格要求的最小可点边长（dp）。 */
        const val MIN_TOUCH_DP: Int = 48

        /** 规格点名的窄屏宽度档（dp）。 */
        const val NARROW_WIDTH_DP: Float = 320f

        /** 窄屏典型高度（dp）：320dp 宽机型常见短边以上高度，用于竖向落屏断言。 */
        const val NARROW_HEIGHT_DP: Float = 480f
    }

    @Test
    fun `热区边长常量不小于 48 且两向一致`() {
        assertTrue(THEATER_EXIT_TOUCH_DP >= MIN_TOUCH_DP)

        val bounds = theaterExitHitBounds(NARROW_WIDTH_DP, NARROW_HEIGHT_DP)
        val width = bounds[2] - bounds[0]
        val height = bounds[3] - bounds[1]

        assertEquals(THEATER_EXIT_TOUCH_DP.toFloat(), width, 0.01f)
        assertEquals(THEATER_EXIT_TOUCH_DP.toFloat(), height, 0.01f)
        assertEquals(width, height, 0.01f)
    }

    @Test
    fun `窄屏 320dp 下热区完整落屏不被边裁掉`() {
        val bounds = theaterExitHitBounds(NARROW_WIDTH_DP, NARROW_HEIGHT_DP)
        val left = bounds[0]
        val top = bounds[1]
        val right = bounds[2]
        val bottom = bounds[3]

        // 左 / 下内缩边距：不得越过屏幕外边。
        assertTrue(left >= 0f)
        assertTrue(bottom <= NARROW_HEIGHT_DP)
        // 右 / 上：热区不被窄屏裁掉。
        assertTrue(right <= NARROW_WIDTH_DP)
        assertTrue(top >= 0f)

        val width = right - left
        val height = bottom - top
        assertTrue(width >= MIN_TOUCH_DP)
        assertTrue(height >= MIN_TOUCH_DP)
    }

    @Test
    fun `更矮的窄屏热区竖向仍不被底边裁切`() {
        // 320×360 极端矮屏：贴底 48dp 热区仍须完整可见，不被底边吃掉。
        val bounds = theaterExitHitBounds(320f, 360f)
        assertTrue(bounds[0] >= 0f)
        assertTrue(bounds[1] >= 0f)
        assertTrue(bounds[3] <= 360f)
        assertTrue(bounds[3] - bounds[1] >= MIN_TOUCH_DP)
    }
}
