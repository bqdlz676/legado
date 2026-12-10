package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [CandlelightRuntime] 运行时镜像单测（纯 JVM）。
 *
 * 覆盖：主题允许 × 手动开关映射、暗色 / 纯黑强制关闭、强度越界回落缺省、前后台标记、复位。
 */
class CandlelightRuntimeTest {

    @Before
    fun setUp() {
        CandlelightRuntime.reset()
    }

    @Test
    fun `纸白护眼跟随手动开关`() {
        CandlelightRuntime.sync(manualSwitch = true, themeAllows = true, intensityPercent = 60)
        assertTrue(CandlelightRuntime.effectiveEnabled)

        CandlelightRuntime.sync(manualSwitch = false, themeAllows = true, intensityPercent = 60)
        assertFalse(CandlelightRuntime.effectiveEnabled)
    }

    @Test
    fun `暗色纯黑无论开关如何都强制关闭`() {
        CandlelightRuntime.sync(manualSwitch = true, themeAllows = false, intensityPercent = 80)
        assertFalse(CandlelightRuntime.effectiveEnabled)

        CandlelightRuntime.sync(manualSwitch = false, themeAllows = false, intensityPercent = 80)
        assertFalse(CandlelightRuntime.effectiveEnabled)
    }

    @Test
    fun `强度档位越界回落缺省 60，区间内保留`() {
        CandlelightRuntime.sync(true, true, 0)
        assertEquals(0, CandlelightRuntime.intensityPercent)

        CandlelightRuntime.sync(true, true, 100)
        assertEquals(100, CandlelightRuntime.intensityPercent)

        CandlelightRuntime.sync(true, true, -10)
        assertEquals(CandlelightGradient.DEFAULT_INTENSITY_PERCENT, CandlelightRuntime.intensityPercent)

        CandlelightRuntime.sync(true, true, 200)
        assertEquals(CandlelightGradient.DEFAULT_INTENSITY_PERCENT, CandlelightRuntime.intensityPercent)
    }

    @Test
    fun `前后台标记随生命周期同步`() {
        CandlelightRuntime.onBackground()
        assertFalse(CandlelightRuntime.isForeground)

        CandlelightRuntime.onForeground()
        assertTrue(CandlelightRuntime.isForeground)
    }

    @Test
    fun `主题允许口径回读`() {
        CandlelightRuntime.sync(true, themeAllows = true, intensityPercent = 60)
        assertTrue(CandlelightRuntime.themeAllowsCandlelight)

        CandlelightRuntime.sync(true, themeAllows = false, intensityPercent = 60)
        assertFalse(CandlelightRuntime.themeAllowsCandlelight)
    }

    @Test
    fun `复位回到缺省口径`() {
        CandlelightRuntime.sync(true, false, 90)
        CandlelightRuntime.onBackground()
        CandlelightRuntime.reset()

        assertFalse(CandlelightRuntime.effectiveEnabled)
        assertTrue(CandlelightRuntime.themeAllowsCandlelight)
        assertEquals(CandlelightGradient.DEFAULT_INTENSITY_PERCENT, CandlelightRuntime.intensityPercent)
        assertTrue(CandlelightRuntime.isForeground)
    }
}
