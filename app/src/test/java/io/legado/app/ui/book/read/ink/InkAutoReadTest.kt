package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 自动翻页节奏单测（离线 JVM）。
 */
class InkAutoReadTest {

    @Test
    fun `间隔钳制 1 到 120 非正回落一秒`() {
        assertEquals(1, InkAutoRead.intervalSeconds(0))
        assertEquals(1, InkAutoRead.intervalSeconds(-5))
        assertEquals(120, InkAutoRead.intervalSeconds(180))
        assertEquals(10, InkAutoRead.intervalSeconds(10))
    }

    @Test
    fun `延时毫秒等于间隔乘千`() {
        assertEquals(2000L, InkAutoRead.delayMillis(2))
        assertEquals(1000L, InkAutoRead.delayMillis(0))
    }

    @Test
    fun `滚动偏移按屏高间隔时间匀速累积`() {
        // 1000px 屏高 / 10s 间隔，1s 流逝应推进 100px
        assertEquals(100, InkAutoRead.scrollOffsetPx(heightPx = 1000f, seconds = 10, elapsedMillis = 1000L))
        // 半秒流逝推进 50px
        assertEquals(50, InkAutoRead.scrollOffsetPx(heightPx = 1000f, seconds = 10, elapsedMillis = 500L))
    }

    @Test
    fun `退化输入偏移为零不崩`() {
        assertEquals(0, InkAutoRead.scrollOffsetPx(0f, 10, 1000L))
        assertEquals(0, InkAutoRead.scrollOffsetPx(1000f, 0, -10L))
    }

    @Test
    fun `累积满一屏判定翻页`() {
        assertEquals(true, InkAutoRead.filledOneScreen(1000f, 1000f))
        assertEquals(true, InkAutoRead.filledOneScreen(1001f, 1000f))
        assertEquals(false, InkAutoRead.filledOneScreen(999f, 1000f))
        assertEquals(false, InkAutoRead.filledOneScreen(100f, 0f))
    }

    @Test
    fun `零屏高与负进度不触发翻页`() {
        assertEquals(false, InkAutoRead.filledOneScreen(0f, 1000f))
        assertEquals(false, InkAutoRead.filledOneScreen(-10f, 1000f))
    }
}
