package io.legado.app.ui.main.splash

import io.legado.app.ui.splash.contract.SplashParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * X40 开场动画 · 固定时间线控制器单测（纯 JVM，无 Android / Compose 运行时依赖）。
 *
 * 口径：阶段边界 / 粒子预算 / 半径 / 远山浓度全部回读契约单源 [SplashParams]，不在本件另写
 * 毫秒数或粒数副本；时钟由 step 步长推进，坏帧（≤0 / NaN / 负值）不倒扣。
 */
class X40SplashControllerTest {

    private fun newController() = X40SplashController().apply {
        resize(VIEW_W, VIEW_H, DENSITY)
    }

    /** 按 50ms 一帧推进到指定毫秒；步长上限与控制器坏帧兜底一致。 */
    private fun advance(controller: X40SplashController, ms: Long) {
        val frames = (ms / 50L).coerceAtLeast(1L)
        repeat(frames.toInt()) { controller.step(50.0 / 1000.0) }
    }

    @Test
    fun `阶段按时间线落档：坠落 炸裂 悬停 回聚 金粉 远山 扫光 淡出`() {
        val c = newController()
        advance(c, 200L)
        assertEquals(X40SplashController.Stage.DROP, c.stage)
        advance(c, 300L) // 累计 500ms
        assertEquals(X40SplashController.Stage.BURST, c.stage)
        advance(c, 280L) // 累计 780ms
        assertEquals(X40SplashController.Stage.HOVER, c.stage)
        advance(c, 160L) // 累计 940ms
        assertEquals(X40SplashController.Stage.GATHER, c.stage)
        advance(c, 160L) // 累计 1100ms（[1000,1200) 金粉段）
        assertEquals(X40SplashController.Stage.GOLD, c.stage)
        advance(c, 200L) // 累计 1300ms（[1200,1400) 远山段）
        assertEquals(X40SplashController.Stage.HILL, c.stage)
        advance(c, 200L) // 累计 1500ms（[1400,1800) 扫光段）
        assertEquals(X40SplashController.Stage.SWEEP, c.stage)
        advance(c, 900L) // 累计 2400ms（≥2200 淡出段）
        assertEquals(X40SplashController.Stage.FADE, c.stage)
    }

    @Test
    fun `粒子预算：墨屑落在 40 至 50 粒，金粉落在 60 至 80 粒`() {
        val c = newController()
        advance(c, 500L)
        val burst = c.snapshot()
        assertEquals(SplashParams.INK_PARTICLES_DEFAULT, burst.ink.size)
        assertTrue(burst.ink.size in SplashParams.INK_PARTICLES_MIN..SplashParams.INK_PARTICLES_MAX)

        advance(c, 700L) // 累计 1200ms，金粉在场
        val gold = c.snapshot()
        assertEquals(SplashParams.GOLD_PARTICLES_DEFAULT, gold.gold.size)
        assertTrue(gold.gold.size in SplashParams.GOLD_PARTICLES_MIN..SplashParams.GOLD_PARTICLES_MAX)
    }

    @Test
    fun `墨屑飞散半径不超过 60dp 上限`() {
        val c = newController()
        advance(c, 500L)
        val snap = c.snapshot()
        val cx = VIEW_W / 2f
        val cy = VIEW_H / 2f
        val maxRadius = SplashParams.BURST_RADIUS_DP * DENSITY
        snap.ink.forEach { p ->
            assertTrue(
                "radius ${hypot(p.x - cx, p.y - cy)} ≤ $maxRadius",
                hypot(p.x - cx, p.y - cy) <= maxRadius + 1f,
            )
        }
    }

    @Test
    fun `快照度量全部归一在 0 至 1`() {
        val c = newController()
        advance(c, 1400L)
        val s = c.snapshot()
        listOf(
            s.luoAlpha, s.wenAlpha, s.glyphInk, s.hillAlpha,
            s.sweep, s.sloganAlpha, s.fade,
        ).forEach { m -> assertTrue("metric $m ∈ [0,1]", m in 0f..1f) }
    }

    @Test
    fun `远山浓度不超过契约上限 0 点 25`() {
        val c = newController()
        advance(c, 1400L)
        assertTrue(c.snapshot().hillAlpha <= SplashParams.HILL_MAX_ALPHA + 1e-6f)
    }

    @Test
    fun `固定种子同序列两控制器快照逐粒可复算`() {
        val a = newController()
        val b = newController()
        advance(a, 600L)
        advance(b, 600L)
        val sa = a.snapshot()
        val sb = b.snapshot()
        assertEquals(sa.ink.size, sb.ink.size)
        sa.ink.zip(sb.ink).forEach { (x, y) ->
            assertEquals(x.x, y.x, 1e-4f)
            assertEquals(x.y, y.y, 1e-4f)
            assertEquals(x.alpha, y.alpha, 1e-4f)
            assertEquals(x.kind, y.kind)
        }
    }

    @Test
    fun `坏帧步长不倒扣时钟：零步长 负步长 NaN 后 elapsed 不变`() {
        val c = newController()
        advance(c, 100L)
        val before = c.snapshot().elapsedMs
        c.step(0.0)
        c.step(-1.0)
        c.step(Double.NaN)
        assertEquals(before, c.snapshot().elapsedMs)
    }

    @Test
    fun `打断请求立即收口；时钟走完 2 点 8 秒强制收口`() {
        val c = newController()
        assertFalse(c.isDone)
        c.requestFinish()
        assertTrue(c.isDone)

        val idle = newController()
        advance(idle, SplashParams.TOTAL_MS.toLong())
        assertTrue(idle.isDone)
    }

    private companion object {
        const val VIEW_W: Int = 1080
        const val VIEW_H: Int = 1920
        const val DENSITY: Float = 2.75f
    }
}
