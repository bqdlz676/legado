package io.legado.app.core.a2.gesture2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势识别/裁决/统计单测：锁定四型阈值口径、仍按与非法标记、双击合成时序、
 * 裁决优先级与并列兜底、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Gesture2Test {

    @Test
    fun `short still touch classified as tap`() {
        // 断言①：位移在抖动阈内、时长在点击阈内，命中 TAP 候选。
        val rec = Recognize.classify(displacement = 5.0, durationMs = 120.0)
        assertEquals(listOf(GestureType.TAP), rec.candidates)
        assertFalse(rec.still)
        assertFalse(rec.invalid)
    }

    @Test
    fun `held in place long classified as long press`() {
        // 断言②：时长超长按阈、位移仍在抖动阈内，命中 LONG_PRESS；时长已超点击阈，不混 TAP。
        val rec = Recognize.classify(displacement = 3.0, durationMs = 500.0)
        assertEquals(listOf(GestureType.LONG_PRESS), rec.candidates)
    }

    @Test
    fun `large movement classified as slide`() {
        // 断言③：位移越滑动阈，命中 SLIDE；位移已出抖动阈，不混 TAP。
        val rec = Recognize.classify(displacement = 40.0, durationMs = 100.0)
        assertEquals(listOf(GestureType.SLIDE), rec.candidates)
    }

    @Test
    fun `zero displacement past still threshold marked still`() {
        // 断言④：位移恒为零且超时，标 still，不进长按候选。
        val rec = Recognize.classify(displacement = 0.0, durationMs = 600.0)
        assertTrue(rec.still)
        assertTrue(rec.candidates.isEmpty())
        assertFalse(rec.invalid)
    }

    @Test
    fun `negative duration marked invalid`() {
        // 断言⑤：负时长属非法输入，标 invalid 且不出候选。
        val rec = Recognize.classify(displacement = 5.0, durationMs = -1.0)
        assertTrue(rec.invalid)
        assertTrue(rec.candidates.isEmpty())
    }

    @Test
    fun `negative displacement marked invalid`() {
        // 断言⑥：负位移属非法输入，标 invalid。
        val rec = Recognize.classify(displacement = -2.0, durationMs = 100.0)
        assertTrue(rec.invalid)
    }

    @Test
    fun `event displacement computed from endpoints`() {
        // 断言⑦：事件端点差取直线位移，时长与事件口径一致。
        val event = GestureEvent(0.0, 0.0, 3.0, 4.0, 120.0)
        assertEquals(5.0, event.displacement, 1e-9)
        val rec = Recognize.classify(event)
        assertEquals(listOf(GestureType.TAP), rec.candidates)
    }

    @Test
    fun `veto resolves slide over long press`() {
        // 断言⑧：滑动几何信号优先于长按时长信号，唯一胜出 SLIDE，标 resolved。
        val veto = Veto.arbitrate(listOf(GestureType.LONG_PRESS, GestureType.SLIDE))
        assertTrue(veto is VetoOutcome.Resolved)
        assertEquals(GestureType.SLIDE, (veto as VetoOutcome.Resolved).winner)
    }

    @Test
    fun `veto tap ranks below double tap`() {
        // 断言⑨：时序合成的双击优先于纯点击，DOUBLE_TAP 胜出。
        val veto = Veto.arbitrate(listOf(GestureType.TAP, GestureType.DOUBLE_TAP))
        assertEquals(GestureType.DOUBLE_TAP, (veto as VetoOutcome.Resolved).winner)
    }

    @Test
    fun `veto empty candidates returns tie`() {
        // 断言⑩：无候选无可胜者，走 Tie 兜底，交上层未分类支路。
        val veto = Veto.arbitrate(emptyList())
        assertTrue(veto is VetoOutcome.Tie)
        assertTrue((veto as VetoOutcome.Tie).candidates.isEmpty())
    }

    @Test
    fun `tracker synthesizes double tap within gap`() {
        // 断言⑪：第二次点落在间隔窗与位移窗内，合成 DOUBLE_TAP。
        val tracker = DoubleTapTracker()
        assertEquals(GestureType.TAP, tracker.noteTap(0.0, 10.0, 10.0))
        assertEquals(GestureType.DOUBLE_TAP, tracker.noteTap(200.0, 11.0, 9.0))
    }

    @Test
    fun `tracker second tap outside gap stays tap and keeps last`() {
        // 断言⑫：超间隔窗不算双击，第二次仍记 TAP，并刷新上一次落点。
        val tracker = DoubleTapTracker()
        tracker.noteTap(0.0, 10.0, 10.0)
        assertEquals(GestureType.TAP, tracker.noteTap(500.0, 10.0, 10.0))
        // 第二次落窗内且同位，按 KDoc「间隔窗 + 位移窗内合成双击」合成 DOUBLE_TAP。
        assertEquals(GestureType.DOUBLE_TAP, tracker.noteTap(600.0, 10.0, 10.0))
    }

    @Test
    fun `tracker reset drops stale last tap`() {
        // 断言⑬：打断后 reset，旧点不与新点误合成双击。
        val tracker = DoubleTapTracker()
        tracker.noteTap(0.0, 10.0, 10.0)
        tracker.reset()
        assertEquals(GestureType.TAP, tracker.noteTap(100.0, 10.0, 10.0))
    }

    @Test
    fun `stats count recognized types veto outcomes and specials`() {
        // 断言⑭：识别各型、裁决 resolved/tie、still/invalid 分路入账，快照对账一致。
        val recorder = GestureStatsRecorder()
        recorder.addRecognition(Recognize.classify(5.0, 120.0))
        recorder.addRecognition(Recognize.classify(0.0, 600.0))
        recorder.addRecognition(Recognize.classify(-1.0, -1.0))
        recorder.addVeto(VetoOutcome.Resolved(GestureType.SLIDE))
        recorder.addVeto(VetoOutcome.Tie(emptyList()))
        recorder.addDoubleTap()
        val stats = recorder.snapshot()
        assertEquals(3, stats.recognizeCount)
        assertEquals(1, stats.tapCount)
        assertEquals(1, stats.stillCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.resolvedCount)
        assertEquals(1, stats.tieCount)
        assertEquals(1, stats.doubleTapCount)
    }

    @Test
    fun `stats empty baseline all zero`() {
        // 断言⑮：空基线归零，无事件时不残留任何计数。
        val stats = GestureStats.Empty
        assertEquals(0, stats.recognizeCount)
        assertEquals(0, stats.resolvedCount)
        assertEquals(0, stats.tieCount)
        assertEquals(0, stats.invalidCount)
    }
}
