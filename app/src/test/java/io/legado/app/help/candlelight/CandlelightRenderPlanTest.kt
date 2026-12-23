package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛光渲染计划内核单测（纯 JVM，零 Compose / Android）。
 *
 * 这组用例钉住「三参数 + 屏幕尺寸到底怎么变成屏幕上的数值」：
 *  - 关闭态与非法尺寸整体归零；
 *  - 两个 alpha 各自只随自己的强度轴走，互不串扰，峰值等于基线；
 *  - 半径按屏对角线 × 0.6，暖光 / 暗角共用；
 *  - 颗粒点数在主流尺寸与 2K 竖屏下都不超 12000，grain=0 不撒点；
 *  - 点数估算独立函数与 [CandlelightRenderPlan.of] 在同尺寸下结果一致。
 */
class CandlelightRenderPlanTest {

    /** 浮点断言容差：基线 alpha 本身就是两位小数，1e-4 足够区分档位又不放大舍入误差。 */
    private val eps = 1e-4f

    private fun plan(
        brightness: Float,
        warmth: Float,
        vignette: Float,
        grain: Float,
        width: Float = 1080f,
        height: Float = 2400f,
        density: Float = 3f,
    ): CandlelightRenderPlan = CandlelightRenderPlan.of(
        CandlelightParams.normalize(true, brightness, warmth, vignette, grain),
        width,
        height,
        density,
    )

    @Test
    fun `关闭态计划开关与全部数值归零`() {
        val p = CandlelightRenderPlan.disabled()
        assertEquals(false, p.enabled)
        assertEquals(0f, p.glowAlpha, eps)
        assertEquals(0f, p.vignetteAlpha, eps)
        assertEquals(0f, p.glowRadiusPx, eps)
        assertEquals(0f, p.vignetteRadiusPx, eps)
        assertEquals(0f, p.warmth, eps)
        assertEquals(0f, p.grain, eps)
        assertEquals(0, p.grainPoints)
        assertEquals(0f, p.grainStepPx, eps)
    }

    @Test
    fun `参数本身关闭时计划整体落 disabled`() {
        val p = CandlelightRenderPlan.of(CandlelightParams.disabled(), 1080f, 2400f)
        assertEquals(false, p.enabled)
        assertEquals(0f, p.glowAlpha, eps)
        assertEquals(0f, p.vignetteAlpha, eps)
        assertEquals(0, p.grainPoints)
        assertEquals(0f, p.grainStepPx, eps)
    }

    @Test
    fun `宽高为零负值或非有限都落 disabled`() {
        val illegalSizes = listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        illegalSizes.forEach { bad ->
            val byWidth = plan(0.5f, 0.5f, 0.5f, 0.25f, width = bad, height = 2400f)
            assertEquals(false, byWidth.enabled)
            val byHeight = plan(0.5f, 0.5f, 0.5f, 0.25f, width = 1080f, height = bad)
            assertEquals(false, byHeight.enabled)
        }
    }

    @Test
    fun `暖光 alpha 随亮度单调递增且亮度 1 时等于基线 0 10`() {
        val low = plan(0.25f, 0.5f, 0.5f, 0f)
        val mid = plan(0.6f, 0.5f, 0.5f, 0f)
        val high = plan(1f, 0.5f, 0.5f, 0f)

        assertTrue(low.glowAlpha < mid.glowAlpha)
        assertTrue(mid.glowAlpha < high.glowAlpha)
        // 基线 0.10 × 各档强度：0.25 → 0.025，1 → 0.10。
        assertEquals(0.025f, low.glowAlpha, eps)
        assertEquals(0.06f, mid.glowAlpha, eps)
        assertEquals(0.10f, high.glowAlpha, eps)
    }

    @Test
    fun `暗角 alpha 随暗角强度单调递增且满档等于基线 0 08`() {
        val low = plan(0.5f, 0.5f, 0.25f, 0f)
        val mid = plan(0.5f, 0.5f, 0.6f, 0f)
        val high = plan(0.5f, 0.5f, 1f, 0f)

        assertTrue(low.vignetteAlpha < mid.vignetteAlpha)
        assertTrue(mid.vignetteAlpha < high.vignetteAlpha)
        // 基线 0.08 × 各档强度：0.25 → 0.02，1 → 0.08。
        assertEquals(0.02f, low.vignetteAlpha, eps)
        assertEquals(0.048f, mid.vignetteAlpha, eps)
        assertEquals(0.08f, high.vignetteAlpha, eps)
    }

    @Test
    fun `暖度只透传自己不串扰两个 alpha`() {
        val brightness = 0.6f
        val vignette = 0.5f
        val cold = plan(brightness, 0.2f, vignette, 0f)
        val warm = plan(brightness, 0.9f, vignette, 0f)

        // 暖度改的是色温插值系数，不该影响暖光 / 暗角峰值透明度。
        assertEquals(cold.glowAlpha, warm.glowAlpha, eps)
        assertEquals(cold.vignetteAlpha, warm.vignetteAlpha, eps)
        assertEquals(0.2f, cold.warmth, eps)
        assertEquals(0.9f, warm.warmth, eps)
    }

    @Test
    fun `半径等于屏对角线乘 0 6 用 3-4-5 尺寸断言`() {
        // 宽 300 高 400，对角线 hypot(300,400) = 500，半径 = 500 × 0.6 = 300。
        val p = plan(0.6f, 0.5f, 0.5f, 0f, width = 300f, height = 400f)
        assertEquals(300f, p.glowRadiusPx, eps)
        assertEquals(300f, p.vignetteRadiusPx, eps)
    }

