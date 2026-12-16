package io.legado.app.ui2.fx

import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.ink.InkTurnMotion
import io.legado.app.ui.book.read.ink.PageTurnStyle
import io.legado.app.ui.book.read.vertical.VerticalTokens
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.HalfSheetAnchors
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.motion.contract.MotionSpec
import io.legado.app.ui.widget.InkDur
import io.legado.app.ui2.reader.turn.TurnScheduler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 切片-15「全局动效铁律」单源 token 单测。
 *
 * 断言全部回指真实常量：时长档、四条 cubic-bezier 控制点、加载指示 / 列表槽位、
 * Peel 弹簧单源。期望值逐字取自切片-15 原文，不在断言里再造第二套数值副本。
 */
class GlobalMotionTokensTest {

    // ── 时长档（ms） ──

    @Test
    fun `tap feedback duration is 120ms`() {
        assertEquals(120, ComponentPalette.DURATION_MICRO)
    }

    @Test
    fun `bubble pop duration is 250ms`() {
        assertEquals(250, ComponentPalette.DURATION_BUBBLE)
    }

    @Test
    fun `card float-in duration is 350ms each`() {
        assertEquals(350, ComponentPalette.DURATION_PAGE)
    }

    @Test
    fun `mask fade duration is 200ms`() {
        assertEquals(200, ComponentPalette.DURATION_MASK)
    }

    @Test
    fun `sheet rise duration is 250ms`() {
        assertEquals(250, ComponentPalette.DURATION_SHEET)
    }

    @Test
    fun `page turn duration is 400ms`() {
        assertEquals(400, ComponentPalette.DURATION_TURN)
        // 转发链：VerticalTokens / InkTokens / 调度档都必须落在同一 400ms 常量上。
        assertEquals(ComponentPalette.DURATION_TURN, VerticalTokens.PAGE_PEEK_DURATION_MS)
        assertEquals(ComponentPalette.DURATION_TURN, InkTokens.DURATION_PEEL)
        assertEquals(ComponentPalette.DURATION_TURN, TurnScheduler.TURN_DURATION_MS)
        assertEquals(ComponentPalette.DURATION_SHEET, HalfSheetAnchors.RISE_DURATION_MS)
        assertEquals(ComponentPalette.DURATION_MASK, HalfSheetAnchors.MASK_DURATION_MS)
    }

    // ── 四条 cubic-bezier 控制点 ──
    // JVM 方法名禁含 '.'，故名字里用 '_' 代小数点；原文值依次为
    // 气泡 0.34/1.56/0.64/1、卡片 0.22/0.61/0.36/1、翻页 0.4/0/0.2/1、遮罩 0.4/0/0.6/1。

    @Test
    fun `bubble easing is cubic-bezier 0_34 1_56 0_64 1`() {
        assertArrayEquals(
            floatArrayOf(0.34f, 1.56f, 0.64f, 1f),
            ComponentPalette.BUBBLE_EASING,
            1e-6f,
        )
    }

    @Test
    fun `card easing is cubic-bezier 0_22 0_61 0_36 1`() {
        assertArrayEquals(
            floatArrayOf(0.22f, 0.61f, 0.36f, 1f),
            ComponentPalette.CARD_ENTER_EASING,
            1e-6f,
        )
    }

