package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [InkSfxTriggerCore] 单测（纯 JVM）。
 *
 * 覆盖四类：
 *  - 没变化 → 不响；
 *  - 邻页翻动（tick +1、页码 ±1）→ 翻页音；
 *  - 跳变（跳章 / 定位：页码差 >1）→ 不响（避免定位时乱响）；
 *  - 气泡由无到有 → 墨爆音，且优先级高于翻页。
 */
class InkSfxTriggerCoreTest {

    @Test
    fun `no change means no sound`() {
        assertEquals(
            InkSfxTriggerCore.Trigger.NONE,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 7, prevPageIndex = 3, currPageIndex = 3, bubbleOpened = false),
        )
    }

    @Test
    fun `adjacent page turn plays page turn`() {
        assertEquals(
            InkSfxTriggerCore.Trigger.PAGE_TURN,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 8, prevPageIndex = 3, currPageIndex = 4, bubbleOpened = false),
        )
        assertEquals(
            InkSfxTriggerCore.Trigger.PAGE_TURN,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 8, prevPageIndex = 4, currPageIndex = 3, bubbleOpened = false),
        )
    }

    @Test
    fun `jump over pages stays silent`() {
        assertEquals(
            InkSfxTriggerCore.Trigger.NONE,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 9, prevPageIndex = 3, currPageIndex = 9, bubbleOpened = false),
        )
    }

    @Test
    fun `unknown page index stays silent`() {
        assertEquals(
            InkSfxTriggerCore.Trigger.NONE,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 8, prevPageIndex = -1, currPageIndex = 4, bubbleOpened = false),
        )
        assertEquals(
            InkSfxTriggerCore.Trigger.NONE,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 8, prevPageIndex = 4, currPageIndex = -1, bubbleOpened = false),
        )
    }

    @Test
    fun `bubble opening wins over page turn`() {
        assertEquals(
            InkSfxTriggerCore.Trigger.BUBBLE_INK,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 8, prevPageIndex = 3, currPageIndex = 4, bubbleOpened = true),
        )
        assertEquals(
            InkSfxTriggerCore.Trigger.BUBBLE_INK,
            InkSfxTriggerCore.decide(prevTick = 7, currTick = 7, prevPageIndex = 3, currPageIndex = 3, bubbleOpened = true),
        )
    }
}
