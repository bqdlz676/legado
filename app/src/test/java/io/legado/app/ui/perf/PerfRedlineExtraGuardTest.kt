package io.legado.app.ui.perf

import io.legado.app.core.perf.PerfRedlineExtra
import io.legado.app.ui2.perf.PerformanceRedlineTokens
import io.legado.app.ui.map.sandbox.SandboxConfig
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.splash.contract.SplashParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GUARDPERF D 组剩余红线 · 常量等值守卫（纯 JVM，JUnit4，离线，无 Robolectric / 真机探针）。
 *
 * 为什么要有这组测试：PerfRedlineExtra 里的每个数都是规格切片写死的红线。常量一旦被人
 * 悄悄改动（粒子数、帧率、预算毫秒、内存字节），本测试直接钉死等值，红了就是实现层单方面
 * 放宽了红线。已在基线收口的沙盘 / 启动分组 / 地球仪锚点二次钉死，不替代既有行为断言。
 *
 * 注意：本测试不测真实帧率 / 耗时 / 内存读数，只断言编译期常量等值；真机探针仍是兜底。
 * 本机未执行单测（禁本地编译），通过与否以云端 CI 为准。
 */
class PerfRedlineExtraGuardTest {

    // ── 基线锚点 PerformanceRedlineTokens：切片-03:323 启动页 60 粒 / 55fps ──

    @Test
    fun splashParticleCountIs60() {
        assertEquals(60, PerformanceRedlineTokens.SPLASH_PARTICLE_CAP)
    }

    @Test
    fun splashTargetFpsIs55() {
        assertEquals(55, PerformanceRedlineTokens.SPLASH_TARGET_FPS)
    }

    // ── 基线锚点 / 新立：切片-03:324 阅读背景 40 粒 / 60fps ──────────────

    @Test
    fun readingBgParticleCountIs40() {
        assertEquals(40, PerformanceRedlineTokens.READING_BG_PARTICLE_CAP)
    }

    @Test
    fun readingBgTargetFpsIs60() {
        assertEquals(60, PerfRedlineExtra.READING_BG_TARGET_FPS)
    }

    // ── 基线锚点 PerformanceRedlineTokens：切片-03:325 地形 200 粒 / 45fps ──

    @Test
    fun terrainParticleCountIs200() {
        assertEquals(200, PerformanceRedlineTokens.TERRAIN_PARTICLE_CAP)
    }

    @Test
    fun terrainTargetFpsIs45() {
        assertEquals(45, PerformanceRedlineTokens.TERRAIN_TARGET_FPS)
    }

    // ── 基线锚点 PerformanceRedlineTokens：切片-01:86 启动页总量 ≤140 ────

    @Test
    fun splashTotalParticleLimitIs140() {
        assertEquals(140, PerformanceRedlineTokens.SPLASH_TOTAL_PARTICLE_CAP)
    }

    // ── 切片-08:31 atlas 合并前 22 张 ─────────────────────────────────────

    @Test
    fun atlasSourceTextureCountIs22() {
        assertEquals(22, PerfRedlineExtra.ATLAS_SOURCE_TEXTURE_COUNT)
    }

    // ── 切片-04:27 地图页进入 ≤2s ──────────────────────────────────────

    @Test
    fun mapPageEnterBudgetMsIs2000() {
        assertEquals(2000L, PerfRedlineExtra.MAP_PAGE_ENTER_BUDGET_MS)
    }

    // ── 切片-08:82 WebView 首开 ≤800ms ──────────────────────────────────

    @Test
    fun webViewFirstOpenBudgetMsIs800() {
        assertEquals(800L, PerfRedlineExtra.WEBVIEW_FIRST_OPEN_BUDGET_MS)
    }

    // ── 切片-08:19-23 词典分项预算 ───────────────────────────────────────

    @Test
    fun dictZhCiLimitBytesIs3Mb() {
        assertEquals(3L * 1024L * 1024L, PerfRedlineExtra.DICT_ZH_CI_LIMIT_BYTES)
    }

    @Test
    fun dictZhCiFirstQueryBudgetMsIs50() {
        assertEquals(50L, PerfRedlineExtra.DICT_ZH_CI_FIRST_QUERY_BUDGET_MS)
    }

    @Test
    fun dictAllusionScanBudgetMsIs80() {
        assertEquals(80L, PerfRedlineExtra.DICT_ALLUSION_SCAN_BUDGET_MS)
    }

    @Test
    fun dictPersonLimitBytesIs2Mb() {
        assertEquals(2L * 1024L * 1024L, PerfRedlineExtra.DICT_PERSON_LIMIT_BYTES)
    }

    @Test
    fun dictPersonTermsMatchBudgetMsIs5() {
        assertEquals(5L, PerfRedlineExtra.DICT_PERSON_TERMS_MATCH_BUDGET_MS)
    }

    // ── 基线已存在锚点 · 二次钉死（D7 / D13，不重复立常量）────────────────

    @Test
    fun sandboxCapacityAnchorsUnchanged() {
        assertEquals(20, SandboxConfig.MAX_DRAW_CALLS)
        assertEquals(12, SandboxConfig.MAX_POWER_SECTORS)
        assertEquals(8, SandboxConfig.MAX_CAPITAL_PILLARS)
        assertEquals(96, SandboxConfig.MAX_PILLAR_PARTICLES)
        assertEquals(8, SandboxConfig.MAX_RIVERS)
        assertEquals(1, SandboxConfig.LABEL_ATLAS_COUNT)
    }

    @Test
    fun splashGroupParticleAnchorsUnchanged() {
        assertEquals(50, SplashParams.INK_PARTICLES_MAX)
        assertEquals(80, SplashParams.GOLD_PARTICLES_MAX)
    }

    @Test
    fun globeFirstLoadAnchorUnchanged() {
        assertEquals(800, GlobeConfig.FIRST_LOAD_MS)
    }

    // ── 元断言：守卫方法数不少于新立红线条数，防删空 / 空壳化 ────────────────

    @Test
    fun guardMethodCountCoversNewRedlines() {
        val testMethods = javaClass.methods.filter {
            it.isAnnotationPresent(Test::class.java)
        }
        assertTrue("守卫方法数被删空: ${testMethods.size}", testMethods.size >= 15)
    }
}
