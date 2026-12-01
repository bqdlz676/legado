package io.legado.app.core.render

import io.legado.app.core.render.BrushWritingTimeline.BrushStrokeInput
import io.legado.app.core.render.BrushWritingTimeline.BrushTimelineBuildResult
import io.legado.app.core.render.BrushWritingTimeline.BrushTimelineState
import io.legado.app.core.render.BrushWritingTimeline.InsufficientReason
import io.legado.app.core.render.BrushWritingTimeline.PlaybackDirection
import io.legado.app.core.render.BrushWritingTimeline.RejectionReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 毛笔书写笔顺动画时间轴单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：按书写顺序编排起止时刻与笔间停顿；进度 ∈ [0,1] 越界夹取；顺写 / 倒放镜像；
 * 重播回到起笔首帧；零笔画、点数 <2、总时长 0、间隔为负、重复时间戳、非有限进度各有
 * 独立 sealed 分支；同输入两次编排逐帧相等。测试只写不跑，执行留 B 段云端 CI。
 */
class BrushWritingTimelineTest {

    /** 单笔夹具：[0.0, 1.0]，时长 1 秒。 */
    private fun singleInputs(): List<BrushStrokeInput> =
        listOf(BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 1.0))

    /** 两笔夹具：A [0.0,1.0]，停顿 0.5 秒，B [1.5,2.5]；整体时长 2.5 秒。 */
    private fun twoStrokeInputs(): List<BrushStrokeInput> =
        listOf(
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 1.0),
            BrushStrokeInput(pointCount = 4, profile = null, startSeconds = 1.5, endSeconds = 2.5),
        )

    private fun requireReady(result: BrushTimelineBuildResult): BuiltTimeline {
        assertTrue("应编排成功，实得 $result", result is BrushTimelineBuildResult.Ready)
        return (result as BrushTimelineBuildResult.Ready).timeline
    }

    private fun requireFrame(state: BrushTimelineState): BrushTimelineState.Frame {
        assertTrue("应落 Frame，实得 $state", state is BrushTimelineState.Frame)
        return state as BrushTimelineState.Frame
    }

    private fun requireRejected(result: BrushTimelineBuildResult): BrushTimelineState.Rejected {
        assertTrue("应落 Rejected，实得 $result", result is BrushTimelineBuildResult.Rejected)
        return (result as BrushTimelineBuildResult.Rejected).state
    }

    private fun requireInsufficient(result: BrushTimelineBuildResult): BrushTimelineState.InsufficientData {
        assertTrue("应落 InsufficientData，实得 $result", result is BrushTimelineBuildResult.InsufficientData)
        return (result as BrushTimelineBuildResult.InsufficientData).state
    }

    @Test
    fun `single stroke finishes at full progress`() {
        // 主路径：单笔写到进度 1，全部显形、笔画内进度 1、终态完成。
        val timeline = requireReady(BrushWritingTimeline.build(singleInputs()))
        val frame = requireFrame(timeline.frameAt(1.0))
        assertEquals("写完已显 1 笔", 1, frame.strokesShown)
        assertEquals("末笔内进度为 1", 1.0, frame.innerProgress, 1e-9)
        assertTrue("进度 1 应标记完成", frame.finished)
    }

    @Test
    fun `strokes appear in writing order`() {
        // 多笔按序：A 行笔中只显 A；进入 B 后两笔都在，已写完的 A 不消失。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))

        val duringA = requireFrame(timeline.frameAt(0.2))
        assertEquals("A 行笔中已显 1 笔", 1, duringA.strokesShown)
        assertEquals("A 内进度约半", 0.5, duringA.innerProgress, 1e-9)

        val duringB = requireFrame(timeline.frameAt(0.8))
        assertEquals("B 行笔中已显 2 笔", 2, duringB.strokesShown)
        assertEquals("B 内进度约半", 0.5, duringB.innerProgress, 1e-9)
    }

    @Test
    fun `inter stroke pause keeps prior stroke shown with zero inner progress`() {
        // 笔间停顿：A 已写完、B 未起笔；已显笔数保持 1，活动笔画内进度归 0，未完成。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        // 时刻 1.25 落在停顿区间 (1.0, 1.5)，归一化进度 1.25 / 2.5 = 0.5。
        val pausedGap = requireFrame(timeline.frameAt(0.5))
        assertEquals("停顿中已显 1 笔", 1, pausedGap.strokesShown)
        assertEquals("停顿中无活动笔画，内进度 0", 0.0, pausedGap.innerProgress, 1e-9)
        assertTrue("停顿中未完成", !pausedGap.finished)
    }

    @Test
    fun `mid progress reports half inner progress`() {
        // 进度中点：单笔轴上半程，笔画内进度恰为 0.5。
        val timeline = requireReady(BrushWritingTimeline.build(singleInputs()))
        val frame = requireFrame(timeline.frameAt(0.5))
        assertEquals("中点内进度 0.5", 0.5, frame.innerProgress, 1e-9)
        assertEquals("中点已显 1 笔", 1, frame.strokesShown)
    }

    @Test
    fun `progress zero shows no strokes and is unfinished`() {
        // 起点边界：t=0 首笔尚未起笔，已显 0、内进度 0、未完成。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        val frame = requireFrame(timeline.frameAt(0.0))
        assertEquals("起点已显 0 笔", 0, frame.strokesShown)
        assertEquals("起点内进度 0", 0.0, frame.innerProgress, 1e-9)
        assertTrue("起点未完成", !frame.finished)
    }

    @Test
    fun `progress one finishes all strokes`() {
        // 终点边界：t=1 两笔全部显形，内进度 1，完成态。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        val frame = requireFrame(timeline.frameAt(1.0))
        assertEquals("终点已显 2 笔", 2, frame.strokesShown)
        assertEquals("终点内进度 1", 1.0, frame.innerProgress, 1e-9)
        assertTrue("终点标记完成", frame.finished)
    }

    @Test
    fun `reverse playback mirrors progress across timeline`() {
        // 倒放：BACKWARD 进度 0 对应收笔时刻（全部已显），进度 1 对应起笔时刻（未落笔）。
        val timeline = requireReady(BrushWritingTimeline.build(singleInputs()))

        val reversedStart = requireFrame(
            timeline.frameAt(0.0, PlaybackDirection.BACKWARD),
        )
        assertTrue("倒放起点对应收笔，完成", reversedStart.finished)
        assertEquals("倒放起点已显 1 笔", 1, reversedStart.strokesShown)

        val reversedEnd = requireFrame(
            timeline.frameAt(1.0, PlaybackDirection.BACKWARD),
        )
        assertEquals("倒放终点对应起笔，已显 0 笔", 0, reversedEnd.strokesShown)
        assertEquals("倒放终点内进度 0", 0.0, reversedEnd.innerProgress, 1e-9)
    }

    @Test
    fun `replay resets to initial frame`() {
        // 重播：写完后回到起笔首帧，已显 / 内进度 / 完成态全部复位。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        requireFrame(timeline.frameAt(1.0))
        val replayed = requireFrame(timeline.replay())
        assertEquals("重播后已显 0 笔", 0, replayed.strokesShown)
        assertEquals("重播后内进度 0", 0.0, replayed.innerProgress, 1e-9)
        assertTrue("重播后未完成", !replayed.finished)
    }

    @Test
    fun `empty stroke list is insufficient data`() {
        // 边界·零笔画：无笔可编排，落 InsufficientData，不产出空轴兜底。
        val result = BrushWritingTimeline.build(emptyList())
        val insufficient = requireInsufficient(result)
        assertEquals(InsufficientReason.EMPTY_STROKES, insufficient.reason)
    }

    @Test
    fun `stroke with fewer than two points is insufficient data`() {
        // 边界·点数不足：单点无法成段，落 InsufficientData（与笔锋剖面单点口径一致）。
        val inputs = listOf(
            BrushStrokeInput(pointCount = 1, profile = null, startSeconds = 0.0, endSeconds = 1.0),
        )
        val insufficient = requireInsufficient(BrushWritingTimeline.build(inputs))
        assertEquals(InsufficientReason.POINT_COUNT_TOO_LOW, insufficient.reason)
    }

    @Test
    fun `zero total duration is rejected`() {
        // 边界·总时长 0：两笔挤在零时长阈值内，轴退化成点，落 Rejected。
        val inputs = listOf(
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 1e-10),
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 1e-10, endSeconds = 2e-10),
        )
        val rejected = requireRejected(BrushWritingTimeline.build(inputs))
        assertEquals(RejectionReason.ZERO_TOTAL_DURATION, rejected.reason)
    }

    @Test
    fun `out of range progress is clamped to endpoints`() {
        // 边界·进度越界：负值夹到 0、超 1 夹到 1，帧与端点逐值相等，不抛异常。
        val timeline = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))

        val below = requireFrame(timeline.frameAt(-0.2))
        val atZero = requireFrame(timeline.frameAt(0.0))
        assertEquals("负进度夹到起点已显笔数", atZero.strokesShown, below.strokesShown)
        assertEquals("负进度夹到起点内进度", atZero.innerProgress, below.innerProgress, 1e-9)

        val above = requireFrame(timeline.frameAt(1.4))
        val atOne = requireFrame(timeline.frameAt(1.0))
        assertEquals("超界进度夹到终点已显笔数", atOne.strokesShown, above.strokesShown)
        assertEquals("超界进度夹到终点内进度", atOne.innerProgress, above.innerProgress, 1e-9)
    }

    @Test
    fun `negative inter stroke gap is rejected`() {
        // 边界·间隔为负：下一笔起笔早于上一笔止笔，时间重叠，落 Rejected。
        val inputs = listOf(
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 1.0),
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.5, endSeconds = 1.5),
        )
        val rejected = requireRejected(BrushWritingTimeline.build(inputs))
        assertEquals(RejectionReason.NEGATIVE_GAP, rejected.reason)
    }

    @Test
    fun `duplicate timestamp is rejected`() {
        // 边界·重复时间戳：两笔共用同一时刻起笔，笔顺无法分列，落 Rejected。
        val inputs = listOf(
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 1.0),
            BrushStrokeInput(pointCount = 3, profile = null, startSeconds = 0.0, endSeconds = 2.0),
        )
        val rejected = requireRejected(BrushWritingTimeline.build(inputs))
        assertEquals(RejectionReason.DUPLICATE_TIMESTAMP, rejected.reason)
    }

    @Test
    fun `non finite progress is rejected`() {
        // 边界·非有限进度：NaN / ±Infinity 不能参与进度求解，落 Rejected。
        val timeline = requireReady(BrushWritingTimeline.build(singleInputs()))
        val rejected = timeline.frameAt(Double.NaN)
        assertTrue("非有限进度应落 Rejected，实得 $rejected", rejected is BrushTimelineState.Rejected)
        assertEquals(
            RejectionReason.NON_FINITE_PROGRESS,
            (rejected as BrushTimelineState.Rejected).reason,
        )
    }

    @Test
    fun `two builds with same inputs produce equal frames`() {
        // 确定性：同输入两次编排，同一进度的帧快照逐值相等（无时钟、无随机源）。
        val first = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        val second = requireReady(BrushWritingTimeline.build(twoStrokeInputs()))
        val frameA = requireFrame(first.frameAt(0.33))
        val frameB = requireFrame(second.frameAt(0.33))
        assertEquals("两次编排已显笔数相等", frameA.strokesShown, frameB.strokesShown)
        assertEquals("两次编排内进度相等", frameA.innerProgress, frameB.innerProgress, 1e-9)
        assertEquals("两次编排完成态相等", frameA.finished, frameB.finished)
    }

    @Test
    fun `pause clamps progress and holds it`() {
        // 暂停：进度夹取到 [0,1] 并原样回读；暂停不改写时间轴状态。
        val timeline = requireReady(BrushWritingTimeline.build(singleInputs()))
        val paused = timeline.pause(0.7)
        assertTrue("应落 Paused，实得 $paused", paused is BrushTimelineState.Paused)
        assertEquals("暂停进度回读", 0.7, (paused as BrushTimelineState.Paused).at, 1e-9)

        val clampedHigh = timeline.pause(2.0) as BrushTimelineState.Paused
        assertEquals("超界暂停夹到 1", 1.0, clampedHigh.at, 1e-9)
        val clampedLow = timeline.pause(-1.0) as BrushTimelineState.Paused
        assertEquals("负暂停夹到 0", 0.0, clampedLow.at, 1e-9)
    }
}
