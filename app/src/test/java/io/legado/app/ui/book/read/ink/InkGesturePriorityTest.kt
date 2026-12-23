package io.legado.app.ui.book.read.ink

import androidx.compose.ui.geometry.Rect
import io.legado.app.ui.book.read.vertical.CharHit as VerticalCharHit
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 手势优先级裁决单测：边缘返回 > 选中 > 动画屏蔽 > 点中字 > 翻页。
 */
class InkGesturePriorityTest {

    private fun sampleHit(): CharHit = CharHit(
        anchor = Rect(480f, 300f, 520f, 340f),
        engineHit = VerticalCharHit(char = '字', offset = 0, paragraphText = "段落原文", pos = 0),
    )

    @Test
    fun `返回通道抢先消费 压倒选中与点中字`() {
        val input = GestureInput(
            backActive = true,
            textSelected = true,
            charHit = sampleHit(),
            animating = false,
            onBottomBar = false,
        )
        assertEquals(GestureOutcome.ConsumedByBack, InkGesturePriority.resolve(input))
    }

    @Test
    fun `已有选区压倒动画屏蔽与点中字 不翻页`() {
        val input = GestureInput(
            backActive = false,
            textSelected = true,
            charHit = sampleHit(),
            animating = true,
            onBottomBar = false,
        )
        assertEquals(GestureOutcome.ConsumedBySelection, InkGesturePriority.resolve(input))
    }

    @Test
    fun `动画进行中压倒点中字 不出气泡`() {
        val input = GestureInput(
            backActive = false,
            textSelected = false,
            charHit = sampleHit(),
            animating = true,
            onBottomBar = false,
        )
        assertEquals(GestureOutcome.ConsumedByAnimating, InkGesturePriority.resolve(input))
    }

    @Test
    fun `点中字符交出气泡通道 不翻页`() {
        val input = GestureInput(
            backActive = false,
            textSelected = false,
            charHit = sampleHit(),
            animating = false,
            onBottomBar = false,
        )
        assertEquals(GestureOutcome.ConsumedByCharHit, InkGesturePriority.resolve(input))
    }

    @Test
    fun `空白空闲手势归翻页`() {
        assertEquals(GestureOutcome.TurnPage, InkGesturePriority.resolve(GestureInput.IDLE))
    }

    @Test
    fun `底栏手势归 Fallthrough 由按钮自消费`() {
        val input = GestureInput.IDLE.copy(onBottomBar = true)
        assertEquals(GestureOutcome.Fallthrough, InkGesturePriority.resolve(input))
    }

    @Test
    fun `防抖窗口 滚轮短 硬件键长 首击策略相反`() {
        assertEquals(200L, TurnDebouncePolicy.windowMillis(fromMouseWheel = true))
        assertEquals(600L, TurnDebouncePolicy.windowMillis(fromMouseWheel = false))
        assertEquals(false, TurnDebouncePolicy.leadingInvoke(fromMouseWheel = true))
        assertEquals(true, TurnDebouncePolicy.leadingInvoke(fromMouseWheel = false))
    }
}
