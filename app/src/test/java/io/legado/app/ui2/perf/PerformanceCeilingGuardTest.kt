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
import io.legado.app.ui.main.chrono.ChronoTokens
import io.legado.app.ui.perf.MemoryProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `翻页帧预算 16ms 对齐切片08:9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；LayoutPipelineDirector.kt:55。
        assertEquals(16L, LayoutPipelineDirector.PAGE_REFRESH_BUDGET_MS)
    }

    @Test
    fun `阅读页帧预算 16ms 对齐切片08:9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；InkTokens.kt:273。
        assertEquals(16.0, InkTokens.FRAME_BUDGET_MS, 0.0)
    }

    @Test
    fun `金环帧预算 16ms 对齐切片08:9`() {
        // 切片-08 L9：「翻页全程 16ms/帧」；ChronoTokens.kt:85。
        assertEquals(16f, ChronoTokens.FRAME_BUDGET_MS, 0.0f)
    }

    // ───────────────────── 二、内存三档与缓存上限 ─────────────────────

    @Test
    fun `内存过档线 100MB 对齐切片21:27`() {
        // 切片-21 L27：「≤100MB 过」；MemoryGate.kt:58。
        assertEquals(100.0, MemoryGate.PASS_LIMIT_MB, 0.0)
    }

    @Test
    fun `内存打回线 120MB 对齐切片21:27`() {
        // 切片-21 L27：「>120MB 打回」；MemoryGate.kt:61。
        assertEquals(120.0, MemoryGate.REJECT_LIMIT_MB, 0.0)
    }

    @Test
    fun `内存过档线 100MB InkTokens 对齐切片21:27`() {
        // 切片-21 L27：三档判定；InkTokens.kt:285。
        assertEquals(100.0, InkTokens.MEMORY_PEAK_PASS_MB, 0.0)
    }

    @Test
    fun `内存打回线 120MB InkTokens 对齐切片21:27`() {
        // 切片-21 L27：三档判定；InkTokens.kt:285。
        assertEquals(120.0, InkTokens.MEMORY_PEAK_WARN_MB, 0.0)
    }

    @Test
    fun `进程峰值 100MB 对齐切片21:27`() {
        // 切片-21 L27：过档线 ≤100MB；MemoryProbe.kt:27。
        assertEquals(100, MemoryProbe.PROCESS_PEAK_LIMIT_MB)
    }

    @Test
    fun `阅读缓存峰值 60MB 对齐切片08:62`() {
        // 切片-08 L62：「只保留前后各 3 章排版缓存，其余释放，峰值 ≤60MB」；MemoryProbe.kt:24。
        assertEquals(60, MemoryProbe.READING_CACHE_LIMIT_MB)
    }

    @Test
    fun `内置资源 25MB 对齐切片21:2`() {
        // 切片-21 L2：「包体积 ≤25MB」；MemoryProbe.kt:30。
        assertEquals(25, MemoryProbe.BUILTIN_ASSETS_LIMIT_MB)
    }

    // ───────────────────── 三、章节缓存半径与预取 ─────────────────────

    @Test
    fun `章节缓存半径 3 章 Director 对齐切片08:62`() {
        // 切片-08 L62：「前后各 3 章」；LayoutPipelineDirector.kt:61。
        assertEquals(3, LayoutPipelineDirector.CACHE_NEIGHBOR_CHAPTERS)
    }

    @Test
    fun `章节缓存半径 3 章 InkTokens 对齐切片08:62`() {
        // 切片-08 L62：「前后各 3 章」；InkTokens.kt:291。
        assertEquals(3, InkTokens.CHAPTER_CACHE_RADIUS)
    }

    @Test
    fun `预取邻居章 1 对齐切片08:12`() {
        // 切片-08 L12：「预载前后各一章的排版缓存」；LayoutPipelineDirector.kt:58。
        assertEquals(1, LayoutPipelineDirector.PREFETCH_NEIGHBOR_CHAPTERS)
    }

    @Test
    fun `重排加速 ×3 对齐切片08:11`() {
        // 切片-08 L11：「重排速度 ×3」；LayoutPipelineDirector.kt:65。
        assertEquals(3, LayoutPipelineDirector.REFLOW_SPEEDUP_FACTOR)
    }

    // ───────────────────── 四、帧率与粒子 ─────────────────────

    @Test
    fun `金环粒子 80 对齐切片03:326`() {
        // 切片-03 L326：「纪年金环 环形粒子 + 流动数字粒子 上限 80」；ChronoTokens.kt:82。
        assertEquals(80, ChronoTokens.PARTICLE_CAP)
    }

    @Test
    fun `金环帧率底线 55 对齐切片03:326`() {
        // 切片-03 L326：纪年金环帧率底线 55fps；ChronoTokens.kt:83。
        assertEquals(55, ChronoTokens.FPS_FLOOR)
    }

    @Test
    fun `手机端目标帧率 55 对齐切片19:72`() {
        // 切片-19 L72：地球仪 frame 55fps；GlobeConfig.kt:125。
        assertEquals(55, GlobeConfig.TARGET_FPS_MOBILE)
    }

    @Test
    fun `默认目标帧率 60 对齐切片08:10`() {
        // 切片-08 L10：「滚动 60fps 不抖动」；RenderBudgetContract.kt:111。
        assertEquals(60, RenderBudgetContract.Contract.DEFAULT_TARGET_FPS)
    }

    @Test
    fun `降级粒子减半 0.50 对齐切片08:34`() {
        // 切片-08 L34：低端机「粒子减半」；RenderBudgetContract.kt:135。
        assertEquals(0.50, RenderBudgetContract.Contract.L2_PARTICLE_RATIO, 0.0)
    }

    // ───────────────────── 五、气泡响应延迟 ─────────────────────

    @Test
    fun `气泡冷启 300ms 对齐切片02:21`() {
        // 切片-02 L21：「冷启动后第一次点字，气泡 ≤300ms（含加载）」；BubbleContent.kt:37。
        assertEquals(300, BubbleTimeBudget.COLD_START_MS)
    }

    @Test
    fun `气泡热路径 80ms 对齐切片02:21`() {
        // 切片-02 L21：「之后 ≤80ms」；BubbleContent.kt:40。
        assertEquals(80, BubbleTimeBudget.WARM_PATH_MS)
    }

    @Test
    fun `气泡热路径 80ms InkTokens 对齐切片02:21`() {
        // 切片-02 L21：热路径 ≤80ms；InkTokens.kt:276。
        assertEquals(80.0, InkTokens.BUBBLE_HOT_BUDGET_MS, 0.0)
    }

    // ───────────────────── 六、WebView 池 ─────────────────────

    @Test
    fun `WebView 池上限 3 对齐切片08:43`() {
        // 切片-08 L43：「池大小上限 3，超出才 new」；切片-21 L36：池 max3；WebViewPool.kt:40。
        assertEquals(3, WebViewPool.CACHED_WEB_VIEW_MAX_NUM)
    }

    // ───────────────────── 七、字体子集 ─────────────────────

    @Test
    fun `字体子集 200KB InkTokens 对齐切片08:52`() {
        // 切片-08 L52：「首屏 2500 字 ≤200KB」；InkTokens.kt:288。
        assertEquals(200.0, InkTokens.FONT_SUBSET_MAX_KB, 0.0)
    }

    @Test
    fun `字体子集 200KB FontRole 对齐切片14:7`() {
        // 切片-14 L7：「正文常用 2500 字首屏子集 ≤200KB」；FontRole.kt:138。
        assertEquals(200L * 1024, FontRole.BODY_SUBSET_BUDGET_BYTES)
    }

    @Test
    fun `子集常用字 2500 对齐切片14:7`() {
        // 切片-14 L7：正文常用 2500 字；FontRole.kt:141。
        assertEquals(2500, FontRole.BODY_SUBSET_COMMON_CHARS)
    }

    // ───────────────────── 八、地球仪几何与 draw call ─────────────────────

    @Test
    fun `云层段数 64 对齐切片19:68`() {
        // 切片-19 L68：云层壳段数 64×64；GlobeConfig.kt:57。
        assertEquals(64, GlobeConfig.CLOUD_SEGMENTS)
    }

    @Test
    fun `远距球面 128×128 对齐切片19:66`() {
        // 切片-19 L66：球面段数（远距）128×128；LodLevel.kt:20 LOD0。
        assertEquals(128, LodLevel.LOD0.segments)
        assertEquals(128, LodLevel.LOD0.rings)
    }

    @Test
    fun `地球仪 draw call 上限 15 对齐切片19:71`() {
        // 切片-19 L71：draw call ≤15；GlobeConfig.kt:132。
        // 注：切片-08 L81「≤5」另记偏差，不与本线混算。
        assertEquals(15, GlobeConfig.MAX_DRAW_CALLS)
    }

    // ───────────────────── 九、元断言：防测试被删空 ─────────────────────

    /**
     * 已覆盖进本守卫的红线条数。新增一条挂守卫的红线，必须同步 +1，
     * 否则元断言会提醒「覆盖数与方法数对不上」。
     */
    private companion object {
        const val GUARDED_RED_LINE_COUNT: Int = 29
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
