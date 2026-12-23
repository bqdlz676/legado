package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 常驻底栏底部占位裁决纯函数单测（离线 JVM，不触 Android / Compose / 配置 / 状态）。
 *
 * 覆盖：
 *  - [InkChromeMetrics.chromeBottomReserveDp]：展开态 60dp、收起态 4dp、`barVisible=false`
 *    仍留收起态高度、负值夹零、NaN 与 ±Inf 兜底零；
 *  - [InkChromeMetrics.footerBottomWithBarDp]：配置 + 安全区 + 底栏预留叠加（而非取 max）、
 *    安全区大于配置时取安全区再叠加、配置大于安全区仍叠加、.5 边界向上取整、全零落零、
 *    负值 / 非有限值归一、超大预留不异常、纯函数幂等。
 *
 * 缺陷背景：ink 阅读壳常驻底栏是 60dp 不透明条（`InkTokens.kt:127`、`InkBottomBar.kt:66-70`），
 * 绘在页眉页脚浮层之上；页脚六槽贴屏底、仅由 `footerPadding.bottomDp`（默认 6dp）内缩，
 * 落在屏底 60dp 条带内被整条盖住。本批函数只裁决「页脚下边距该留多少」，不碰 Compose 布局。
 */
class InkChromeBottomReserveTest {

    // ---- 底栏预留高度：展开 / 收起 / 非法归一 ----

    @Test
    fun `展开态预留底栏 60dp 不透明条高度`() {
        assertEquals(60f, InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = 60f), 0f)
    }

    @Test
    fun `收起态预留 4dp 金线高度`() {
        assertEquals(4f, InkChromeMetrics.chromeBottomReserveDp(barVisible = false, barHeightDp = 60f, collapsedDp = 4f), 0f)
    }

    @Test
    fun `barVisible 关闭时仍留收起态 4dp 不被 60dp 展开高度覆盖`() {
        val reserve = InkChromeMetrics.chromeBottomReserveDp(barVisible = false, barHeightDp = 60f, collapsedDp = 4f)
        assertEquals(4f, reserve, 0f)
        assertNotEquals(60f, reserve, 0f)
    }

    @Test
    fun `展开态负高度夹到零`() {
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = -12f), 0f)
    }

    @Test
    fun `收起态负金线夹到零`() {
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = false, barHeightDp = 60f, collapsedDp = -3f), 0f)
    }

    @Test
    fun `NaN 与正负无穷 预留兜底为零`() {
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = Float.NaN), 0f)
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = Float.NEGATIVE_INFINITY), 0f)
        assertEquals(0f, InkChromeMetrics.chromeBottomReserveDp(barVisible = false, barHeightDp = 60f, collapsedDp = Float.NaN), 0f)
    }

    // ---- 页脚下边距：安全区 + 底栏预留叠加 ----

    @Test
    fun `配置 6dp 安全区 0 底栏 60dp 合计 66dp`() {
        // max(6, 0) + 60 = 66：页脚底边距抬到底栏条带之上，不再落进 60dp 内。
        assertEquals(66, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 0f, reserveDp = 60f))
    }

    @Test
    fun `配置 48dp 大于安全区 仍在其上叠加底栏 60dp`() {
        // max(48, 12) + 60 = 108：配置边距不吞底栏预留，二者轴向叠加。
        assertEquals(108, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 48, safeBottomDp = 12f, reserveDp = 60f))
    }

    @Test
    fun `安全区大于配置时取安全区 再叠加底栏预留`() {
        // max(6, 24.7) + 60 = 84.7 → 四舍五入 85。
        assertEquals(85, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 24.7f, reserveDp = 60f))
    }

    @Test
    fun `总和点五边界向上取整`() {
        // 0 + 60.5 = 60.5（60.5 二进制可精确表示），half-up 进位到 61，不向 60 舍。
        assertEquals(61, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 0, safeBottomDp = 0f, reserveDp = 60.5f))
    }

    @Test
    fun `全零输入结果为零`() {
        assertEquals(0, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 0, safeBottomDp = 0f, reserveDp = 0f))
    }

    @Test
    fun `全部负值夹零 不产负下边距`() {
        assertEquals(0, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = -8, safeBottomDp = -3f, reserveDp = -6f))
    }

    @Test
    fun `非有限安全区与预留按零处理`() {
        // NaN / ±Inf 不参与相加，兜底按 0；配置 6dp 原样保留。
        assertEquals(6, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = Float.NaN, reserveDp = Float.POSITIVE_INFINITY))
        assertEquals(6, InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = Float.NEGATIVE_INFINITY, reserveDp = Float.NaN))
    }

    @Test
    fun `预留大于视口一半不异常 原样叠加`() {
        // 5000dp 预留（极端 / 分屏异常值）只做数值裁决，不抛、不截断；6 + 5000 = 5006。
        val margin = InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 0f, reserveDp = 5000f)
        assertEquals(5006, margin)
        assertTrue(margin >= 0)
    }

    @Test
    fun `底栏与安全区叠加而非取大 安全区 24dp 结果为 84 不是 60`() {
        // 叠加口径：24 + 60 = 84；若误写成 max(24, 60) 会得 60，页脚重新落进底栏条带。
        val margin = InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 24f, reserveDp = 60f)
        assertEquals(84, margin)
        assertNotEquals(60, margin)
    }

    @Test
    fun `纯函数幂等 两次调用结果一致`() {
        val reserveFirst = InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = 60f)
        val reserveSecond = InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = 60f)
        assertEquals(reserveFirst, reserveSecond, 0f)

        val marginFirst = InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 12f, reserveDp = 60f)
        val marginSecond = InkChromeMetrics.footerBottomWithBarDp(configuredBottomDp = 6, safeBottomDp = 12f, reserveDp = 60f)
        assertEquals(marginFirst, marginSecond)
    }
}
