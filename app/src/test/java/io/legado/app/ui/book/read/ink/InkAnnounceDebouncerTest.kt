package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 翻页短播报去抖 / 复位状态机单测（纯 JVM，手动时钟逐拍推进，全程禁止 sleep）。
 *
 * 锁三类口径：
 *  - 去抖：连翻多次只保留最后一次页序，满窗后落地一句；未满窗不落地，重复 settle 不二次播报；
 *  - 落地：单发翻页静默满窗后必须播报该页，不许只防抖不落地；
 *  - 复位：离开就绪态（无书 / 无章 / 空文 / 排版失败）时待播与已播一并清空，隐藏节点不留旧页序。
 */
class InkAnnounceDebouncerTest {

    /** 装配器与壳层一致：就绪态 → [InkA11y.announcePage] 短播报。 */
    private val labelOf: (InkTextPageState.Ready) -> String = { ready ->
        InkA11y.announcePage(ready.pageIndex, ready.pageCount)
    }

    @Test
    fun `首帧 tick 忽略不播报`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })

        val decision = debouncer.onTick(InkTextPageState.Ready(0, 9), labelOf)

        assertEquals(InkAnnounceDebouncer.Decision.IgnoredInitial, decision)
        assertNull(debouncer.announcedLabel)
        // 首帧过后即便满窗也不补播第一页
        assertNull(debouncer.settle(now + 500))
    }

    @Test
    fun `连翻五次窗口内只落地最后一句且不二次播报`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })
        // 首帧忽略
        debouncer.onTick(InkTextPageState.Ready(0, 10), labelOf)

        // 连翻 5 次，间隔 10ms，0 基页序 1..5（念出来是第 2..6 页）
        listOf(1, 2, 3, 4, 5).forEach { index ->
            now += 10
            debouncer.onTick(InkTextPageState.Ready(index, 10), labelOf)
        }

        // 末次事件在 now=50：未满窗，一句都不落地
        assertNull(debouncer.settle(now))
        assertNull(debouncer.announcedLabel)
        // 差 1ms 满窗：仍不落地
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS - 1))
        // 满窗：只落地末页一句
        val landed = debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS)
        assertEquals("第 6 页，共 10 页", landed)
        assertEquals("第 6 页，共 10 页", debouncer.announcedLabel)
        // 重复 settle 不再二次播报同一句
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS + 100))
    }

    @Test
    fun `停住一次满窗后播报且不重复`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })
        debouncer.onTick(InkTextPageState.Ready(0, 8), labelOf) // 首帧

        now = 100
        debouncer.onTick(InkTextPageState.Ready(2, 8), labelOf)

        // 差 1ms 满窗：不落地，避免防抖把停住的那一页漏掉
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS - 1))
        assertEquals("第 3 页，共 8 页", debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS))
        // 已落地后重复 settle 不复读
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS + 50))
    }

    @Test
    fun `离开就绪态清空待播与已播文案无残留`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })
        debouncer.onTick(InkTextPageState.Ready(0, 8), labelOf) // 首帧

        now = 100
        debouncer.onTick(InkTextPageState.Ready(2, 8), labelOf)
        debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS)
        assertEquals("第 3 页，共 8 页", debouncer.announcedLabel)

        // 离开就绪态（无书）：待播与已播一并复位
        val decision = debouncer.onTick(InkTextPageState.NoBook, labelOf)
        assertEquals(InkAnnounceDebouncer.Decision.Reset, decision)
        assertNull(debouncer.announcedLabel)
        // 之后即便满窗，也不许把旧页序再挂回隐藏节点
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS * 2))
    }

    @Test
    fun `窗口内未落地的待播文案随复位丢弃`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })
        debouncer.onTick(InkTextPageState.Ready(0, 8), labelOf) // 首帧

        now = 50
        debouncer.onTick(InkTextPageState.Ready(3, 8), labelOf)
        // 未满窗，待播中；进入空文态
        debouncer.onTick(InkTextPageState.EmptyContent, labelOf)

        assertNull(debouncer.announcedLabel)
        // 满窗后旧待播也不许落地
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS))
    }

    @Test
    fun `复位后再次翻页可正常播报`() {
        var now = 0L
        val debouncer = InkAnnounceDebouncer(clock = { now })
        debouncer.onTick(InkTextPageState.Ready(0, 8), labelOf) // 首帧

        now = 10
        debouncer.onTick(InkTextPageState.NoChapter, labelOf)
        assertNull(debouncer.announcedLabel)

        // 回到就绪态再翻页：去抖链路恢复正常
        now = 200
        debouncer.onTick(InkTextPageState.Ready(4, 8), labelOf)
        assertNull(debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS - 1))
        assertEquals("第 5 页，共 8 页", debouncer.settle(now + InkAnnouncePolicy.DEBOUNCE_MS))
    }
}
