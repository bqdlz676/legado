package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [InkAloudRoute] 单测（D1–D3）：三态切换落端口动作 / 气泡脚注互斥 / 翻页跟随 /
 * 章切换收口对齐 / 显式停止。
 *
 * 端口用假实现，全部内存态；路由本身不持 View / Context / Service，可纯 JVM 跑。
 */
class InkAloudRouteTest {

    private class FakePort(
        var running: Boolean = false,
        var paused: Boolean = false,
    ) : InkAloudPort {

        val actions = ArrayList<AloudAction>()
        var bubbleVisible = false
        var footnoteVisible = false

        override fun startAloud() {
            actions.add(AloudAction.Start)
        }

        override fun pauseAloud() {
            actions.add(AloudAction.Pause)
        }

        override fun resumeAloud() {
            actions.add(AloudAction.Resume)
        }

        override fun stopAloud() {
            actions.add(AloudAction.Stop)
        }

        override fun isAloudRunning(): Boolean = running

        override fun isAloudPaused(): Boolean = paused

        override fun bubbleVisible(): Boolean = bubbleVisible

        override fun footnoteVisible(): Boolean = footnoteVisible
    }

    @Test
    fun `未就绪起朗读 端口不崩且记录 Start`() {
        val port = FakePort(running = false)
        val route = InkAloudRoute(port)
        route.onToggle()
        assertEquals(AloudState.Reading, route.state)
        assertEquals(listOf(AloudAction.Start), port.actions)
    }

    @Test
    fun `朗读中再点入口 互斥暂停 下发 Pause`() {
        val port = FakePort(running = true)
        val route = InkAloudRoute(port)
        route.onToggle()
        assertEquals(AloudState.Paused, route.state)
        assertEquals(listOf(AloudAction.Pause), port.actions)
    }

    @Test
    fun `暂停后再点入口 续播 下发 Resume`() {
        val port = FakePort(running = true, paused = true)
        val route = InkAloudRoute(port)
        route.onToggle()
        assertEquals(AloudState.Reading, route.state)
        assertEquals(listOf(AloudAction.Resume), port.actions)
    }

    @Test
    fun `气泡打开 朗读中互斥暂停`() {
        val port = FakePort(running = true)
        val route = InkAloudRoute(port)
        route.onBubbleOpened()
        assertEquals(AloudState.Paused, route.state)
        assertEquals(listOf(AloudAction.Pause), port.actions)
    }

    @Test
    fun `气泡打开 未启动态不发端口动作`() {
        val port = FakePort(running = false)
        val route = InkAloudRoute(port)
        route.onBubbleOpened()
        assertEquals(AloudState.Idle, route.state)
        assertEquals(emptyList<AloudAction>(), port.actions)
    }

    @Test
    fun `脚注面板打开 朗读中互斥暂停`() {
        val port = FakePort(running = true)
        val route = InkAloudRoute(port)
        route.onFootnoteOpened()
        assertEquals(AloudState.Paused, route.state)
        assertEquals(listOf(AloudAction.Pause), port.actions)
    }

    @Test
    fun `脚注面板打开 已暂停态保持暂停不发动作`() {
        val port = FakePort(running = true, paused = true)
        val route = InkAloudRoute(port)
        route.onFootnoteOpened()
        assertEquals(AloudState.Paused, route.state)
        assertEquals(emptyList<AloudAction>(), port.actions)
    }

    @Test
    fun `翻页 朗读跟随不打断 无端口动作`() {
        val port = FakePort(running = true)
        val route = InkAloudRoute(port)
        route.onPageTurn()
        assertEquals(AloudState.Reading, route.state)
        assertEquals(emptyList<AloudAction>(), port.actions)
    }

    @Test
    fun `章切换收口后按服务真相对齐到暂停态`() {
        val port = FakePort(running = true, paused = true)
        val route = InkAloudRoute(port)
        route.onChapterSettled()
        assertEquals(AloudState.Paused, route.state)
        assertEquals(emptyList<AloudAction>(), port.actions)
    }

    @Test
    fun `服务未在跑 章切换后对齐到 Idle`() {
        val port = FakePort(running = false)
        val route = InkAloudRoute(port)
        route.onChapterSettled()
        assertEquals(AloudState.Idle, route.state)
        assertEquals(emptyList<AloudAction>(), port.actions)
    }

    @Test
    fun `显式停止 下发 Stop 并回到 Idle`() {
        val port = FakePort(running = true)
        val route = InkAloudRoute(port)
        route.onStop()
        assertEquals(AloudState.Idle, route.state)
        assertEquals(listOf(AloudAction.Stop), port.actions)
    }
}
