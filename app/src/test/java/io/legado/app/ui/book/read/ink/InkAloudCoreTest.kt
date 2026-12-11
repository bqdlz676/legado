package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [InkAloudCore] 纯 JVM 单测（D1–D3）：三态迁移 / 翻页跟随 / 气泡脚注互斥 / 重复起不叠加 /
 * 暂停后可续 / 章切换收口 / 停止收口。
 *
 * 不依赖 TTS / Service / Context / Android 运行时；裁决只在内存态上迁移。
 */
class InkAloudCoreTest {

    @Test
    fun `Idle 起朗读 迁移到 Reading 并下发 Start`() {
        val core = InkAloudCore()
        val decision = core.submit(AloudEvent.Start)
        assertEquals(AloudState.Reading, decision.state)
        assertEquals(AloudAction.Start, decision.action)
        assertEquals(AloudState.Reading, core.state)
    }

    @Test
    fun `Reading 暂停 迁移到 Paused 并下发 Pause`() {
        val core = InkAloudCore(AloudState.Reading)
        val decision = core.submit(AloudEvent.Pause)
        assertEquals(AloudState.Paused, decision.state)
        assertEquals(AloudAction.Pause, decision.action)
        assertEquals(AloudState.Paused, core.state)
    }

    @Test
    fun `Paused 再起点播 迁移回 Reading 并下发 Resume`() {
        val core = InkAloudCore(AloudState.Paused)
        val decision = core.submit(AloudEvent.Start)
        assertEquals(AloudState.Reading, decision.state)
        assertEquals(AloudAction.Resume, decision.action)
        assertEquals(AloudState.Reading, core.state)
    }

    @Test
    fun `Reading 重复起 幂等不叠加 不下发动作`() {
        val core = InkAloudCore(AloudState.Reading)
        val first = core.submit(AloudEvent.Start)
        val second = core.submit(AloudEvent.Start)
        assertEquals(AloudState.Reading, first.state)
        assertEquals(AloudAction.None, first.action)
        assertEquals(AloudState.Reading, second.state)
        assertEquals(AloudAction.None, second.action)
        assertEquals(AloudState.Reading, core.state)
    }

    @Test
    fun `翻页 朗读跟随不打断 Reading 保持 Reading`() {
        val core = InkAloudCore(AloudState.Reading)
        val decision = core.submit(AloudEvent.PageTurn)
        assertEquals(AloudState.Reading, decision.state)
        assertEquals(AloudAction.None, decision.action)
        assertEquals(AloudState.Reading, core.state)
    }

    @Test
    fun `翻页 已暂停态不被翻页事件拉起`() {
        val core = InkAloudCore(AloudState.Paused)
        val decision = core.submit(AloudEvent.PageTurn)
        assertEquals(AloudState.Paused, decision.state)
        assertEquals(AloudAction.None, decision.action)
        assertEquals(AloudState.Paused, core.state)
    }

    @Test
    fun `气泡打开 朗读中互斥暂停`() {
        val core = InkAloudCore(AloudState.Reading)
        val decision = core.submit(AloudEvent.BubbleOpen)
        assertEquals(AloudState.Paused, decision.state)
        assertEquals(AloudAction.Pause, decision.action)
        assertEquals(AloudState.Paused, core.state)
    }

    @Test
    fun `气泡打开 未启动态不发动作`() {
        val core = InkAloudCore(AloudState.Idle)
        val decision = core.submit(AloudEvent.BubbleOpen)
        assertEquals(AloudState.Idle, decision.state)
        assertEquals(AloudAction.None, decision.action)
    }

    @Test
    fun `脚注面板打开 朗读中互斥暂停`() {
        val core = InkAloudCore(AloudState.Reading)
        val decision = core.submit(AloudEvent.FootnoteOpen)
        assertEquals(AloudState.Paused, decision.state)
        assertEquals(AloudAction.Pause, decision.action)
        assertEquals(AloudState.Paused, core.state)
    }

    @Test
    fun `脚注面板打开 已暂停态保持暂停`() {
        val core = InkAloudCore(AloudState.Paused)
        val decision = core.submit(AloudEvent.FootnoteOpen)
        assertEquals(AloudState.Paused, decision.state)
        assertEquals(AloudAction.None, decision.action)
    }

    @Test
    fun `章切换 朗读会话收口到 Idle 不主动停服务`() {
        val reading = InkAloudCore(AloudState.Reading)
        val first = reading.submit(AloudEvent.ChapterSwitch)
        assertEquals(AloudState.Idle, first.state)
        assertEquals(AloudAction.None, first.action)
        assertEquals(AloudState.Idle, reading.state)

        val paused = InkAloudCore(AloudState.Paused)
        val second = paused.submit(AloudEvent.ChapterSwitch)
        assertEquals(AloudState.Idle, second.state)
        assertEquals(AloudAction.None, second.action)
        assertEquals(AloudState.Idle, paused.state)
    }

    @Test
    fun `停止 朗读中回到 Idle 并下发 Stop`() {
        val core = InkAloudCore(AloudState.Reading)
        val decision = core.submit(AloudEvent.Stop)
        assertEquals(AloudState.Idle, decision.state)
        assertEquals(AloudAction.Stop, decision.action)
        assertEquals(AloudState.Idle, core.state)
    }

    @Test
    fun `停止 未启动态幂等不下发`() {
        val core = InkAloudCore(AloudState.Idle)
        val decision = core.submit(AloudEvent.Stop)
        assertEquals(AloudState.Idle, decision.state)
        assertEquals(AloudAction.None, decision.action)
    }

    @Test
    fun `暂停 未启动态与已暂停态都幂等`() {
        val idle = InkAloudCore(AloudState.Idle)
        val idleDecision = idle.submit(AloudEvent.Pause)
        assertEquals(AloudState.Idle, idleDecision.state)
        assertEquals(AloudAction.None, idleDecision.action)

        val paused = InkAloudCore(AloudState.Paused)
        val pausedDecision = paused.submit(AloudEvent.Pause)
        assertEquals(AloudState.Paused, pausedDecision.state)
        assertEquals(AloudAction.None, pausedDecision.action)
    }
}
