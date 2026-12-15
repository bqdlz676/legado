package io.legado.app.ui2.fx

import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.ink.InkTurnMotion
import io.legado.app.ui.book.read.vertical.VerticalTokens
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.HalfSheetAnchors
import io.legado.app.ui2.reader.turn.TurnScheduler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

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
        )
    }

    @Test
    fun `card easing is cubic-bezier 0_22 0_61 0_36 1`() {
        assertArrayEquals(
            floatArrayOf(0.22f, 0.61f, 0.36f, 1f),
            ComponentPalette.CARD_ENTER_EASING,
        )
    }

    @Test
    fun `turn easing is cubic-bezier 0_4 0 0_2 1`() {
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.2f, 1f),
            ComponentPalette.PAGE_TURN_EASING,
        )
    }

    @Test
    fun `mask easing is cubic-bezier 0_4 0 0_6 1`() {
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.6f, 1f),
            ComponentPalette.MASK_EASING,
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
}
