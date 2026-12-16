package io.legado.app.ui.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧预算契约测试（纯 JVM，无 Robolectric / 无仪器测试）。
 *
 * 为什么要有这组测试：`FrameBudgetLedger` 里的每个数都是"源码常量 → 算式"的结果。
 * 常量一旦被人改动（字号、列间距比、粒子数、贴片边长），账本必须同步改；
 * 本测试把"账本与常量同源"钉成断言，红了就是有人在别处悄悄改了观感参数。
 *
 * 注意：本测试**不测毫秒**。单帧真实耗时要真机探针（`PerfProbe`），
 * 本测试只断言结构账、均摊上限与采样器自身行为（关闭零开销、样本不足不出数）。
 */
class PerfBudgetContractTest {

    // ── 结构账：参考屏 1080×2400 @3x、正文 18sp ────────────────────────────

    @Test
    fun `阅读页一页字数与贴图次数可复算`() {
        val frame = FrameBudgetLedger.readerVertical()
        // 列数 5 × 每列 23 字 = 115；贴片 8×17 = 136（算式见账本文档第二节）
        assertEquals(115, frame.countOf(FrameBudgetLedger.OpClass.TEXT))
        assertEquals(136, frame.countOf(FrameBudgetLedger.OpClass.BITMAP_TILE))
        assertEquals(28, frame.countOf(FrameBudgetLedger.OpClass.CIRCLE))
        assertEquals(1, frame.countOf(FrameBudgetLedger.OpClass.FILL))
        assertEquals(2, frame.countOf(FrameBudgetLedger.OpClass.SHADER_RECT))
    }

    @Test
    fun `静止态一帧 draw 调用总数为 286`() {
        val frame = FrameBudgetLedger.readerVertical()
        assertEquals(286, frame.drawCalls)
    }

    @Test
    fun `均摊可容许耗时随预算与调用数变化`() {
        val frame = FrameBudgetLedger.readerVertical()
        // 16000us / 286 ≈ 55.9us；用区间断言避免浮点末位误差
        val envelope = frame.averageEnvelopeUs()
        assertTrue("均摊值异常: $envelope", envelope in 55.0..57.0)
        // 预算翻倍 → 均摊翻倍（证明账本吃的是 ComponentPalette.FRAME_BUDGET_MS，不是硬编码 16）
        val doubled = frame.averageEnvelopeUs(budgetMs = 32L)
        assertEquals(envelope * 2, doubled, 0.001)
    }

    @Test
    fun `每帧对象分配数与字数线性`() {
        assertEquals(3 + 115 * 2, FrameBudgetLedger.allocationsForReader(115))
        // 极端字号 200%：字数按面积近似 1/4，分配数必须随之下降而不是上升
        assertTrue(FrameBudgetLedger.allocationsForReader(29) < FrameBudgetLedger.allocationsForReader(115))
    }

    @Test
    fun `七屏全部有账且都为正数`() {
        FrameBudgetLedger.PerfScreen.values().forEach { screen ->
            val frame = FrameBudgetLedger.of(screen)
            assertNotNull("${screen.label} 缺账", frame)
            assertTrue("${screen.label} 图元数应 >0", frame!!.drawCalls > 0)
        }
    }

    @Test
    fun `发现页一屏只有 2 到 3 张卡`() {
        // 反直觉但可算：360dp 屏 − 2×16 padding = 328dp，只装得下 76 + 10 + 188 = 274dp 两列
        val frame = FrameBudgetLedger.exploreFeed()
        assertEquals(1 + 3 + 6, frame.drawCalls)
        // 骨架态是唯一分配源：90 帧 × 6 卡 × 4 对象
        assertTrue(frame.allocationNote.contains("2160"))
    }

    @Test
    fun `画板按像素记账不按图元记账`() {
        val frame = FrameBudgetLedger.inkSlate()
        assertEquals(2, frame.drawCalls)
        // 整页 1080×2400×4B = 9MB（整数除法，容 1MB 误差）
        assertTrue(frame.allocationNote.contains("9MB") || frame.allocationNote.contains("10MB"))
    }

    @Test
    fun `启动动画峰值帧 93 个图元`() {
        val frame = FrameBudgetLedger.splash()
        assertEquals(93, frame.drawCalls)
        assertEquals(76 + 12 + 1, frame.countOf(FrameBudgetLedger.OpClass.CIRCLE))
    }

    @Test
    fun `半屏 Sheet 开销在帧数不在图元`() {
        val frame = FrameBudgetLedger.halfSheet()
        assertEquals(1, frame.drawCalls)
        assertTrue(frame.allocationNote.contains("32"))
    }

    // ── 地球仪：按图元计数，与"按 pass 计数"的预算口径对照 ──────────────────

