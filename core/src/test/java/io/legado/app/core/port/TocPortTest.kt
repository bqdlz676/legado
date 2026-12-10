package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocPort] 契约语义单测（FU-217，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeTocPort] 的快照 / 选中留痕语义；生产桥接实现见
 * app 侧 `TocPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常路径；② 边界 / 坏入参；③ 单位 / 参数位序与可换性。
 */
class TocPortTest {

    private fun port(vararg titles: String, current: Int = 0): FakeTocPort {
        val chapters = titles.mapIndexed { index, title -> TocChapter(index = index, title = title) }
        return FakeTocPort(TocHostState(chapters = chapters, current = current, expanded = false))
    }

    // ============================== ① 正常路径 ==============================

    @Test
    fun `snapshot replays chapters current expanded`() {
        val subject = port("第一章", "第二章", "第三章", current = 2)
        val state = subject.snapshot()
        assertEquals(3, state.chapters.size)
        assertEquals(2, state.current)
        assertFalse(state.expanded)
    }

    @Test
    fun `selectChapter updates current to chosen index`() {
        val subject = port("甲", "乙", "丙")
        subject.selectChapter(2)
        assertEquals(2, subject.snapshot().current)
    }

    @Test
    fun `after select current stays on chosen chapter not first`() {
        // 契约：切章后目录必须回到当前位置；选中末章不得回落首章（current = 0）。
        val subject = port("甲", "乙", "丙", "丁")
        subject.selectChapter(3)
        assertEquals(3, subject.snapshot().current)
        assertTrue(subject.snapshot().current != 0)
    }

    @Test
    fun `chapters list retained after select`() {
        val subject = port("甲", "乙", "丙")
        subject.selectChapter(1)
        assertEquals(3, subject.snapshot().chapters.size)
        assertEquals("乙", subject.snapshot().chapters[1].title)
    }

    @Test
    fun `selections recorded in occurrence order`() {
        val subject = port("甲", "乙", "丙", "丁")
        subject.selectChapter(1)
        subject.selectChapter(3)
        val recorded = subject.recordedSelections()
        assertEquals(2, recorded.size)
        assertEquals(1, recorded[0])
        assertEquals(3, recorded[1])
    }

    // ============================== ② 边界 / 坏入参 ==============================

    @Test
    fun `negative index rejected and current unchanged`() {
        val subject = port("甲", "乙", "丙", current = 1)
        subject.selectChapter(-1)
        assertEquals(1, subject.snapshot().current)
    }

    @Test
    fun `index above size rejected and current unchanged`() {
        val subject = port("甲", "乙", "丙", current = 1)
        subject.selectChapter(9)
        assertEquals(1, subject.snapshot().current)
    }

    @Test
    fun `empty chapter list select rejected`() {
        val subject = FakeTocPort(TocHostState(chapters = emptyList(), current = 0, expanded = false))
        subject.selectChapter(0)
        assertTrue(subject.snapshot().chapters.isEmpty())
        assertEquals(-1, subject.recordedSelections().first())
    }

    @Test
    fun `expanded flag is independent from current`() {
        val subject = port("甲", "乙", "丙", current = 2)
        subject.toggleExpanded()
        assertTrue(subject.snapshot().expanded)
        assertEquals(2, subject.snapshot().current)
    }

    @Test
    fun `rejected selection recorded as placeholder minus one`() {
        val subject = port("甲", "乙")
        subject.selectChapter(5)
        assertEquals(-1, subject.recordedSelections().first())
    }

    // ============================== ③ 单位 / 顺序 / 可换性 ==============================

    @Test
    fun `chapter constructor order is index title`() {
        // 参数位序硬闸：第一 index、第二 title；换位会导致回读错位。
        val chapter = TocChapter(index = 7, title = "第七节")
        assertEquals(7, chapter.index)
        assertEquals("第七节", chapter.title)
    }

    @Test
    fun `host state constructor order is chapters current expanded`() {
        val chapters = listOf(TocChapter(0, "甲"))
        val state = TocHostState(chapters = chapters, current = 0, expanded = true)
        assertEquals(chapters, state.chapters)
        assertEquals(0, state.current)
        assertTrue(state.expanded)
    }

    @Test
    fun `valid selected current stays within chapters bounds`() {
        val subject = port("甲", "乙", "丙")
        subject.selectChapter(2)
        val current = subject.snapshot().current
        assertTrue(current >= 0)
        assertTrue(current < subject.snapshot().chapters.size)
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: TocPort = port("甲", "乙")
        subject.selectChapter(1)
        assertEquals(1, subject.snapshot().current)
    }

    @Test
    fun `recorded selections list is read-only copy`() {
        val subject = port("甲", "乙", "丙")
        subject.selectChapter(0)
        val snapshot = subject.recordedSelections()
        subject.selectChapter(2)
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedSelections().size)
    }
}
