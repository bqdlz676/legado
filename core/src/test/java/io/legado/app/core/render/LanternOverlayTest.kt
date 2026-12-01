package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书页灯箱与遮罩提示层契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：单 / 双挖孔几何与圆角半径原样落快照；羽化、压暗、提亮参数按区间保留；
 * 入场进度 0 → 1、退场进度 1 → 0；气泡四向按可用空间避让贴边挖孔；越界挖孔夹回页内；
 * 空挖孔、负羽化、时长 0、强度越界、缓动未知、非有限值、整体在页外各有独立边界态；
 * 同输入两次求解逐项相等。
 */
class LanternOverlayTest {

    private fun cutout(
        left: Double,
        top: Double,
        right: Double,
        bottom: Double,
        cornerRadiusDp: Double = 0.0,
    ) = LanternOverlayContract.Cutout(
        rect = LanternOverlayContract.LanternRect(left, top, right, bottom),
        cornerRadiusDp = cornerRadiusDp,
    )

    private fun plan(
        pageWidth: Double = 800.0,
        pageHeight: Double = 1200.0,
        cutouts: List<LanternOverlayContract.Cutout> = listOf(cutout(300.0, 500.0, 500.0, 700.0)),
        featherRadiusDp: Double = 10.0,
        dimStrength: Double = 0.55,
        liftGain: Double = 0.18,
        enterDurationMs: Double = 320.0,
        exitDurationMs: Double = 220.0,
        enterEasing: LanternOverlayContract.Easing? = LanternOverlayContract.Easing.EASE_IN_OUT,
        exitEasing: LanternOverlayContract.Easing? = LanternOverlayContract.Easing.EASE_IN_OUT,
        bubbles: List<LanternOverlayContract.BubbleSpec> = emptyList(),
    ) = LanternOverlayContract.Contract.plan(
        pageWidth,
        pageHeight,
        cutouts,
        featherRadiusDp,
        dimStrength,
        liftGain,
        enterDurationMs,
        exitDurationMs,
        enterEasing,
        exitEasing,
        bubbles,
    )

    private fun requireOverlaid(outcome: LanternOverlayContract.LanternOverlayOutcome):
        LanternOverlayContract.LanternOverlayOutcome.Overlaid {
        assertTrue("应求解成功，实得 $outcome",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Overlaid)
        return outcome as LanternOverlayContract.LanternOverlayOutcome.Overlaid
    }

    @Test
    fun `single cutout geometry is preserved in overlay`() {
        // 单挖孔：矩形四边界原样落快照，顺序不下移、不缩放。
        val overlaid = requireOverlaid(plan())
        val rect = overlaid.overlay.cutouts.single().rect
        assertEquals("左边原样保留", 300.0, rect.left, 1e-9)
        assertEquals("上边原样保留", 500.0, rect.top, 1e-9)
        assertEquals("右边原样保留", 500.0, rect.right, 1e-9)
        assertEquals("下边原样保留", 700.0, rect.bottom, 1e-9)
    }

    @Test
    fun `two cutouts are preserved in input order`() {
        // 两挖孔：清单顺序与输入逐项一致，不按位置重排。
        val inputs = listOf(
            cutout(60.0, 120.0, 220.0, 260.0),
            cutout(560.0, 800.0, 740.0, 960.0),
        )
        val overlaid = requireOverlaid(plan(cutouts = inputs))
        assertEquals("挖孔数为 2", 2, overlaid.overlay.cutouts.size)
        assertEquals("第一挖孔左边", 60.0, overlaid.overlay.cutouts[0].rect.left, 1e-9)
        assertEquals("第二挖孔右边", 740.0, overlaid.overlay.cutouts[1].rect.right, 1e-9)
    }