    @Test
    fun `地球仪一帧图元数远超 pass 预算`() {
        val frame = FrameBudgetLedger.globeCosmo()
        // 1426 次原语（按落位后台账静态推导，未真机实测；栅格命中数随遮挡 / 前后半球浮动）：
        //   FILL  = 1 绢帛底 + 254 昼夜栅格（π/4×18²≈254）= 255
        //   CIRCLE= 900 星 + 1 辉光 + 13 路线点（锋芒 1 + 粒子 12）+ 46 光针顶 + 7 道相点 + 2 云日 = 969
        //   PATH  = 12 势力 + 1 路线 + 1 分野 = 14
        //   LINE  = 46 光针 + 96 道相线段 = 142
        //   TEXT  = 46 标签
        //   合计 255+969+14+142+46 = 1426；海洋球壳圆已并入昼夜栅格，故 CIRCLE 比旧账少 1。
        assertEquals(1426, frame.drawCalls)
        assertEquals(969, frame.countOf(FrameBudgetLedger.OpClass.CIRCLE))
        assertTrue("地球仪每帧分配应 >2000 个", frame.allocationsPerFrame > 2000)
    }

    @Test
    fun `cosmo 为 null 时道相图元归零`() {
        val on = FrameBudgetLedger.globeCosmo(cosmoVisible = true)
        val off = FrameBudgetLedger.globeCosmo(cosmoVisible = false)
        // 关掉后少的正是 96 段线 + 7 个点（5 锚点 + 直射点 + 光晕）
        assertEquals(103, on.drawCalls - off.drawCalls)
    }

    @Test
    fun `星场数量下降时图元数同步下降`() {
        val full = FrameBudgetLedger.globeCosmo(stars = 900)
        val half = FrameBudgetLedger.globeCosmo(stars = 450)
        assertEquals(450, full.drawCalls - half.drawCalls)
    }

    @Test
    fun `低端机粒子数下降时 draw 调用同步下降`() {
        val high = FrameBudgetLedger.readerVertical(particles = 28)
        val low = FrameBudgetLedger.readerVertical(particles = 14)
        assertEquals(high.drawCalls - 14, low.drawCalls)
    }

    // ── 战役回放：地形是大头，1024 个方块 ──────────────────────────────────

    @Test
    fun `回放一帧下限账为 1055 次 draw 调用`() {
        // 1 绢帛 + 1024 地形 + 3 渡口圈 + 3 渡口柱 + 8 底色块 + 8 角色圆 + 8 辉光环 = 1055
        // 河道与路线数属数据侧未取，传 0 → 拿到的是下限，不是完整账
        val frame = FrameBudgetLedger.crossingReplay()
        assertEquals(1055, frame.drawCalls)
        assertEquals(1024, frame.countOf(FrameBudgetLedger.OpClass.FILL) - 9)
    }

    @Test
    fun `回放加上河道与路线后图元线性增长`() {
        val lower = FrameBudgetLedger.crossingReplay()
        val full = FrameBudgetLedger.crossingReplay(riverCells = 40, routeSegments = 80)
        assertEquals(120, full.drawCalls - lower.drawCalls)
        // 地形占整屏 97%：这就是「一进推演页就热」的结构性原因
        assertTrue(full.countOf(FrameBudgetLedger.OpClass.FILL) * 1.0 / full.drawCalls > 0.85)
    }

    @Test
    fun `回放地形按网格边长平方走`() {
        val g32 = FrameBudgetLedger.crossingReplay(gridN = 32)
        val g16 = FrameBudgetLedger.crossingReplay(gridN = 16)
        assertEquals(32 * 32 - 16 * 16, g32.drawCalls - g16.drawCalls)
    }

    @Test
    fun `回放盲区部队只增加圈与文案`() {
        val plain = FrameBudgetLedger.crossingReplay()
        val blind = FrameBudgetLedger.crossingReplay(blindCorps = 2)
        assertEquals(4, blind.drawCalls - plain.drawCalls)
    }

    // ── 采样器：关闭零开销 / 非法样本丢弃 / 样本不足不出数 ────────────────

    @Test
    fun `采样器关闭时写入零副作用`() {
        PerfProbe.enabled = false
        PerfProbe.reset()
        repeat(30) { PerfProbe.recordFrameMs(8f) }
        assertEquals(0, PerfProbe.sampleCount())
        assertNull(PerfProbe.stats())
    }

    @Test
    fun `非法样本被丢弃`() {
        PerfProbe.reset()
        PerfProbe.enabled = true
        PerfProbe.recordFrameMs(Float.NaN)
        PerfProbe.recordFrameMs(Float.POSITIVE_INFINITY)
        PerfProbe.recordFrameMs(-1f)
        assertEquals(0, PerfProbe.sampleCount())
        PerfProbe.enabled = false
    }

    @Test
    fun `样本不足 20 帧不出统计值`() {
        PerfProbe.reset()
        PerfProbe.enabled = true
        repeat(PerfProbe.MIN_SAMPLES_FOR_STATS - 1) { PerfProbe.recordFrameMs(10f) }
        assertNull(PerfProbe.stats())
        PerfProbe.recordFrameMs(10f)
        val stats = PerfProbe.stats()
        assertNotNull(stats)
        assertEquals(PerfProbe.MIN_SAMPLES_FOR_STATS, stats!!.samples)
        PerfProbe.enabled = false
    }

