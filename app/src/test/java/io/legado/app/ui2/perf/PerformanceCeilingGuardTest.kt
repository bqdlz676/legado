package io.legado.app.ui2.perf

import io.legado.app.core.bubble.BubbleTimeBudget
import io.legado.app.core.compute.LayoutPipelineDirector
import io.legado.app.core.data.memory.MemoryGate
import io.legado.app.core.render.RenderBudgetContract
import io.legado.app.help.webView.WebViewPool
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.font.FontRole
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.mesh.LodLevel
import io.legado.app.ui.map.sandbox.SandboxConfig
import io.legado.app.ui.main.chrono.ChronoTokens
import io.legado.app.ui.perf.MemoryProbe
import io.legado.app.ui.splash.contract.SplashParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 性能硬上限防回归守卫（纯 JVM 单测，离线；不触 Android / Compose / 真机探针）。
 *
 * 〔本件干什么〕把规格切片里已经落成实现常量的性能红线逐条钉死：实现常量 == 规格值，
 * 谁改宽 / 改窄 / 删常量都会红。每条用例注释回源到「切片:行号」，改口径先改规格再改实现。
 *
 * 〔本件不干什么〕
 *  - 不做性能基准：不测真实 fps / 真实内存 / 真实冷启耗时（那些归 CI bench 与真机探针）；
 *  - 不守卫「缺实现」与「散落字面量」红线：这些只登记在交付报告，不在本件造常量；
 *  - 不改产品代码的值：本件只读常量，不写回生产实现。
 *
 * 〔口径冲突留痕〕切片-08 L81「3D draw call ≤5」与切片-19 L71「≤15」并存，实现收口在
 *  GlobeConfig.MAX_DRAW_CALLS=15（对齐切片-19）；≤5 一条记为偏差，不在本件断言。
 */
class PerformanceCeilingGuardTest {

    // ───────────────────── 一、帧预算（16ms/帧）─────────────────────