    @Test
    fun `rounded rectangle corner radius is retained`() {
        // 圆角矩形：半径 >0 原样保留；直角矩形半径 0 同样保留，不被改成默认圆角。
        val rounded = requireOverlaid(
            plan(cutouts = listOf(cutout(300.0, 500.0, 500.0, 700.0, cornerRadiusDp = 24.0))),
        )
        assertEquals("圆角半径保留", 24.0, rounded.overlay.cutouts.single().cornerRadiusDp, 1e-9)
        val square = requireOverlaid(plan())
        assertEquals("直角矩形半径为 0", 0.0, square.overlay.cutouts.single().cornerRadiusDp, 1e-9)
    }

    @Test
    fun `feather radius zero is accepted and retained`() {
        // 羽化半径 0 = 硬边挖孔，是合法值；负值才拒入。
        val overlaid = requireOverlaid(plan(featherRadiusDp = 0.0))
        assertEquals("羽化半径 0 保留", 0.0, overlaid.overlay.featherRadiusDp, 1e-9)
    }

    @Test
    fun `dim strength retained at closed bounds`() {
        // 压暗强度：0 与 1 两个闭区间端点都合法，原样落快照。
        val off = requireOverlaid(plan(dimStrength = 0.0))
        val full = requireOverlaid(plan(dimStrength = 1.0))
        assertEquals("压暗 0 保留", 0.0, off.overlay.dimStrength, 1e-9)
        assertEquals("压暗 1 保留", 1.0, full.overlay.dimStrength, 1e-9)
    }

    @Test
    fun `lift gain inside cutout is retained`() {
        // 挖孔内提亮增益：参数原样落快照，不在内核里折算成压暗强度。
        val overlaid = requireOverlaid(plan(liftGain = 0.30))
        assertEquals("提亮增益保留", 0.30, overlaid.overlay.liftGain, 1e-9)
    }

    @Test
    fun `enter easing samples from zero to one`() {
        // 入场采样：t=0 进度 0，t=时长进度 1；缓入缓出中点进度 ≈ 0.5。
        val overlaid = requireOverlaid(plan(enterDurationMs = 320.0))
        val overlay = overlaid.overlay
        val start = LanternOverlayContract.Contract.sampleProgress(
            overlay, LanternOverlayContract.AnimationPhase.ENTER, 0.0,
        )
        val middle = LanternOverlayContract.Contract.sampleProgress(
            overlay, LanternOverlayContract.AnimationPhase.ENTER, 160.0,
        )
        val end = LanternOverlayContract.Contract.sampleProgress(
            overlay, LanternOverlayContract.AnimationPhase.ENTER, 320.0,
        )
        assertEquals("入场起点进度 0", 0.0, start, 1e-9)
        assertEquals("入场中点进度 ≈ 0.5", 0.5, middle, 1e-9)
        assertEquals("入场终点进度 1", 1.0, end, 1e-9)
    }

    @Test
    fun `exit easing samples from one to zero`() {
        // 退场采样：t=0 进度 1，t=时长进度 0；退场曲线反相，不与入场同向。
        val overlaid = requireOverlaid(plan(exitDurationMs = 220.0))
        val overlay = overlaid.overlay
        val start = LanternOverlayContract.Contract.sampleProgress(
            overlay, LanternOverlayContract.AnimationPhase.EXIT, 0.0,
        )
        val end = LanternOverlayContract.Contract.sampleProgress(
            overlay, LanternOverlayContract.AnimationPhase.EXIT, 220.0,
        )
        assertEquals("退场起点进度 1", 1.0, start, 1e-9)
        assertEquals("退场终点进度 0", 0.0, end, 1e-9)
    }