    @Test
    fun `分位数在 1 到 100 帧序列上单调不减`() {
        PerfProbe.reset()
        PerfProbe.enabled = true
        // 1..100 帧，P90 应落在 90 附近；环容量 600 足够
        for (i in 1..100) PerfProbe.recordFrameMs(i.toFloat())
        val stats = PerfProbe.stats()!!
        assertTrue("p50 越界: ${stats.p50Ms}", stats.p50Ms in 49f..51f)
        assertTrue("p90 越界: ${stats.p90Ms}", stats.p90Ms in 89f..91f)
        assertTrue(stats.p50Ms <= stats.p90Ms)
        assertTrue(stats.p90Ms <= stats.p99Ms)
        assertTrue(stats.p99Ms <= stats.maxMs)
        assertEquals(100f, stats.maxMs, 0f)
        PerfProbe.enabled = false
    }

    @Test
    fun `环缓冲满后覆盖最旧样本且不扩容`() {
        PerfProbe.reset()
        PerfProbe.enabled = true
        repeat(PerfProbe.SAMPLE_RING + 50) { PerfProbe.recordFrameMs(5f) }
        assertEquals(PerfProbe.SAMPLE_RING, PerfProbe.sampleCount())
        PerfProbe.enabled = false
    }

    // ── 内存三档：读数注入、只降档不砍功能 ────────────────────────────────

    @Test
    fun `三档阈值与超限判定`() {
        assertEquals(60, MemoryProbe.READING_CACHE_LIMIT_MB)
        assertEquals(100, MemoryProbe.PROCESS_PEAK_LIMIT_MB)
        assertEquals(160, MemoryProbe.BUILTIN_ASSETS_LIMIT_MB)

        assertTrue(MemoryProbe.check(MemoryProbe.Kind.READING_CACHE, 61).over)
        assertTrue(!MemoryProbe.check(MemoryProbe.Kind.READING_CACHE, 60).over)
        // 负读数不判超限、只标无效（防误降档）
        val bad = MemoryProbe.check(MemoryProbe.Kind.PROCESS_PEAK, -1)
        assertTrue(!bad.valid && !bad.over)
    }

    @Test
    fun `命中档数决定降档且系数取已有参数`() {
        assertEquals(1.0f, MemoryProbe.particleScaleFor(0), 0f)
        assertEquals(0.6f, MemoryProbe.particleScaleFor(1), 0f)
        assertEquals(0.0f, MemoryProbe.particleScaleFor(2), 0f)

        val none = MemoryProbe.sweep(50, 90, 20)
        assertEquals(io.legado.app.ui.perf.contract.PerfTier.HIGH, MemoryProbe.tierFor(none))
        val one = MemoryProbe.sweep(70, 90, 20)
        assertEquals(io.legado.app.ui.perf.contract.PerfTier.MID, MemoryProbe.tierFor(one))
        val two = MemoryProbe.sweep(70, 120, 20)
        assertEquals(io.legado.app.ui.perf.contract.PerfTier.LOW, MemoryProbe.tierFor(two))
    }

    // ── 启动分段：未打点返回 null，不用 0 冒充 ─────────────────────────────

    @Test
    fun `启动分段缺段返回 null 而不是零`() {
        AppStartupTrace.enabled = false
        AppStartupTrace.reset()
        AppStartupTrace.mark(AppStartupTrace.Mark.APP_ONCREATE_ENTER, 1_000_000L)
        assertEquals(0, AppStartupTrace.segments().count { it.second != null })

        AppStartupTrace.enabled = true
        AppStartupTrace.mark(AppStartupTrace.Mark.APP_ONCREATE_ENTER, 10_000_000L)
        AppStartupTrace.mark(AppStartupTrace.Mark.APP_ONCREATE_MAIN_DONE, 260_000_000L)
        assertEquals(
            250L,
            AppStartupTrace.segmentMs(
                AppStartupTrace.Mark.APP_ONCREATE_ENTER,
                AppStartupTrace.Mark.APP_ONCREATE_MAIN_DONE,
            ),
        )
        // 未打点的那一段必须是 null
        assertNull(
            AppStartupTrace.segmentMs(
                AppStartupTrace.Mark.SPLASH_FIRST_FRAME,
                AppStartupTrace.Mark.SHELF_FIRST_FRAME,
            ),
        )
        AppStartupTrace.enabled = false
        AppStartupTrace.reset()
    }

    @Test
    fun `启动打点幂等只记首次`() {
        AppStartupTrace.enabled = true
        AppStartupTrace.reset()
        AppStartupTrace.mark(AppStartupTrace.Mark.FIRST_ACTIVITY_CREATE, 5_000_000L)
        AppStartupTrace.mark(AppStartupTrace.Mark.FIRST_ACTIVITY_CREATE, 90_000_000L)
        AppStartupTrace.mark(AppStartupTrace.Mark.SPLASH_FIRST_FRAME, 105_000_000L)
        assertEquals(
            100L,
            AppStartupTrace.segmentMs(
                AppStartupTrace.Mark.FIRST_ACTIVITY_CREATE,
                AppStartupTrace.Mark.SPLASH_FIRST_FRAME,
            ),
        )
        AppStartupTrace.enabled = false
        AppStartupTrace.reset()
    }
}