    @Test
    fun `1080 乘 2400 密度 3 颗粒点数不超 12000`() {
        val p = plan(0.6f, 0.5f, 0.5f, 1f)
        // 不能只验">0 且不超上限"（那样上限失效也会绿）：必须证明它**真的用到了预算附近**。
        assertTrue("点数应接近上限而不是退回裸值", p.grainPoints >= 11000)
        assertTrue(p.grainPoints <= CandlelightRenderPlan.GRAIN_MAX_POINTS)
        assertTrue(p.grainStepPx > 0f)
    }

    @Test
    fun `2K 竖屏 1440 乘 3200 颗粒点数也不超 12000`() {
        val p = plan(0.6f, 0.5f, 0.5f, 1f, width = 1440f, height = 3200f, density = 3f)
        // 不能只验">0 且不超上限"（那样上限失效也会绿）：必须证明它**真的用到了预算附近**。
        assertTrue("点数应接近上限而不是退回裸值", p.grainPoints >= 11000)
        assertTrue(p.grainPoints <= CandlelightRenderPlan.GRAIN_MAX_POINTS)
        assertTrue(p.grainStepPx > 0f)
    }

    @Test
    fun `颗粒强度为零时零点数且步长归零`() {
        val p = plan(0.6f, 0.5f, 0.5f, 0f)
        assertEquals(0, p.grainPoints)
        assertEquals(0f, p.grainStepPx, eps)
        // 不撒点不等于整层关闭：暖光 / 暗角仍在。
        assertTrue(p.enabled)
        assertTrue(p.glowAlpha > 0f)
    }

    @Test
    fun `点数估算独立函数与 of 在超大尺寸下保持一致`() {
        val width = 1440f
        val height = 3200f
        val density = 3f
        val initialGridPx = CandlelightRenderPlan.GRAIN_GRID_DP * density

        val byHelper = CandlelightRenderPlan.grainPointsFor(
            width,
            height,
            initialGridPx,
            CandlelightRenderPlan.GRAIN_PROBABILITY,
        )
        val byOf = plan(0.6f, 0.5f, 0.5f, 1f, width, height, density)

        assertEquals(byHelper, byOf.grainPoints)
    }

    @Test
    fun `密度非正或非有限时按缺省密度兜底`() {
        val normal = plan(0.6f, 0.5f, 0.5f, 1f, density = 3f)
        val zeroDensity = plan(0.6f, 0.5f, 0.5f, 1f, density = 0f)
        val nanDensity = plan(0.6f, 0.5f, 0.5f, 1f, density = Float.NaN)

        assertEquals(normal.grainPoints, zeroDensity.grainPoints)
        assertEquals(normal.grainStepPx, zeroDensity.grainStepPx, eps)
        assertEquals(normal.grainPoints, nanDensity.grainPoints)
    }

    @Test
    fun `暖度与颗粒强度原样透传不被计划改写`() {
        val p = plan(0.6f, 0.37f, 0.5f, 0.55f)
        assertEquals(0.37f, p.warmth, eps)
        assertEquals(0.55f, p.grain, eps)
    }

    @Test
    fun `基线 alpha 常数与 ink token 同值（改一处必改另一处）`() {
        // 这两条是双源的绊线：RenderPlan 是纯 JVM（读不到 Compose 的 InkTokens），
        // 所以数值被复制了一份。任何人改 RenderPlan 的基线，这里会红，逼他去核
        // InkTokens.CANDLELIGHT_ALPHA / CORNER_SHADE_ALPHA（值同样必须是 0.10 / 0.08）。
        assertEquals(0.10f, CandlelightRenderPlan.GLOW_ALPHA_BASE, 1e-6f)
        assertEquals(0.08f, CandlelightRenderPlan.VIGNETTE_ALPHA_BASE, 1e-6f)
        // 半径比例同理：InkTokens.CANDLELIGHT_RADIUS_RATIO 也是 0.6。
        assertEquals(0.6f, CandlelightRenderPlan.RADIUS_RATIO, 1e-6f)
    }

    @Test
    fun `宽屏横向吃不满时半径抬到可用宽度`() {
        // 手机竖屏：0.6 × 对角线(1080,2400)=1579.08 > 宽 1080 → 仍按 0.6 对角线，观感与既有 25 格表不变。
        val phone = plan(0.6f, 0.5f, 0.5f, 0f, width = 1080f, height = 2400f)
        assertEquals(1579.08f, phone.glowRadiusPx, 0.05f)
        // 平板横 2560×1600：0.6 × 3018.9 = 1811.3 < 宽 2560 → 暖光盖不到右缘，抬到 2560 铺满横向。
        val tablet = plan(0.6f, 0.5f, 0.5f, 0f, width = 2560f, height = 1600f)
        assertEquals(2560f, tablet.glowRadiusPx, eps)
        // 折叠内屏 1812×2176（近方形）：0.6 × 2832.6 = 1699.5 < 宽 1812 → 同样抬到 1812。
        val fold = plan(0.6f, 0.5f, 0.5f, 0f, width = 1812f, height = 2176f)
        assertEquals(1812f, fold.glowRadiusPx, eps)
        // 暖光与暗角共用同一条半径，抬升必须同时生效，否则两层光圈大小不一致会露馅。
        assertEquals(tablet.glowRadiusPx, tablet.vignetteRadiusPx, eps)
        assertEquals(fold.glowRadiusPx, fold.vignetteRadiusPx, eps)
    }
}