    @Test
    fun `bubble chooses available side in four directions`() {
        // 四向避让：贴上边落下方，贴下边落上方，贴左边落右方，贴右边落左方。
        val bubble = LanternOverlayContract.BubbleSpec(160.0, 80.0)

        val top = requireOverlaid(
            plan(cutouts = listOf(cutout(300.0, 40.0, 500.0, 160.0)),
                bubbles = listOf(bubble)),
        )
        assertEquals("贴上边 → 气泡在下方",
            LanternOverlayContract.BubbleDirection.DOWN, top.anchors.single().direction)

        val bottom = requireOverlaid(
            plan(cutouts = listOf(cutout(300.0, 1040.0, 500.0, 1160.0)),
                bubbles = listOf(bubble)),
        )
        assertEquals("贴下边 → 气泡在上方",
            LanternOverlayContract.BubbleDirection.UP, bottom.anchors.single().direction)

        val left = requireOverlaid(
            plan(cutouts = listOf(cutout(40.0, 500.0, 160.0, 700.0)),
                bubbles = listOf(bubble)),
        )
        assertEquals("贴左边 → 气泡在右方",
            LanternOverlayContract.BubbleDirection.RIGHT, left.anchors.single().direction)

        val right = requireOverlaid(
            plan(cutouts = listOf(cutout(640.0, 500.0, 760.0, 700.0)),
                bubbles = listOf(bubble)),
        )
        assertEquals("贴右边 → 气泡在左方",
            LanternOverlayContract.BubbleDirection.LEFT, right.anchors.single().direction)
    }

    @Test
    fun `out of bounds cutout is clamped into page`() {
        // 越界夹取：左边 / 上边越出页外，压回 [0, 页宽] × [0, 页高]，落 Clamped 带理由。
        val outcome = plan(cutouts = listOf(cutout(-50.0, 100.0, 200.0, 300.0)))
        assertTrue("越界挖孔应落 Clamped",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Clamped)
        val clamped = outcome as LanternOverlayContract.LanternOverlayOutcome.Clamped
        assertEquals("夹回后左边 = 0", 0.0, clamped.overlay.cutouts.single().rect.left, 1e-9)
        assertEquals("夹回后右边保留 200", 200.0, clamped.overlay.cutouts.single().rect.right, 1e-9)
        assertTrue("理由须点明越界夹取", clamped.reason.contains("越出页边界"))
    }

    @Test
    fun `empty cutout list is rejected`() {
        // 挖孔空拒绝：没有聚焦对象，不补全屏挖孔兜底，落 Unsupported。
        val outcome = plan(cutouts = emptyList())
        assertTrue("空挖孔应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明挖孔为空", rejected.reason.contains("挖孔"))
    }

    @Test
    fun `negative feather radius is rejected`() {
        // 羽化负拒绝：负半径无扩散语义，不就近夹到 0，落 Unsupported。
        val outcome = plan(featherRadiusDp = -1.0)
        assertTrue("负羽化半径应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明羽化半径", rejected.reason.contains("羽化"))
    }

    @Test
    fun `zero enter duration is rejected`() {
        // 时长 0 拒绝：0ms 构不成入场轨迹，不按默认时长兜底，落 Unsupported。
        val outcome = plan(enterDurationMs = 0.0)
        assertTrue("入场时长 0 应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明入场时长", rejected.reason.contains("入场时长"))
    }

    @Test
    fun `dim strength out of range is rejected`() {
        // 压暗越界：1.5 超出 [0, 1] 闭区间，拒入而不夹取到端点。
        val outcome = plan(dimStrength = 1.5)
        assertTrue("压暗越界应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明压暗强度", rejected.reason.contains("压暗强度"))
    }

    @Test
    fun `negative lift gain is rejected`() {
        // 提亮越界：-0.2 为负增益，落 Unsupported，不夹到 0。
        val outcome = plan(liftGain = -0.2)
        assertTrue("负提亮增益应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明提亮增益", rejected.reason.contains("提亮增益"))
    }

    @Test
    fun `non finite input yields insufficient data`() {
        // 非有限：NaN / ±Infinity 沿几何链污染结果，落 InsufficientData，不抛异常。
        val nanDim = plan(dimStrength = Double.NaN)
        val infFeather = plan(featherRadiusDp = Double.POSITIVE_INFINITY)
        assertTrue("压暗为 NaN 应落 InsufficientData",
            nanDim is LanternOverlayContract.LanternOverlayOutcome.InsufficientData)
        assertTrue("羽化 +Infinity 应落 InsufficientData",
            infFeather is LanternOverlayContract.LanternOverlayOutcome.InsufficientData)
    }

