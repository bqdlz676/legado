package io.legado.app.ui.book.read.port

import io.legado.app.ui.book.read.host.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-109 [AnchorState] / [ReadingAnchorPort] 纯 JVM 单测：跨模式保位置、无效锚点兜底、
 * 三态落点与失败原因登记。断言全部给具体期望值；不依赖 View / Android 运行时。
 */
class ReadingAnchorPortTest {

    @Test
    fun `空锚点常量 章节0 偏移0 无效`() {
        assertEquals(0, AnchorState.EMPTY.chapterIndex)
        assertEquals(0, AnchorState.EMPTY.charOffset)
        assertFalse(AnchorState.EMPTY.valid)
    }

    @Test
    fun `初始 store 为未就绪态 锚点为空基线`() {
        val store = ReadingAnchorStore()

        assertTrue(store.isNotReady())
        assertFalse(store.isReady())
        assertFalse(store.isFailed())
        assertEquals(AnchorState.EMPTY, store.state)
    }

    @Test
    fun `open 后落地就绪态 章节与字符偏移保留`() {
        val store = ReadingAnchorStore()

        store.open(chapterIndex = 4, charOffset = 640)

        assertTrue(store.isReady())
        assertEquals(4, store.state.chapterIndex)
        assertEquals(640, store.state.charOffset)
        assertTrue(store.state.valid)
    }

    @Test
    fun `rebind 有效锚点保留章节序号与字符偏移 切模式不丢位置`() {
        val anchor = AnchorState(chapterIndex = 4, charOffset = 640, valid = true)

        val rebound = ReadingAnchor.rebind(anchor, Mode.Horizontal)

        assertEquals(4, rebound.chapterIndex)
        assertEquals(640, rebound.charOffset)
        assertTrue(rebound.valid)
    }

    @Test
    fun `rebind 纵向切横向 锚点有效标记保持为真`() {
        val anchor = AnchorState(1, 128, true)

        val rebound = ReadingAnchor.rebind(anchor, Mode.Vertical)

        assertTrue(rebound.valid)
        assertEquals(1, rebound.chapterIndex)
        assertEquals(128, rebound.charOffset)
    }

    @Test
    fun `无效锚点 rebind 返回空锚点基线`() {
        val anchor = AnchorState(7, 900, valid = false)

        val rebound = ReadingAnchor.rebind(anchor, Mode.Horizontal)

        assertEquals(AnchorState.EMPTY, rebound)
        assertFalse(rebound.valid)
    }

    @Test
    fun `负章节与负偏移 rebind 后钳到0`() {
        val anchor = AnchorState(chapterIndex = -2, charOffset = -40, valid = true)

        val rebound = ReadingAnchor.rebind(anchor, Mode.Vertical)

        assertEquals(0, rebound.chapterIndex)
        assertEquals(0, rebound.charOffset)
        assertTrue(rebound.valid)
    }

    @Test
    fun `rebind 纯函数同输入两次结果逐元素相等`() {
        val anchor = AnchorState(3, 512, true)

        val first = ReadingAnchor.rebind(anchor, Mode.Horizontal)
        val second = ReadingAnchor.rebind(anchor, Mode.Horizontal)

        assertEquals(first, second)
    }

    @Test
    fun `markInvalid 进入失败态 锚点清空并登记原因`() {
        val store = ReadingAnchorStore()
        store.open(2, 300)

        store.markInvalid("章节起止偏移丢失")

        assertTrue(store.isFailed())
        assertEquals(AnchorState.EMPTY, store.state)
        assertEquals("章节起止偏移丢失", store.error)
    }

    @Test
    fun `空白失效原因兜底为固定文案`() {
        val store = ReadingAnchorStore()

        store.markInvalid("")

        assertEquals("阅读位置失效", store.error)
    }

    @Test
    fun `失败态 rebindTo 仍返回空锚点 不恢复有效位置`() {
        val store = ReadingAnchorStore()
        store.open(2, 300)
        store.markInvalid("章节起止偏移丢失")

        val rebound = store.rebindTo(Mode.Horizontal)

        assertEquals(AnchorState.EMPTY, rebound)
        assertTrue(store.isFailed())
    }

    @Test
    fun `close 回到未就绪基线 锚点清空`() {
        val store = ReadingAnchorStore()
        store.open(2, 300)

        store.close()

        assertTrue(store.isNotReady())
        assertEquals(AnchorState.EMPTY, store.state)
        assertEquals(null, store.error)
    }

    @Test
    fun `open 后再 close 状态回到空锚点`() {
        val store = ReadingAnchorStore()
        store.open(5, 720)

        store.close()

        assertFalse(store.isReady())
        assertEquals(0, store.state.charOffset)
        assertFalse(store.state.valid)
    }

    @Test
    fun `顶层 rebind 函数与端口默认实现同一口径`() {
        val anchor = AnchorState(6, 256, true)

        val rebound = rebind(anchor, Mode.Vertical)

        assertEquals(6, rebound.chapterIndex)
        assertEquals(256, rebound.charOffset)
        assertTrue(rebound.valid)
    }

    @Test
    fun `初始携带有效锚点的 store 直接进入就绪态`() {
        val store = ReadingAnchorStore(AnchorState(9, 1024, valid = true))

        assertTrue(store.isReady())
        assertEquals(9, store.state.chapterIndex)
        assertEquals(1024, store.state.charOffset)
    }
}