    @Test
    fun `turn easing is cubic-bezier 0_4 0 0_2 1`() {
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.2f, 1f),
            ComponentPalette.PAGE_TURN_EASING,
            1e-6f,
        )
    }

    @Test
    fun `mask easing is cubic-bezier 0_4 0 0_6 1`() {
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.6f, 1f),
            ComponentPalette.MASK_EASING,
            1e-6f,
        )
    }

    @Test
    fun `sheet easing is Compose ease-out 0 0 0_58 1`() {
        // 切片-15「Sheet 弹起 250ms 默认 ease-out」；Compose `EaseOut` 同值 (0, 0, 0.58, 1)，
        // 非自造 bezier。assertArrayEquals 钉住控制点，防止再漂回 (0, 0, 0.2, 1)。
        assertArrayEquals(
            floatArrayOf(0f, 0f, 0.58f, 1f),
            ComponentPalette.SHEET_EASING,
            1e-6f,
        )
    }

    // ── 列表滚动 / 加载指示器 ──

    @Test
    fun `list scroll has no rubber band`() {
        assertFalse(ComponentPalette.LIST_RUBBER_BAND_ENABLED)
    }

    @Test
    fun `loader uses three vertical dots on 600ms cycle`() {
        assertEquals(3, ComponentPalette.LOADER_DOT_COUNT)
        assertEquals(600, ComponentPalette.LOADER_DOT_CYCLE_MS)
    }

    // ── Peel 弹簧单源 ──

    @Test
    fun `peel spring spec delegates to single InkTokens source`() {
        // PEEL 档刚度 / 阻尼比只在 InkTokens 持有字面量；InkTurnMotion.PEEL_SPEC 必须转发同值，
        // 两端全等证明不是各写一套默认值。
        assertEquals(InkTokens.PEEL_SPRING_STIFFNESS, InkTurnMotion.PEEL_SPEC.stiffness, 1e-6f)
        assertEquals(InkTokens.PEEL_SPRING_DAMPING_RATIO, InkTurnMotion.PEEL_SPEC.dampingRatio, 1e-6f)
    }

    @Test
    fun `peel spring anchor values are 220 stiffness and 0_75 damping`() {
        // 字面量锚点：两端转发全等只能证明没各写一套，抓不到 InkTokens 自身漂移；
        // 这里直接钉死 220f / 0.75f 冻结档。
        assertEquals(220f, InkTokens.PEEL_SPRING_STIFFNESS, 1e-6f)
        assertEquals(0.75f, InkTokens.PEEL_SPRING_DAMPING_RATIO, 1e-6f)
    }

    @Test
    fun `peel resolver returns the single PEEL_SPEC instance`() {
        // 同一引用守卫：风格解析器对 PeelCorner 必须回吐 PEEL_SPEC 本身（实例同一），
        // 不允许在解析侧再 new 一份同值 spec，形成第二套 Peel 默认值。
        assertSame(InkTurnMotion.PEEL_SPEC, InkTurnMotion.spec(PageTurnStyle.PeelCorner))
    }

    @Test
    fun `page spring spec forwards to InkTokens peel source`() {
        // 跨档位单源守卫：MotionSpec.PAGE 与 InkTurnMotion.PEEL_SPEC 同指 InkTokens
        // 持有的 Peel 刚度 / 阻尼比，两条动效路径不各自冻结一套 Peel 数值。
        assertEquals(InkTokens.PEEL_SPRING_STIFFNESS, MotionSpec.PAGE.stiffness, 1e-6f)
        assertEquals(InkTokens.PEEL_SPRING_DAMPING_RATIO, MotionSpec.PAGE.dampingRatio, 1e-6f)
    }

    // ── 两条旧 token 族（搜索页 / widget）动效单源收口守卫；发现族登记退役评估，不入本批守卫 ──

    @Test
    fun `legacy motion duration tokens forward to palette single source`() {
        // 搜索页旧族：卡片档按规格 250 锚点回指 DURATION_CARD（不挂 350 档）；其余三档回指单源。
        assertEquals(ComponentPalette.DURATION_MICRO.toLong(), SearchTokens.DURATION_MICRO)
        assertEquals(ComponentPalette.DURATION_CARD.toLong(), SearchTokens.DURATION_CARD)
        assertEquals(250L, SearchTokens.DURATION_CARD)
        assertEquals(ComponentPalette.DURATION_PAGE.toLong(), SearchTokens.DURATION_PAGE)
        assertEquals(ComponentPalette.DURATION_MASK.toLong(), SearchTokens.DURATION_SCRIM)

        // widget View 层旧族五档时长回指单源（含启动页 2800ms 编排档）。
        assertEquals(ComponentPalette.DURATION_MICRO.toLong(), InkDur.MICRO)
        assertEquals(ComponentPalette.DURATION_CARD.toLong(), InkDur.CARD)
        assertEquals(ComponentPalette.DURATION_PAGE.toLong(), InkDur.PAGE)
        assertEquals(ComponentPalette.DURATION_MASK.toLong(), InkDur.SCRIM)
        assertEquals(ComponentPalette.DURATION_BOOT.toLong(), InkDur.SPLASH)
    }

    @Test
    fun `legacy easing families reference palette arrays without copied controls`() {
        // 两条旧族四条曲线均回指 ComponentPalette 单源 FloatArray。PathInterpolator 是
        // android stub，纯 JVM 用例不实例化 widget 族，统一走源码文本守卫：每条曲线必须
        // 出现对应单源数组名，代码行不得残留裸控制点字面量（KDoc 内的点号简写不算代码）。
        val easingArrays = listOf(
            "CARD_ENTER_EASING",
            "BUBBLE_EASING",
            "PAGE_TURN_EASING",
            "MASK_EASING",
        )
        val bareControls = listOf("0.22f", "0.34f", "1.56f", "0.61f", "0.36f")
        listOf(
            "io/legado/app/ui/main/search/SearchTokens.kt",
            "io/legado/app/ui/widget/InkEase.kt",
        ).forEach { rel ->
            val src = legacyTokenSource(rel)
            easingArrays.forEach { arrayName ->
                assertTrue("$rel 未回指单源 $arrayName", src.contains(arrayName))
            }
            bareControls.forEach { literal ->
                assertFalse("$rel 残留裸控制点 $literal", src.contains(literal))
            }
        }
    }

    private fun legacyTokenSource(relPath: String): String =
        sequenceOf(File("src/main/java/$relPath"), File("app/src/main/java/$relPath"))
            .firstOrNull { it.isFile }?.readText() ?: error("Missing source file: $relPath")
}
