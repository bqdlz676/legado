package io.legado.app.core.gesture

import io.legado.app.core.gesture.PageTurnGestureClassifier.Axis
import io.legado.app.core.gesture.PageTurnGestureClassifier.GestureOutcome
import io.legado.app.core.gesture.PageTurnGestureClassifier.TouchEvent
import io.legado.app.core.gesture.PageTurnGestureClassifier.TouchPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageTurnGestureClassifier] 翻页手势判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：长按先于滑动先于轻点；横向左滑下一页、右滑上一页，纵向滑
 * 归未过阈；空 / 倒流 / NaN / 未闭合 / 屏宽非法 / 超量各落独立 sealed 分支。每条
 * 用例标注「改坏哪条生产规则会让它红」。位移 / 速度一律用 delta 断言，不断字符串。
 */
class PageTurnGestureClassifierTest {

    private val width = 300.0

    /** 拼一个采样；相位、坐标、时刻显式传入，不读系统时钟。 */
    private fun ev(phase: TouchPhase, x: Double, y: Double, t: Long): TouchEvent =
        TouchEvent(phase = phase, x = x, y = y, timestampMillis = t)

    /** 左滑达距离阈值 → 下一页；改坏横向方向口径（左右对调）或距离阈值即红。 */
    @Test
    fun nextPage_leftSwipeBeyondDistance() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 50.0, 0L),
            ev(TouchPhase.MOVE, 70.0, 50.0, 40L),
            ev(TouchPhase.UP, 30.0, 50.0, 80L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.NextPage)
        val residue = (outcome as GestureOutcome.NextPage).residue
        assertEquals(-70.0, residue.displacementX, 0.01)
        assertEquals(0.0, residue.displacementY, 0.01)
        assertEquals(70.0, residue.distance, 0.01)
        assertEquals(70.0 / 80.0, residue.velocityPxPerMs, 0.01)
        assertEquals(Axis.HORIZONTAL, residue.mainAxis)
    }

    /** 右滑达距离阈值 → 上一页；改坏方向符号即红。 */
    @Test
    fun prevPage_rightSwipeBeyondDistance() {
        val events = listOf(
            ev(TouchPhase.DOWN, 30.0, 50.0, 0L),
            ev(TouchPhase.UP, 100.0, 50.0, 80L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.PrevPage)
        val residue = (outcome as GestureOutcome.PrevPage).residue
        assertEquals(70.0, residue.displacementX, 0.01)
        assertEquals(70.0, residue.distance, 0.01)
        assertEquals(Axis.HORIZONTAL, residue.mainAxis)
    }

    /** 轻点左 1/3：落点 x=52 < 100；改坏分区口径即红。 */
    @Test
    fun tapLeft_zone() {
        val events = listOf(
            ev(TouchPhase.DOWN, 50.0, 100.0, 0L),
            ev(TouchPhase.UP, 52.0, 101.0, 30L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.TapLeft)
        val tap = outcome as GestureOutcome.TapLeft
        assertEquals(52.0, tap.tapX, 0.01)
        assertEquals(101.0, tap.tapY, 0.01)
        assertTrue(tap.residue.distance < PageTurnGestureClassifier.TAP_MAX_TOLERANCE_PX)
    }

    /** 轻点中区：左分界点 x=100 归中（中点归中口径）；把分界判成左区即红。 */
    @Test
    fun tapCenter_leftBoundaryBelongsToCenter() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 100.0, 0L),
            ev(TouchPhase.UP, 100.0, 100.0, 20L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.TapCenter)
        val tap = outcome as GestureOutcome.TapCenter
        assertEquals(100.0, tap.tapX, 0.01)
    }

    /** 轻点右 1/3：落点 x=250 > 200；改坏右界口径即红。 */
    @Test
    fun tapRight_zone() {
        val events = listOf(
            ev(TouchPhase.DOWN, 250.0, 100.0, 0L),
            ev(TouchPhase.UP, 248.0, 99.0, 30L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.TapRight)
        val tap = outcome as GestureOutcome.TapRight
        assertEquals(248.0, tap.tapX, 0.01)
    }

    /** 轻点中区：右分界点 x=200 归中（右中点归中口径）；把分界判成右区即红。 */
    @Test
    fun tapCenter_rightBoundaryBelongsToCenter() {
        val events = listOf(
            ev(TouchPhase.DOWN, 200.0, 100.0, 0L),
            ev(TouchPhase.UP, 200.0, 100.0, 20L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.TapCenter)
        val tap = outcome as GestureOutcome.TapCenter
        assertEquals(200.0, tap.tapX, 0.01)
    }

    /** 屏宽非有限（NaN）→ 入参非法态；屏宽不存在时三分区无从切。 */
    @Test
    fun invalidInput_nanWidth() {
        val events = listOf(ev(TouchPhase.DOWN, 1.0, 1.0, 0L))
        val outcome = PageTurnGestureClassifier.classify(events, Double.NaN)
        assertTrue(outcome is GestureOutcome.InvalidInput)
    }

    /** 长按：时长 450ms ≥ 400ms 且全程贴住起点；改坏长按位移容差即红。 */
    @Test
    fun longPress_heldStillBeyondDuration() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 100.0, 0L),
            ev(TouchPhase.MOVE, 101.0, 100.0, 200L),
            ev(TouchPhase.MOVE, 100.0, 101.0, 400L),
            ev(TouchPhase.UP, 100.0, 100.0, 450L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.LongPress)
        val residue = (outcome as GestureOutcome.LongPress).residue
        assertEquals(450L, residue.durationMillis)
        assertTrue(residue.distance < PageTurnGestureClassifier.LONG_PRESS_MAX_MOVEMENT_PX)
    }

    /** 拖拽未过阈（横向）：位移 25px，距离不足滑动阈值、速度不足速度阈值；改坏阈值口径会误判翻页。 */
    @Test
    fun dragBelowThreshold_shortHorizontalDrag() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 100.0, 0L),
            ev(TouchPhase.UP, 125.0, 100.0, 200L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.DragBelowThreshold)
        val drag = outcome as GestureOutcome.DragBelowThreshold
        assertEquals(Axis.HORIZONTAL, drag.mainAxis)
        assertEquals(25.0, drag.residue.distance, 0.01)
        assertTrue(drag.residue.distance < PageTurnGestureClassifier.SWIPE_MIN_DISTANCE_PX)
        assertTrue(drag.residue.velocityPxPerMs < PageTurnGestureClassifier.SWIPE_MIN_VELOCITY_PX_PER_MS)
    }

    /** 系统取消：序列含 CANCEL 相位 → 取消态，不再翻页 / 轻点；改坏取消闸顺序即红。 */
    @Test
    fun cancelled_systemCancelPhase() {
        val events = listOf(
            ev(TouchPhase.DOWN, 10.0, 10.0, 0L),
            ev(TouchPhase.MOVE, 20.0, 20.0, 10L),
            ev(TouchPhase.CANCEL, 20.0, 20.0, 10L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.Cancelled)
        val cancelled = outcome as GestureOutcome.Cancelled
        assertTrue(cancelled.reason.contains("取消"))
        assertEquals(3, cancelled.residue.eventCount)
    }

    /** 时间戳倒流：后采样时刻早于前采样 → 独立倒流态并留两刻值。 */
    @Test
    fun timestampReversed_detected() {
        val events = listOf(
            ev(TouchPhase.DOWN, 0.0, 0.0, 100L),
            ev(TouchPhase.MOVE, 1.0, 1.0, 50L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.TimestampReversed)
        val reversed = outcome as GestureOutcome.TimestampReversed
        assertEquals(1, reversed.index)
        assertEquals(100L, reversed.prevMillis)
        assertEquals(50L, reversed.timestampMillis)
    }

    /** 坐标 NaN → 非有限态，定位首个坏采样下标；放行进几何计算会产出 NaN 位移。 */
    @Test
    fun coordinateNonFinite_nanDetected() {
        val events = listOf(
            ev(TouchPhase.DOWN, Double.NaN, 0.0, 0L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.CoordinateNonFinite)
        val bad = outcome as GestureOutcome.CoordinateNonFinite
        assertEquals(0, bad.index)
        assertTrue(bad.reason.contains("非有限"))
    }

    /** 空序列 → 空态，不猜默认轻点；改坏空闸会拿空列表算位移。 */
    @Test
    fun emptySequence_rejected() {
        val outcome = PageTurnGestureClassifier.classify(emptyList(), width)
        assertTrue(outcome is GestureOutcome.EmptySequence)
    }

    /** 只有按下没有抬起 → 未闭合态，留已采几何量；改坏闭合闸会把进行中的手势判成轻点。 */
    @Test
    fun incompleteSequence_pressOnly() {
        val events = listOf(
            ev(TouchPhase.DOWN, 10.0, 10.0, 0L),
            ev(TouchPhase.MOVE, 12.0, 10.0, 20L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.IncompleteSequence)
        val incomplete = outcome as GestureOutcome.IncompleteSequence
        assertTrue(incomplete.reason.contains("抬起"))
        assertEquals(2, incomplete.residue.eventCount)
    }

    /** 屏宽 ≤ 0 → 入参非法态；屏宽不存在时三分区无从切，先于序列检查拒入。 */
    @Test
    fun invalidInput_zeroWidth() {
        val events = listOf(ev(TouchPhase.DOWN, 1.0, 1.0, 0L))
        val outcome = PageTurnGestureClassifier.classify(events, 0.0)
        assertTrue(outcome is GestureOutcome.InvalidInput)
        assertTrue((outcome as GestureOutcome.InvalidInput).reason.contains("屏宽"))
    }

    /** 事件超量（513 > 512）→ 超量态，记实际条数与上限；静默截断会丢脏序列留痕。 */
    @Test
    fun eventOverflow_tooManyEvents() {
        val events = List(PageTurnGestureClassifier.MAX_EVENTS + 1) { i ->
            ev(TouchPhase.DOWN, i.toDouble(), 0.0, i.toLong())
        }
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.EventOverflow)
        val overflow = outcome as GestureOutcome.EventOverflow
        assertEquals(PageTurnGestureClassifier.MAX_EVENTS + 1, overflow.count)
        assertEquals(PageTurnGestureClassifier.MAX_EVENTS, overflow.maxAllowed)
    }

    /** 确定性：同输入两次调用结论与留痕逐字段相等；引入时钟 / 随机数即红。 */
    @Test
    fun determinism_sameInputSameOutcome() {
        val events = listOf(
            ev(TouchPhase.DOWN, 60.0, 80.0, 0L),
            ev(TouchPhase.MOVE, 30.0, 80.0, 40L),
            ev(TouchPhase.UP, 10.0, 80.0, 80L),
        )
        val first = PageTurnGestureClassifier.classify(events, width)
        val second = PageTurnGestureClassifier.classify(events, width)
        assertEquals(first, second)
    }

    /** 纵向滑达距离阈值 → 未过阈并注明主纵；把纵向滑判成翻页即红。 */
    @Test
    fun verticalSwipe_fallsBackToDragBelowThreshold() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 50.0, 0L),
            ev(TouchPhase.UP, 100.0, 120.0, 80L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome is GestureOutcome.DragBelowThreshold)
        val drag = outcome as GestureOutcome.DragBelowThreshold
        assertEquals(Axis.VERTICAL, drag.mainAxis)
        assertEquals(70.0, drag.residue.distance, 0.01)
        assertEquals(0.0, drag.residue.displacementX, 0.01)
        assertEquals(70.0, drag.residue.displacementY, 0.01)
    }

    /** 按住够久但挪开超过长按容差 → 不构成长按；落入未过阈，证明长按判定先卡位移。 */
    @Test
    fun longPressRejectedWhenMovedBeyondTolerance() {
        val events = listOf(
            ev(TouchPhase.DOWN, 100.0, 100.0, 0L),
            ev(TouchPhase.UP, 130.0, 100.0, 450L),
        )
        val outcome = PageTurnGestureClassifier.classify(events, width)
        assertTrue(outcome !is GestureOutcome.LongPress)
        assertTrue(outcome is GestureOutcome.DragBelowThreshold)
        val drag = outcome as GestureOutcome.DragBelowThreshold
        assertEquals(Axis.HORIZONTAL, drag.mainAxis)
        assertEquals(30.0, drag.residue.distance, 0.01)
    }
}
