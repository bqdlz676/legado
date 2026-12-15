package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.page.entities.TextPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 空态重试入口单测（B4-07 闭环）。
 *
 * 断言口径：
 * - 可见性只钉 [InkEmptyStates.InkEmptyHint.retryable] 布尔，归类语义仍归 InkEmptyStates；
 * - 节流闸钉「一次重试只放行一次回调」，在途重复点击不重复触发载入；
 * - 不钉按钮具体措辞与像素尺寸（视觉口径由 Compose 面承担，本件只锁行为契约）。
 */
class InkEmptyRetryTest {

    // ────────────────────────── 可见性裁决 ──────────────────────────

    @Test
    fun `可重试态出现入口 不可重试态不出现`() {
        val retryable = InkEmptyStates.hintFor(InkTextPageState.LayoutFailed)
        assertTrue(InkEmptyRetryPolicy.visible(retryable))

        val nonRetryable = InkEmptyStates.hintFor(InkTextPageState.NoBook)
        assertFalse(InkEmptyRetryPolicy.visible(nonRetryable))
    }

    @Test
    fun `不可重试三态都不出入口`() {
        val nonRetryableStates = listOf(
            InkTextPageState.NoBook,
            InkTextPageState.NoChapter,
            InkTextPageState.EmptyContent,
        )
        nonRetryableStates.forEach { state ->
            assertFalse(
                "$state 不可重试，绝不应出现重试入口",
                InkEmptyRetryPolicy.visible(InkEmptyStates.hintFor(state)),
            )
        }
    }

    @Test
    fun `就绪态 hint 为 null 不出入口`() {
        assertFalse(InkEmptyRetryPolicy.visible(null))
    }

    @Test
    fun `兜底文案可重试`() {
        val fallback = InkEmptyStates.fallback(InkTextPageState.EmptyContent)
        assertTrue(fallback.retryable)
        assertTrue(InkEmptyRetryPolicy.visible(fallback))
    }

    // ────────────────────────── 节流闸 / 回调计数 ──────────────────────────

    @Test
    fun `点击一次只回调一次 连点不重复触发载入`() {
        val host = CountingHost()
        val gate = InkRetryGate()

        // 模拟空态层点击回调：闸放行才回调宿主。
        repeat(3) {
            if (gate.tryFire()) host.retryTextPage()
        }

        assertEquals("一次重试只应走一条载入通道", 1, host.retryCalls)
        assertTrue("在途期间闸保持 pending", gate.isPending)
    }

    @Test
    fun `重试中再点不重复回调 复位后允许下一次重试`() {
        val host = CountingHost()
        val gate = InkRetryGate()

        assertTrue(gate.tryFire())
        host.retryTextPage()
        // 在途重复点击：闸不放行。
        assertFalse(gate.tryFire())
        assertFalse(gate.tryFire())
        assertEquals(1, host.retryCalls)

        // 状态回源（空态 / 页序变化）后复位，下一次重试放行。
        gate.reset()
        assertFalse(gate.isPending)
        assertTrue(gate.tryFire())
        host.retryTextPage()
        assertEquals(2, host.retryCalls)
    }

    /** 计数桩：只统计重试回调，其余桥接方法给安全空操作 / 默认值。 */
    private class CountingHost : ReaderShellHost {
        var retryCalls = 0

        override fun retryTextPage() {
            retryCalls++
        }

        override fun probeChar(x: Float, y: Float): CharHit? = null

        override fun turnPage(direction: EdgeDirection) = Unit

        override fun onCenterTap(x: Float, y: Float, hit: CharHit?) = Unit

        override fun onCenterLongPress(x: Float, y: Float, hit: CharHit?) = Unit

        override fun requestBubble(hit: CharHit) = Unit

        override fun dismissBubble() = Unit

        override fun isTextSelected(): Boolean = false

        override fun isPageAnimating(): Boolean = false

        override fun handleBack(): InkBackResult = InkBackResult.ExitToShelf

        override fun currentTextPage(): TextPage? = null

        override fun chapterTitle(): String? = null

        override fun textPageState(): InkTextPageState = InkTextPageState.LayoutFailed
    }
}
