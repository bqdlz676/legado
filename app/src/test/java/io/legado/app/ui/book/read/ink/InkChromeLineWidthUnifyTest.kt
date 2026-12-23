package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W47 线宽口径收敛单测（离线 JVM，不触 Android / Compose / ReadBookConfig）。
 *
 * 背景：W40 审计发现 [InkChromeMetrics.lineWidthPx] 生产零引用，与生产在用的
 * [safeThicknessPx] 逻辑重复；W47 收敛为 [InkChromeMetrics.lineWidthPx] 委托
 * [safeThicknessPx]，两处公开签名冻结。本件覆盖：
 *  - 等价性：两函数对同一输入返回值相等（有限值 / 零 / 负 / NaN / ±Inf）；
 *  - ≥1px 下限：任何有限输入线宽都不小于 1px（hairline）；
 *  - 非法输入兜底：0 / 负厚度、0 / 负 density 兜底 1px；NaN 按生产口径透传；
 *  - density 五档（0.75 / 1.0 / 2.0 / 2.75 / 3.5）黄金值；
 *  - 对照表黄金值逐值断言（收敛前后生产口径不变）。
 *
 * 口径事实（与 [safeThicknessPx] 注释一致）：兜底域为厚度 ≤0 或 density ≤0；
 * NaN / ±Inf 不在该声明兜底域内，按浮点运算自然传递，不做夹取。
 */
class InkChromeLineWidthUnifyTest {

    private val densities = floatArrayOf(0.75f, 1.0f, 2.0f, 2.75f, 3.5f)

    // ---- 等价性：两函数同一输入返回值相等 ----

    @Test
    fun `五档 density 下 两函数对 1dp 返回相等`() {
        for (density in densities) {
            assertEquals(
                safeThicknessPx(1f, density),
                InkChromeMetrics.lineWidthPx(1f, density),
                0f,
            )
        }
    }

    @Test
    fun `小厚度 0_5dp 下 两函数各密度返回相等`() {
        for (density in densities) {
            assertEquals(
                safeThicknessPx(0.5f, density),
                InkChromeMetrics.lineWidthPx(0.5f, density),
                0f,
            )
        }
    }

    @Test
    fun `零厚度 两函数返回相等`() {
        assertEquals(
            safeThicknessPx(0f, 2f),
            InkChromeMetrics.lineWidthPx(0f, 2f),
            0f,
        )
    }

    @Test
    fun `负厚度 两函数返回相等`() {
        assertEquals(
            safeThicknessPx(-1f, 2f),
            InkChromeMetrics.lineWidthPx(-1f, 2f),
            0f,
        )
    }

    @Test
    fun `非法 density 两函数返回相等`() {
        assertEquals(
            safeThicknessPx(1f, 0f),
            InkChromeMetrics.lineWidthPx(1f, 0f),
            0f,
        )
        assertEquals(
            safeThicknessPx(1f, -1f),
            InkChromeMetrics.lineWidthPx(1f, -1f),
            0f,
        )
    }

    @Test
    fun `NaN 输入 两函数同为 NaN`() {
        val fromDivider = safeThicknessPx(Float.NaN, 1f)
        val fromMetrics = InkChromeMetrics.lineWidthPx(Float.NaN, 1f)
        assertTrue(fromDivider.isNaN())
        assertTrue(fromMetrics.isNaN())

        val densityNaN = safeThicknessPx(1f, Float.NaN)
        val densityNaNMetrics = InkChromeMetrics.lineWidthPx(1f, Float.NaN)
        assertTrue(densityNaN.isNaN())
        assertTrue(densityNaNMetrics.isNaN())
    }

