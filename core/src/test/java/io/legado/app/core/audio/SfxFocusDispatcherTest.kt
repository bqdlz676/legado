package io.legado.app.core.audio

import io.legado.app.core.audio.SfxPriorityPolicy.LowerPriorityStrategy
import io.legado.app.core.audio.SfxPriorityPolicy.Occupant
import io.legado.app.core.audio.SfxPriorityPolicy.SfxCategory
import io.legado.app.core.audio.SfxPriorityPolicy.SfxRequest
import io.legado.app.core.audio.SfxPriorityPolicy.SfxVerdict
import io.legado.app.core.port.FocusCall
import io.legado.app.core.port.FocusEvent
import io.legado.app.core.port.FocusResult
import io.legado.app.core.port.RecordingAudioFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxFocusDispatcher] 裁决 → 焦点端口接线契约单测（纯 JVM，只用 org.junit）。
 *
 * 断言口径：只看两类证据——裁决结论子类型 / 字段，以及录音桩 [RecordingAudioFocus]
 * 收到的端口调用序列；不触达任何平台音频通道。每条用例标注「改坏哪条接线规则会让它红」。
 *
 * 覆盖五类必测：静音、无占用者、同等优先级、低优先级策略两分支、多次申请幂等；
 * 另补打断态调用序与边界拒绝态零调用收口。
 */
class SfxFocusDispatcherTest {

    /** 夹具快捷构造请求；未给时长默认 80ms。 */
    private fun req(id: String, category: String, durationMs: Long = 80): SfxRequest =
        SfxRequest(id = id, category = category, durationMs = durationMs)

    /** 夹具快捷构造既有占用。 */
    private fun occ(id: String, category: SfxCategory, durationMs: Long = 80): Occupant =
        Occupant(occupantId = id, category = category, durationMs = durationMs)

    /** 装配接线器与录音桩；桩实例随用例新建，避免调用序串态。 */
    private fun newDispatcher(): Pair<SfxFocusDispatcher, RecordingAudioFocus> {
        val focus = RecordingAudioFocus()
        return SfxFocusDispatcher(focus) to focus
    }

    @Test
    fun `静音下裁决抑制且焦点端口零调用`() {
        // 红点：静音分支仍申请 / 让出焦点，调用序非空断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r1", "翻页"),
            occupants = listOf(occ("o1", SfxCategory.PAGE_TURN)),
            muted = true,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(verdict is SfxVerdict.Suppressed)
        assertTrue(focus.calls.isEmpty())
    }

    @Test
    fun `无占用者裁决播放并申请一次焦点`() {
        // 红点：空闲未申请焦点，或申请持有者取错，调用序 / 持有者断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r2", "翻页"),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(verdict is SfxVerdict.Play)
        assertEquals(listOf(FocusCall("request", "r2")), focus.calls)
    }

    @Test
    fun `同等优先级同类丢弃焦点端口零调用`() {
        // 红点：同类丢弃仍触达焦点端口，调用序非空断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r3", "气泡"),
            occupants = listOf(occ("o1", SfxCategory.BUBBLE)),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        val dropped = verdict as SfxVerdict.DropSameCategory
        assertEquals("o1", dropped.occupantId)
        assertTrue(focus.calls.isEmpty())
    }

    @Test
    fun `低优先级遇高占用排队分支不触达焦点且策略原样回传`() {
        // 红点：排队分支误申请 / 抢占焦点，或策略位丢失，调用序 / 策略断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r4", "气泡"),
            occupants = listOf(occ("o1", SfxCategory.PAGE_TURN)),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        val queued = verdict as SfxVerdict.Queued
        assertEquals(LowerPriorityStrategy.QUEUE, queued.strategy)
        assertTrue(focus.calls.isEmpty())
    }

    @Test
    fun `低优先级遇高占用丢弃分支不触达焦点且策略原样回传`() {
        // 红点：丢弃分支误申请焦点，或策略位丢失，调用序 / 策略断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r5", "长音"),
            occupants = listOf(occ("o1", SfxCategory.NOTICE)),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.DROP,
        )
        val dropped = verdict as SfxVerdict.DroppedByStrategy
        assertEquals(LowerPriorityStrategy.DROP, dropped.strategy)
        assertTrue(focus.calls.isEmpty())
    }

    @Test
    fun `打断态先逐个让出被打断占用再申请胜方焦点`() {
        // 红点：打断顺序错（先申请后让出）、漏让出某路、或胜方标识取错，调用序逐条断言会红。
        val (dispatcher, focus) = newDispatcher()
        val verdict = dispatcher.admit(
            request = req("r6", "提示"),
            occupants = listOf(
                occ("o1", SfxCategory.BUBBLE),
                occ("o2", SfxCategory.AMBIENT),
            ),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertEquals(2, interrupt.interrupted.size)
        assertEquals(
            listOf(
                FocusCall("release", "o1"),
                FocusCall("release", "o2"),
                FocusCall("request", "r6"),
            ),
            focus.calls,
        )
    }

    @Test
    fun `同一持有者重复申请幂等不抢占自己`() {
        // 红点：重复申请被当成新抢占触发 Preempted 事件，或持有者被改写，事件 / 持有者断言会红。
        val (dispatcher, focus) = newDispatcher()
        dispatcher.admit(
            request = req("r7", "翻页"),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }
        val second = dispatcher.admit(
            request = req("r7", "翻页"),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(second is SfxVerdict.Play)
        assertEquals("r7", focus.currentHolder())
        assertEquals(2, focus.calls.size)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `未知类别入参非法超并发等边界拒绝态一律不触达端口`() {
        // 红点：任一拒绝分支误调焦点端口，调用序非空断言会红。
        val (dispatcher, focus) = newDispatcher()

        val unknown = dispatcher.admit(
            request = req("r8", "雷电"),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(unknown is SfxVerdict.UnknownCategory)

        val invalid = dispatcher.admit(
            request = req("r9", "气泡", durationMs = 0),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(invalid is SfxVerdict.InvalidArgument)

        val over = dispatcher.admit(
            request = req("r10", "长音"),
            occupants = (1..4).map { occ("o$it", SfxCategory.PAGE_TURN) },
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertTrue(over is SfxVerdict.OverConcurrent)

        assertTrue(focus.calls.isEmpty())
    }

    @Test
    fun `播完释放后焦点持有者清空`() {
        // 红点：播完未归还焦点，持有者仍挂在胜方名下，释放后持有者非空断言会红。
        val (dispatcher, focus) = newDispatcher()
        dispatcher.admit(
            request = req("r11", "翻页"),
            occupants = emptyList(),
            muted = false,
            lowerStrategy = LowerPriorityStrategy.QUEUE,
        )
        assertEquals("r11", focus.currentHolder())

        val released = dispatcher.release("r11")
        assertTrue(released is FocusResult.Released)
        assertEquals(null, focus.currentHolder())
    }

    @Test
    fun `未成功申请焦点不归还不误占他人焦点`() {
        // 红点：从未 request 就调 release，端口被误写归还；释放结果非 Rejected / 持有者被改动即红。
        val (dispatcher, focus) = newDispatcher()
        val released = dispatcher.release("ghost")
        assertTrue(released is FocusResult.Rejected)
        assertEquals(null, focus.currentHolder())
    }
}
