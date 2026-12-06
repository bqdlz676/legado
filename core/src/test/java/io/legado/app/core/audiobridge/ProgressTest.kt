package io.legado.app.core.audiobridge

import io.legado.app.core.audiobridge.progress.BridgeProgress
import io.legado.app.core.audiobridge.progress.ProgressBridge
import io.legado.app.core.audiobridge.progress.ProgressSegment
import io.legado.app.core.audiobridge.progress.ProgressVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressBridge] 朗读进度桥单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：空队列 0 进度不崩、句号 / 段号换算、跨句跳转、越界钳制、
 * 坐标命中与未命中；每条用例标注改坏哪条会红。
 */
class ProgressTest {

    /** 夹具快捷构造段；charOffset 占位 0。 */
    private fun seg(chapter: Int, sentence: Int, label: String) =
        ProgressSegment(chapter, sentence, 0, label)

    private fun three(): List<ProgressSegment> = listOf(
        seg(0, 0, "甲"),
        seg(0, 1, "乙"),
        seg(1, 0, "丙"),
    )

    @Test
    fun `空队列快照回 0 进度空态不崩溃`() {
        // 红点：空队列 snapshot 抛异常、除零出 NaN，或 fraction 非 0.0。
        val bridge = ProgressBridge(emptyList())
        val snap: BridgeProgress = bridge.snapshot()
        assertTrue(snap.empty)
        assertEquals(0, snap.totalSentences)
        assertEquals(0.0, snap.fraction, 0.0001)
        assertEquals(0, bridge.total())
    }

    @Test
    fun `空队列按句号跳转回空态`() {
        // 红点：空队列跳转抛异常，或返回悬空段。
        val bridge = ProgressBridge(emptyList())
        assertTrue(bridge.jumpTo(2) is ProgressVerdict.EmptyQueue)
    }

    @Test
    fun `空队列按坐标跳转回空态`() {
        val bridge = ProgressBridge(emptyList())
        assertTrue(bridge.jumpToCoordinate(0, 0) is ProgressVerdict.EmptyQueue)
    }

    @Test
    fun `单段快照进度记满`() {
        // 红点：单段走 0/(1-1) 除零，或 fraction 为 0。
        val bridge = ProgressBridge(listOf(seg(0, 0, "孤")))
        assertEquals(1.0, bridge.snapshot().fraction, 0.0001)
    }

    @Test
    fun `多段首句进度为 0`() {
        val bridge = ProgressBridge(three())
        assertEquals(0.0, bridge.snapshot().fraction, 0.0001)
    }

    @Test
    fun `多段末句进度为 1`() {
        // 红点：末句 fraction 未到 1.0，进度条尾部留空。
        val bridge = ProgressBridge(three())
        bridge.jumpTo(2)
        assertEquals(1.0, bridge.snapshot().fraction, 0.0001)
    }

    @Test
    fun `中间句按句号换算分数`() {
        // 红点：换算口径错位（按已完成句数 / 总句数），中点不是 0.5。
        val bridge = ProgressBridge(three())
        bridge.jumpTo(1)
        assertEquals(0.5, bridge.snapshot().fraction, 0.0001)
    }

    @Test
    fun `范围内按句号直达跳转`() {
        // 红点：命中范围被误判钳制，或落点段错。
        val bridge = ProgressBridge(three())
        val verdict = bridge.jumpTo(1) as ProgressVerdict.Jumped
        assertFalse(verdict.clamped)
        assertEquals("乙", verdict.segment.label)
    }

    @Test
    fun `目标小于队首钳制到首句`() {
        // 红点：越界向左抛异常，或钳制标记丢失。
        val bridge = ProgressBridge(three())
        val verdict = bridge.jumpTo(-5) as ProgressVerdict.Jumped
        assertTrue(verdict.clamped)
        assertEquals("甲", verdict.segment.label)
        assertTrue(verdict.reason.contains("队首"))
    }

    @Test
    fun `目标超出队尾钳制到末句`() {
        // 红点：越界向右落到悬空下标，或不钳制直穿。
        val bridge = ProgressBridge(three())
        val verdict = bridge.jumpTo(99) as ProgressVerdict.Jumped
        assertTrue(verdict.clamped)
        assertEquals("丙", verdict.segment.label)
        assertTrue(verdict.reason.contains("队尾"))
    }

    @Test
    fun `按章句坐标命中跳转`() {
        val bridge = ProgressBridge(three())
        val verdict = bridge.jumpToCoordinate(1, 0) as ProgressVerdict.Jumped
        assertEquals(1, verdict.segment.chapterIndex)
        assertEquals(0, verdict.segment.sentenceIndex)
        assertEquals("丙", verdict.segment.label)
    }

    @Test
    fun `坐标未命中判不可受理不猜邻近段`() {
        // 红点：未命中时猜邻近段兜底，朗读起点落到错误章节。
        val bridge = ProgressBridge(three())
        val verdict = bridge.jumpToCoordinate(2, 7)
        assertTrue(verdict is ProgressVerdict.Rejected)
        assertTrue((verdict as ProgressVerdict.Rejected).reason.contains("未找到"))
    }

    @Test
    fun `快照字段回显当前坐标`() {
        val bridge = ProgressBridge(three())
        bridge.jumpToCoordinate(0, 1)
        val snap = bridge.snapshot()
        assertEquals(0, snap.chapterIndex)
        assertEquals(1, snap.sentenceIndex)
        assertEquals(3, snap.totalSentences)
        assertFalse(snap.empty)
    }
}