    @Test
    fun `正负 Inf 极端输入 两函数返回相等`() {
        assertEquals(
            safeThicknessPx(Float.POSITIVE_INFINITY, 2f),
            InkChromeMetrics.lineWidthPx(Float.POSITIVE_INFINITY, 2f),
            0f,
        )
        assertEquals(
            safeThicknessPx(1f, Float.POSITIVE_INFINITY),
            InkChromeMetrics.lineWidthPx(1f, Float.POSITIVE_INFINITY),
            0f,
        )
        assertEquals(
            safeThicknessPx(Float.NEGATIVE_INFINITY, 2f),
            InkChromeMetrics.lineWidthPx(Float.NEGATIVE_INFINITY, 2f),
            0f,
        )
        assertEquals(
            safeThicknessPx(1f, Float.NEGATIVE_INFINITY),
            InkChromeMetrics.lineWidthPx(1f, Float.NEGATIVE_INFINITY),
            0f,
        )
    }

    // ---- ≥1px 下限 ----

    @Test
    fun `有限输入线宽 不低于 1px`() {
        for (thickness in floatArrayOf(0.25f, 0.5f, 1f, 1.5f, 2f)) {
            for (density in densities) {
                assertTrue(InkChromeMetrics.lineWidthPx(thickness, density) >= 1f)
            }
        }
    }

    @Test
    fun `乘积小于 1 时 夹到 1px hairline`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 0.75f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(0.5f, 0.75f), 0f)
    }

    // ---- 非法输入兜底 ----

    @Test
    fun `零厚度兜底 1px`() {
        assertEquals(1f, safeThicknessPx(0f, 2f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(0f, 2f), 0f)
    }

    @Test
    fun `负厚度兜底 1px`() {
        assertEquals(1f, safeThicknessPx(-1f, 2f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(-2f, 1f), 0f)
    }

    @Test
    fun `零 density 兜底 1px`() {
        assertEquals(1f, safeThicknessPx(1f, 0f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 0f), 0f)
    }

    @Test
    fun `负 density 兜底 1px`() {
        assertEquals(1f, safeThicknessPx(1f, -1f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, -2f), 0f)
    }

    @Test
    fun `NaN 厚度按生产口径透传为 NaN`() {
        assertTrue(InkChromeMetrics.lineWidthPx(Float.NaN, 1f).isNaN())
    }

    @Test
    fun `NaN density 按生产口径透传为 NaN`() {
        assertTrue(InkChromeMetrics.lineWidthPx(1f, Float.NaN).isNaN())
    }

    @Test
    fun `正 Inf 厚度与正 Inf density 结果为正 Inf`() {
        assertTrue(InkChromeMetrics.lineWidthPx(Float.POSITIVE_INFINITY, 2f).isInfinite())
        assertTrue(InkChromeMetrics.lineWidthPx(1f, Float.POSITIVE_INFINITY).isInfinite())
    }

    @Test
    fun `负 Inf 厚度兜底 1px`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(Float.NEGATIVE_INFINITY, 2f), 0f)
    }

    @Test
    fun `负 Inf density 兜底 1px`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, Float.NEGATIVE_INFINITY), 0f)
    }

    // ---- 五档 density + 对照表黄金值（生产口径，收敛前后逐值不变） ----

    @Test
    fun `五档 density 1dp 黄金值`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 0.75f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 1.0f), 0f)
        assertEquals(2f, InkChromeMetrics.lineWidthPx(1f, 2.0f), 0f)
        assertEquals(2.75f, InkChromeMetrics.lineWidthPx(1f, 2.75f), 0f)
        assertEquals(3.5f, InkChromeMetrics.lineWidthPx(1f, 3.5f), 0f)
    }

    @Test
    fun `对照表黄金值 小厚度与放大组合`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(0.5f, 2.0f), 0f)
        assertEquals(1.375f, InkChromeMetrics.lineWidthPx(0.5f, 2.75f), 0f)
        assertEquals(1.5f, InkChromeMetrics.lineWidthPx(1.5f, 1.0f), 0f)
        assertEquals(3f, InkChromeMetrics.lineWidthPx(1.5f, 2.0f), 0f)
        assertEquals(1.5f, InkChromeMetrics.lineWidthPx(2.0f, 0.75f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(0.5f, 0.75f), 0f)
    }

    @Test
    fun `高密度 1dp 不被压成固定 1px`() {
        assertEquals(3f, InkChromeMetrics.lineWidthPx(1f, 3f), 0f)
        assertEquals(3f, safeThicknessPx(1f, 3f), 0f)
    }
}