    @Test
    fun `unknown easing is rejected`() {
        // 缓动未知：null 不就近取线性兜底，落 Unsupported，须上层显式传枚举。
        val outcome = plan(enterEasing = null)
        assertTrue("入场缓动未知应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明缓动", rejected.reason.contains("缓动"))
    }

    @Test
    fun `bubble overflowing page edge is clamped to margin`() {
        // 贴边夹取：气泡宽过单侧余量，落位后压回页内边距，clampedToMargin 如实标 true。
        val bubble = LanternOverlayContract.BubbleSpec(700.0, 100.0)
        val overlaid = requireOverlaid(
            plan(cutouts = listOf(cutout(700.0, 500.0, 760.0, 700.0)),
                bubbles = listOf(bubble)),
        )
        val anchor = overlaid.anchors.single()
        assertTrue("气泡应被压回页内边距", anchor.clampedToMargin)
        assertEquals("气泡右边不越页内边距",
            800.0 - LanternOverlayContract.Contract.PAGE_MARGIN_DP,
            anchor.bubbleRect.right, 1e-9)
        assertTrue("气泡左边不小于页内边距",
            anchor.bubbleRect.left >= LanternOverlayContract.Contract.PAGE_MARGIN_DP - 1e-9)
    }

    @Test
    fun `cutout fully outside page is rejected after clamp`() {
        // 整体在页外：夹取后面积为 0，不再记 Clamped，落 Unsupported。
        val outcome = plan(cutouts = listOf(cutout(900.0, 1300.0, 950.0, 1350.0)))
        assertTrue("整体在页外应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明页外 / 面积为 0", rejected.reason.contains("页外"))
    }

    @Test
    fun `bubble count mismatch is rejected`() {
        // 气泡配对：两个挖孔只给一个气泡尺寸，落 Unsupported，不擅自省略气泡。
        val outcome = plan(
            cutouts = listOf(cutout(60.0, 120.0, 220.0, 260.0), cutout(560.0, 800.0, 740.0, 960.0)),
            bubbles = listOf(LanternOverlayContract.BubbleSpec(160.0, 80.0)),
        )
        assertTrue("气泡数不配对应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明不配对", rejected.reason.contains("不配对"))
    }

    @Test
    fun `repeated plan is deterministic`() {
        // 确定性：纯函数同输入两次求解，快照与气泡落位逐项相等。
        val first = requireOverlaid(
            plan(bubbles = listOf(LanternOverlayContract.BubbleSpec(160.0, 80.0))),
        )
        val second = requireOverlaid(
            plan(bubbles = listOf(LanternOverlayContract.BubbleSpec(160.0, 80.0))),
        )
        assertEquals("两次遮罩快照逐项相等", first.overlay, second.overlay)
        assertEquals("两次气泡落位逐项相等", first.anchors, second.anchors)
    }

    @Test
    fun `zero page size is rejected`() {
        // 页幅 0：没有可遮罩区域，不夹取到最小页幅兜底。
        val outcome = plan(pageWidth = 0.0, pageHeight = 1200.0)
        assertTrue("页宽 0 应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertTrue("理由须点明页幅", rejected.reason.contains("页幅"))
    }

    @Test
    fun `degenerate cutout rectangle is rejected`() {
        // 退化矩形：宽 0 的挖孔无法成型，落 Unsupported，不夹取到最小边长。
        val outcome = plan(cutouts = listOf(cutout(300.0, 500.0, 300.0, 700.0)))
        assertTrue("退化挖孔应落 Unsupported",
            outcome is LanternOverlayContract.LanternOverlayOutcome.Unsupported)
        val rejected = outcome as LanternOverlayContract.LanternOverlayOutcome.Unsupported
        assertFalse("理由不得为空", rejected.reason.isEmpty())
    }
}
