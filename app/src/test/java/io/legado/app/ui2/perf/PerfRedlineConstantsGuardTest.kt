package io.legado.app.ui2.perf

import io.legado.app.core.bubble.BubbleTimeBudget
import io.legado.app.core.render.RenderBudgetContract
import io.legado.app.ui2.perf.PerformanceRedlineTokens
import io.legado.app.ui.font.FontRole
import io.legado.app.ui.perf.contract.PerfTierParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * GUARDPERF D 组「缺实现常量」补钉守卫（纯 JVM 单测，离线；不触 Android / Compose / 真机探针）。
 *
 * 〔本件干什么〕把 D1 / D2 / D3 / D9 / D12 / D16 六条规格红线新立的单源常量逐条钉死：
 * 实现常量 == 规格值，谁改宽 / 改窄 / 删常量都会红。每条用例注释回源到「切片:行号」。
 *
 * 〔本件不干什么〕
 *  - 除 LOW_END_TARGET_FPS 已接漫画页满档阈值（见下「接线钉守」用例）外，其余常量当前只锚口径，
 *    页面 / 渲染层引用归后续单，本件不替接线；
 *  - 不改产品代码的值：本件只读常量，不写回生产实现；
 *  - 不动既有守卫：[PerformanceCeilingGuardTest] 及其元断言计数不在本件改动范围内，本类独立成件。
 *
 * 〔口径冲突留痕〕切片-08:78「首触气泡 ≤50ms」与切片-02:21 / 切片-04:25「冷 ≤300ms / 热 ≤80ms」
 * 并存，三条线如何统一待立项裁决；本件只钉新锚常量，不改既有 300/80 口径。
 */
class PerfRedlineConstantsGuardTest {

    private companion object {
        /** 被核验生产件的文件名（漫画阅读页）。 */
        const val TARGET_NAME = "ReadMangaActivity.kt"

        /** 生产件相对源码根的包目录段。 */
        const val TARGET_PACKAGE_DIR = "io/legado/app/ui/book/manga"

        /** 禁止回退的旧写法：满档阈值就地裸写 50fps，不走单源常量。 */
        const val BANNED_INLINE_FPS_FLOOR = "fps >= 50"
    }

    /**
     * 候选源码根，兼容两种工作目录：
     * - 在 app 模块目录直接跑测试：`src/main/java`；
     * - 在仓库根跑 CI：`app/src/main/java`。
     */
    private fun candidateRoots(): List<File> =
        listOf(File("src/main/java"), File("app/src/main/java"))

    /**
     * 解析漫画页生产件源码；读不到必须 fail，并把尝试过的候选路径逐条打印出来——
     * 不许文件缺失时下面几条断言静默 pass。
     */
    private fun loadMangaSource(): String {
        val candidates = candidateRoots().map { root ->
            File(root, "$TARGET_PACKAGE_DIR/$TARGET_NAME")
        }
        val resolved = candidates.firstOrNull { it.isFile }
        if (resolved == null) {
            fail(
                "读不到 $TARGET_NAME；尝试过的候选路径：\n" +
                    candidates.joinToString("\n") {
                        "  · ${it.absolutePath}（exists=${it.isFile}）"
                    },
            )
        }
        return resolved!!.readText()
    }

    // ───────────────────── 一、帧率红线 ─────────────────────

    @Test
    fun `滚动目标帧率六十 对齐切片08 10`() {
        // 切片-08 L10：「滚动 60fps 不抖动」；RenderBudgetContract.kt Contract.SCROLL_TARGET_FPS。
        assertEquals(60, RenderBudgetContract.Contract.SCROLL_TARGET_FPS)
    }

    @Test
    fun `翻页帧率下限五十八 对齐切片08 79`() {
        // 切片-08 L79：「稳定 58-60fps」；基线 PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR（PERFD 不重复立，改钉既有单源）。
        assertEquals(58, PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR)
    }

    @Test
    fun `低端机帧率保底五十 对齐切片08 34`() {
        // 切片-08 L34：「50fps 保底」；基线 PerformanceRedlineTokens.LOW_END_TARGET_FPS（PERFD 不重复立，改钉既有单源）。
        assertEquals(50, PerformanceRedlineTokens.LOW_END_TARGET_FPS)
    }

    @Test
    fun `漫画页满档帧率走低端保底常量 不回退裸五十`() {
        // 接线钉守：漫画页自适应粒子满档阈值必须引 LOW_END_TARGET_FPS，不得回退成裸写 50；
        // 消费点 = ReadMangaActivity.kt 帧率自适应档位 when 分支（切片-08 L34 50fps 保底口径）。
        val source = loadMangaSource()
        assertTrue(
            "ReadMangaActivity.kt 满档阈值必须引用 PerformanceRedlineTokens.LOW_END_TARGET_FPS",
            source.contains("PerformanceRedlineTokens.LOW_END_TARGET_FPS"),
        )
        assertFalse(
            "满档阈值不许回退成裸写 `$BANNED_INLINE_FPS_FLOOR`，50fps 口径必须走单源常量",
            source.contains(BANNED_INLINE_FPS_FLOOR),
        )
    }

    // ───────────────────── 二、时延红线 ─────────────────────

    @Test
    fun `首触气泡五十毫秒 对齐切片08 78`() {
        // 切片-08 L78：「首触气泡 ≤50ms」；BubbleTimeBudget.BUBBLE_FIRST_TOUCH_MS。
        assertEquals(50L, BubbleTimeBudget.BUBBLE_FIRST_TOUCH_MS)
    }

    @Test
    fun `首屏字体渲染四百毫秒 对齐切片08 52`() {
        // 切片-08 L52：「首屏渲染 <400ms」；FontRole.FIRST_FRAME_FONT_RENDER_MS。
        assertEquals(400L, FontRole.FIRST_FRAME_FONT_RENDER_MS)
    }

    // ───────────────────── 三、低端机判据 ─────────────────────

    @Test
    fun `低端机核数阈值小于四 对齐切片03 331`() {
        // 切片-03 L331：「hardwareConcurrency < 4」；PerfTierParams.LOW_TIER_CORES_LT。
        assertEquals(4, PerfTierParams.LOW_TIER_CORES_LT)
    }

    @Test
    fun `低端机版本阈值小于等于八 对齐切片03 331`() {
        // 切片-03 L331：「或 Android ≤ 8」；PerfTierParams.LOW_TIER_API_LE。
        assertEquals(8, PerfTierParams.LOW_TIER_API_LE)
    }
}
