package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [PullPanelPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，吸附判定委托既有 [FakeSheetPort]（FU-203 共用口径），
 * 钉住快照字段单位、参数顺序与落点枚举映射；本件不另立阈值。不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class PullPanelPortTest {

    /** 内存桩：面板快照跟随 settle 结果；落点判定全部委托注入的 [SheetPort]。 */
    private class FakePullPanel(
        private val initial: PullPanelHostState,
        private val sheet: SheetPort,
    ) : PullPanelPort {

        private var state: PullPanelHostState = initial

        override fun snapshot(): PullPanelHostState = state

        override fun settle(
            offsetPx: Int,
            velocityPxPerSec: Float,
            sheet: SheetPort,
        ): PullPanelHostState {
            val settled = sheet.settle(offsetPx, velocityPxPerSec)
            val next = PullPanelHostState(settled.offsetPx, settled.settle.toPullPanelMode())
            state = next
            return next
        }
    }

    /** 共用 FU-203 口径的假半屏：锚点 200px，甩关速度 600px/s。 */
    private fun fakePanel(): Pair<FakePullPanel, SheetPort> {
        val sheet = FakeSheetPort(
            initial = SheetState(offsetPx = 0, settle = SheetSettle.COLLAPSED),
            partialAnchorPx = 200,
            dismissVelocityPxPerSec = 600f,
        )
        val panel = FakePullPanel(
            initial = PullPanelHostState(offsetPx = 0, mode = PullPanelMode.COLLAPSED),
            sheet = sheet,
        )
        return panel to sheet
    }

    // ---- 正常口径 ----

    @Test
    fun `snapshot returns the initial state`() {
        val (panel, _) = fakePanel()
        assertEquals(0, panel.snapshot().offsetPx)
        assertEquals(PullPanelMode.COLLAPSED, panel.snapshot().mode)
    }

    @Test
    fun `settle above anchor maps to expanded`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(300, 0f, sheet)
        assertEquals(PullPanelMode.EXPANDED, next.mode)
    }

    @Test
    fun `settle below anchor maps to anchored`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(100, 0f, sheet)
        assertEquals(PullPanelMode.ANCHORED, next.mode)
    }

    @Test
    fun `settle high velocity maps to dismissed`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(300, 900f, sheet)
        assertEquals(PullPanelMode.DISMISSED, next.mode)
    }

    @Test
    fun `settle zero offset maps to collapsed`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(0, 0f, sheet)
        assertEquals(PullPanelMode.COLLAPSED, next.mode)
    }

    // ---- 边界口径 ----

    @Test
    fun `settle updates the snapshot state`() {
        val (panel, sheet) = fakePanel()
        panel.settle(300, 0f, sheet)
        assertEquals(PullPanelMode.EXPANDED, panel.snapshot().mode)
    }

    @Test
    fun `negative offset is retained and collapses`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(-40, 0f, sheet)
        assertEquals(PullPanelMode.COLLAPSED, next.mode)
    }

    @Test
    fun `zero velocity below anchor stays anchored`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(100, 0f, sheet)
        assertEquals(PullPanelMode.ANCHORED, next.mode)
    }

    @Test
    fun `offset exactly at anchor maps expanded not anchored`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(200, 0f, sheet)
        assertEquals(PullPanelMode.EXPANDED, next.mode)
    }

    @Test
    fun `high velocity dismisses even with large offset`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(300, 700f, sheet)
        assertEquals(PullPanelMode.DISMISSED, next.mode)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `offsetPx is a pixel scalar passed through intact`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(260, 0f, sheet)
        assertEquals(260, next.offsetPx)
    }

    @Test
    fun `settle argument order is offsetPx then velocity then sheet`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(180, 120f, sheet)
        // 180 < 锚点 200：落半屏停靠，offsetPx 取吸附后的锚点像素 200（不是拖拽中 180）。
        assertEquals(200, next.offsetPx)
        assertEquals(PullPanelMode.ANCHORED, next.mode)
    }

    @Test
    fun `host state positional order is offsetPx then mode`() {
        val state = PullPanelHostState(120, PullPanelMode.ANCHORED)
        assertEquals(120, state.offsetPx)
        assertEquals(PullPanelMode.ANCHORED, state.mode)
    }

    @Test
    fun `every sheet settle branch maps to a distinct panel mode`() {
        assertEquals(PullPanelMode.COLLAPSED, SheetSettle.COLLAPSED.toPullPanelMode())
        assertEquals(PullPanelMode.ANCHORED, SheetSettle.PARTIAL.toPullPanelMode())
        assertEquals(PullPanelMode.EXPANDED, SheetSettle.EXPANDED.toPullPanelMode())
        assertEquals(PullPanelMode.DISMISSED, SheetSettle.DISMISSED.toPullPanelMode())
    }

    @Test
    fun `velocity keeps px per sec positive downward scalar`() {
        val (panel, sheet) = fakePanel()
        val next = panel.settle(300, 600f, sheet)
        // 恰等于 600f 不算达标（严格大于），不进甩关分支
        assertEquals(PullPanelMode.EXPANDED, next.mode)
    }
}