    @Test
    fun `翻页帧预算 16ms 对齐切片08 9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；LayoutPipelineDirector.kt:55。
        assertEquals(16L, LayoutPipelineDirector.PAGE_REFRESH_BUDGET_MS)
    }

    @Test
    fun `阅读页帧预算 16ms 对齐切片08 9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；InkTokens.kt:273。
        assertEquals(16.0, InkTokens.FRAME_BUDGET_MS, 0.0)
    }

    @Test
    fun `金环帧预算 16ms 对齐切片08 9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；ChronoTokens.kt:85。
        assertEquals(16f, ChronoTokens.FRAME_BUDGET_MS, 0.0f)
    }

    // ───────────────────── 二、内存红线与缓存上限 ─────────────────────

    @Test
    fun `内存红线 180MB PSS 对齐总规格 4 1`() {
        // 总规格 §4.1：「双引擎峰值 ≤180MB 硬红线」；MemoryGate.kt。旧 100/120MB 三档已作废。
        assertEquals(180.0, MemoryGate.PASS_LIMIT_MB, 0.0)
    }

    // 〔口径交接〕InkTokens.MEMORY_PEAK_PASS_MB / MEMORY_PEAK_WARN_MB 仍在阅读域旧三档
    // 100/120MB，属 ui/book/read/ink 域，不在本槽文件域；阅读域槽收口 InkTokens 后，本对断言
    // 需同步改为 180MB PSS 单档。此处保留对未改源的等值断言，避免编译期悬空引用。

    @Test
    fun `内存过档线 InkTokens 旧三档留痕`() {
        // 交接留痕：InkTokens.kt:285；阅读域收口后删除本对断言。
        assertEquals(100.0, InkTokens.MEMORY_PEAK_PASS_MB, 0.0)
    }

    @Test
    fun `内存打回线 InkTokens 旧三档留痕`() {
        // 交接留痕：InkTokens.kt:285；阅读域收口后删除本对断言。
        assertEquals(120.0, InkTokens.MEMORY_PEAK_WARN_MB, 0.0)
    }

    @Test
    fun `进程峰值 180MB PSS 对齐总规格 4 1`() {
        // 总规格 §4.1：峰值 PSS ≤180MB；MemoryProbe.kt。
        assertEquals(180, MemoryProbe.PROCESS_PEAK_LIMIT_MB)
    }

    @Test
    fun `阅读缓存峰值 60MB 对齐切片08 62`() {
        // 切片-08 L62：「只保留前后各 3 章排版缓存，其余释放，峰值 ≤60MB」；MemoryProbe.kt:24。
        assertEquals(60, MemoryProbe.READING_CACHE_LIMIT_MB)
    }

    @Test
    fun `内置资源 25MB 对齐总规格 4 1`() {
        // 总规格 §4.1：「内置 APK ≤25MB」；MemoryProbe.kt。
        assertEquals(25, MemoryProbe.BUILTIN_ASSETS_LIMIT_MB)
    }

    // ───────────────────── 三、章节缓存半径与预取 ─────────────────────

    @Test
    fun `章节缓存半径 3 章 Director 对齐切片08 62`() {
        // 切片-08 L62：「前后各 3 章」；LayoutPipelineDirector.kt:61。
        assertEquals(3, LayoutPipelineDirector.CACHE_NEIGHBOR_CHAPTERS)
    }

    @Test
    fun `章节缓存半径 3 章 InkTokens 对齐切片08 62`() {
        // 切片-08 L62：「前后各 3 章」；InkTokens.kt:291。
        assertEquals(3, InkTokens.CHAPTER_CACHE_RADIUS)
    }

    @Test
    fun `预取邻居章 1 对齐切片08 12`() {
        // 切片-08 L12：「预载前后各一章的排版缓存」；LayoutPipelineDirector.kt:58。
        assertEquals(1, LayoutPipelineDirector.PREFETCH_NEIGHBOR_CHAPTERS)
    }

    @Test
    fun `重排加速 ×3 对齐切片08 11`() {
        // 切片-08 L11：「重排速度 ×3」；LayoutPipelineDirector.kt:65。
        assertEquals(3, LayoutPipelineDirector.REFLOW_SPEEDUP_FACTOR)
    }

    // ───────────────────── 四、帧率与粒子 ─────────────────────

    @Test
    fun `金环粒子 80 对齐切片03 326`() {
        // 切片-03 L326：「纪年金环 环形粒子 + 流动数字粒子 上限 80」；ChronoTokens.kt:82。
        assertEquals(80, ChronoTokens.PARTICLE_CAP)
    }

    @Test
    fun `金环帧率底线 55 对齐切片03 326`() {
        // 切片-03 L326：纪年金环帧率底线 55fps；ChronoTokens.kt:83。
        assertEquals(55, ChronoTokens.FPS_FLOOR)
    }

    @Test
    fun `手机端目标帧率 55 对齐切片19 72`() {
        // 切片-19 L72：地球仪 frame 55fps；GlobeConfig.kt:125。
        assertEquals(55, GlobeConfig.TARGET_FPS_MOBILE)
    }

    @Test
    fun `默认目标帧率 60 对齐切片08 10`() {
        // 切片-08 L10：「滚动 60fps 不抖动」；RenderBudgetContract.kt:111。
        assertEquals(60, RenderBudgetContract.Contract.DEFAULT_TARGET_FPS)
    }

    @Test
    fun `降级粒子减半 0点50 对齐切片08 34`() {
        // 切片-08 L34：低端机「粒子减半」；RenderBudgetContract.kt:135。
        assertEquals(0.50, RenderBudgetContract.Contract.L2_PARTICLE_RATIO, 0.0)
    }

    // ───────────────────── 五、气泡响应延迟 ─────────────────────

    @Test
    fun `气泡冷启 300ms 对齐切片02 21`() {
        // 切片-02 L21：「冷启动后第一次点字，气泡 ≤300ms（含加载）」；BubbleContent.kt:37。
        assertEquals(300, BubbleTimeBudget.COLD_START_MS)
    }

    @Test
    fun `气泡热路径 80ms 对齐切片02 21`() {
        // 切片-02 L21：「之后 ≤80ms」；BubbleContent.kt:40。
        assertEquals(80, BubbleTimeBudget.WARM_PATH_MS)
    }

    @Test
    fun `气泡热路径 80ms InkTokens 对齐切片02 21`() {
        // 切片-02 L21：热路径 ≤80ms；InkTokens.kt:276。
        assertEquals(80.0, InkTokens.BUBBLE_HOT_BUDGET_MS, 0.0)
    }

    // ───────────────────── 六、WebView 池 ─────────────────────

    @Test
    fun `WebView 池上限 3 对齐切片08 43`() {
        // 切片-08 L43：「池大小上限 3，超出才 new」；切片-21 L36：池 max3；WebViewPool.kt:40。
        assertEquals(3, WebViewPool.CACHED_WEB_VIEW_MAX_NUM)
    }

    // ───────────────────── 七、字体子集 ─────────────────────

    @Test
    fun `字体子集 200KB InkTokens 对齐切片08 52`() {
        // 切片-08 L52：「首屏 2500 字 ≤200KB」；InkTokens.kt:288。
        assertEquals(200.0, InkTokens.FONT_SUBSET_MAX_KB, 0.0)
    }

    @Test
    fun `字体子集 200KB FontRole 对齐切片14 7`() {
        // 切片-14 L7：「正文常用 2500 字首屏子集 ≤200KB」；FontRole.kt:138。
        assertEquals(200L * 1024, FontRole.BODY_SUBSET_BUDGET_BYTES)
    }

    @Test
    fun `子集常用字 2500 对齐切片14 7`() {
        // 切片-14 L7：正文常用 2500 字；FontRole.kt:141。
        assertEquals(2500, FontRole.BODY_SUBSET_COMMON_CHARS)
    }

    // ───────────────────── 八、地球仪几何与 draw call ─────────────────────

    @Test
    fun `云层段数 64 对齐切片19 68`() {
        // 切片-19 L68：云层壳段数 64×64；GlobeConfig.kt:57。
        assertEquals(64, GlobeConfig.CLOUD_SEGMENTS)
    }

    @Test
    fun `远距球面 128×128 对齐切片19 66`() {
        // 切片-19 L66：球面段数（远距）128×128；LodLevel.kt:20 LOD0。
        assertEquals(128, LodLevel.LOD0.segments)
        assertEquals(128, LodLevel.LOD0.rings)
    }

    @Test
    fun `地球仪 draw call 上限 15 对齐切片19 71`() {
        // 切片-19 L71：draw call ≤15；GlobeConfig.kt:132。
        // 注：切片-08 L81「≤5」另记偏差，不与本线混算。
        assertEquals(15, GlobeConfig.MAX_DRAW_CALLS)
    }

    // ───────────────────── 九、PERFTOK 第一批补挂红线 ─────────────────────
    // 本批新补的规格红线 token 收口在 PerformanceRedlineTokens；沙盘容量复用既有
    // SandboxConfig 单源。纸面项（尚无生产消费点）同样钉死规格值，接线状态见交付报告。

    @Test
    fun `翻页帧率下限 58 对齐切片08 79`() {
        // 切片-08 L79：「翻页掉帧 | 偶尔 40fps | 稳定 58-60fps」；PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR。
        assertEquals(58, PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR)
    }

    @Test
    fun `低端机帧率保底 50 对齐切片08 34`() {
        // 切片-08 L34：低端机掉帧「50fps 保底」；PerformanceRedlineTokens.LOW_END_TARGET_FPS。
        assertEquals(50, PerformanceRedlineTokens.LOW_END_TARGET_FPS)
    }

    @Test
    fun `启动页粒子上限 60 对齐切片03 323`() {
        // 切片-03 L323：启动页「墨滴坠落 + 金粉粒子 | 60 | 55fps」；PerformanceRedlineTokens.SPLASH_PARTICLE_CAP。
        assertEquals(60, PerformanceRedlineTokens.SPLASH_PARTICLE_CAP)
    }

    @Test
    fun `启动页帧率底线 55 对齐切片03 323`() {
        // 切片-03 L323：启动页帧率底线 55fps；PerformanceRedlineTokens.SPLASH_TARGET_FPS。
        assertEquals(55, PerformanceRedlineTokens.SPLASH_TARGET_FPS)
    }

    @Test
    fun `阅读背景粒子上限 40 对齐切片03 324`() {
        // 切片-03 L324：阅读页背景水墨氛围粒子上限 40；PerformanceRedlineTokens.READING_BG_PARTICLE_CAP。
        assertEquals(40, PerformanceRedlineTokens.READING_BG_PARTICLE_CAP)
    }

    @Test
    fun `地形粒子上限 200 对齐切片03 325`() {
        // 切片-03 L325：地图 3D 地形粒子上限 200；PerformanceRedlineTokens.TERRAIN_PARTICLE_CAP。
        assertEquals(200, PerformanceRedlineTokens.TERRAIN_PARTICLE_CAP)
    }

    @Test
    fun `地形帧率底线 45 对齐切片03 325`() {
        // 切片-03 L325：地图 3D 地形 45fps；PerformanceRedlineTokens.TERRAIN_TARGET_FPS。
        assertEquals(45, PerformanceRedlineTokens.TERRAIN_TARGET_FPS)
    }

    @Test
    fun `沙盘容量上限对齐切片06 84 85 86 87 88`() {
        // 切片-06 L84：势力多边形 ≤12；L85：都城光柱 ≤8；L86：光柱粒子 96（12×8）；
        // L87：河流管 ≤8；L88：城池标签 1 张 atlas；SandboxConfig.kt。
        assertEquals(12, SandboxConfig.MAX_POWER_SECTORS)
        assertEquals(8, SandboxConfig.MAX_CAPITAL_PILLARS)
        assertEquals(96, SandboxConfig.MAX_PILLAR_PARTICLES)
        assertEquals(8, SandboxConfig.MAX_RIVERS)
        assertEquals(1, SandboxConfig.LABEL_ATLAS_COUNT)
    }

    @Test
    fun `启动页粒子总量 140 墨50金80 对齐切片01 87`() {
        // 切片-01 L87：「Three.js 粒子：≤ 140 粒（墨 50 + 金 80）」；总量 token 在
        // PerformanceRedlineTokens.SPLASH_TOTAL_PARTICLE_CAP，墨 / 金分组上限复用 SplashParams 单源。
        assertEquals(140, PerformanceRedlineTokens.SPLASH_TOTAL_PARTICLE_CAP)
        assertEquals(50, SplashParams.INK_PARTICLES_MAX)
        assertEquals(80, SplashParams.GOLD_PARTICLES_MAX)
    }

    @Test
    fun `中档轻档切换阈值 30 收口 token 对齐实现`() {
        // 漫画页档位：30fps 以下轻档；PerformanceRedlineTokens.LOW_MID_TARGET_FPS。
        assertEquals(30, PerformanceRedlineTokens.LOW_MID_TARGET_FPS)
    }

    @Test
    fun `漫画页帧率档位引用 token 不留裸字面量`() {
        // 防 ReadMangaActivity 档位判定回退成裸 50 / 30 字面量；两分支必须引用 perf token。
        val source = File(sourceRoot, "io/legado/app/ui/book/manga/ReadMangaActivity.kt").readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(source.contains("fps >= PerformanceRedlineTokens.LOW_END_TARGET_FPS"))
        assertTrue(source.contains("fps >= PerformanceRedlineTokens.LOW_MID_TARGET_FPS"))
        assertTrue("漫画页档位不得残留裸 50 字面量", !source.contains("fps >= 50"))
        assertTrue("漫画页档位不得残留裸 30 字面量", !source.contains("fps >= 30"))
    }

    // ───────────────────── 十、PERFTOK2 补挂：shader 行数上限 ─────────────────────

    @Test
    fun `shader 行数上限 大气20 ocean15 对齐切片19 69 70`() {
        // 切片-19 L69：大气 fragment shader ≤20 行 GLSL；L70：ocean fragment shader ≤15 行 GLSL。
        assertEquals(20, PerformanceRedlineTokens.ATMOSPHERE_SHADER_MAX_LINES)
        assertEquals(15, PerformanceRedlineTokens.OCEAN_SHADER_MAX_LINES)
    }

    // ───────────────────── 十一、元断言：防测试被删空 ─────────────────────

    /**
     * 已覆盖进本守卫的红线条数。新增一条挂守卫的红线，必须同步 +1，
     * 否则元断言会提醒「覆盖数与方法数对不上」。
     */
    private companion object {
        const val GUARDED_RED_LINE_COUNT: Int = 40
    }

    // 源码扫描守卫的仓库根：单测工作目录为 app 模块，兼容仓根两种布局。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    @Test
    fun `守卫方法数不少于已覆盖红线条数 防删空`() {
        // 本类自身被类加载即证明守卫文件存在；反射数 @Test 方法，少于覆盖红线条数即 FAIL，
        // 防止有人把守卫删成空壳、常量红线失去回归保护。
        val methods = PerformanceCeilingGuardTest::class.java.methods
        val testMethodCount = methods.count { it.isAnnotationPresent(Test::class.java) }
        assertTrue(
            "守卫测试方法数 $testMethodCount 不得少于已覆盖红线条数 $GUARDED_RED_LINE_COUNT",
            testMethodCount >= GUARDED_RED_LINE_COUNT
        )
    }
}
