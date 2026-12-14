package io.legado.app.ui.tool.marx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 马哲章节导航纯状态机断言（纯 JVM，不碰 Compose/Context/资产）。 */
class MarxChapterStateTest {

    /** 切下一章：中段前进并入已读；末章再点停在末章，序号不越出 total-1。 */
    @Test
    fun `切下一章 中段前进标记已读 末章不越界`() {
        val nextOnce = marxChapterInitial(total = 4).nextChapter()
        assertEquals(1, nextOnce.currentIndex); assertTrue(1 in nextOnce.visited)
        val atLast = nextOnce.nextChapter().nextChapter()
        assertEquals(3, atLast.currentIndex)
        assertEquals(3, atLast.nextChapter().currentIndex)
        assertFalse(atLast.nextChapter().canGoNext)
    }

    /** 进度回读：保存序号落回对应章且进度正确；越界/负序/空保存迁回首章；已读只留合法下标；空序列兜底。 */
    @Test
    fun `进页回读上次章 越界与空保存迁移到合法区间`() {
        val restored = restoreMarxChapterState(savedIndex = 2, total = 6)
        assertEquals(2, restored.currentIndex); assertTrue(2 in restored.visited)
        assertEquals(0.4f, restored.progress, 1e-6f)
        assertEquals(0, restoreMarxChapterState(99, 6).currentIndex)
        assertEquals(0, restoreMarxChapterState(-1, 6).currentIndex)
        assertEquals(0, restoreMarxChapterState(null, 6).currentIndex)
        assertEquals(setOf(1, 4), restoreMarxChapterState(4, 6, setOf(1, 4, 12, -3)).visited)
        val empty = restoreMarxChapterState(0, 0)
        assertEquals(0, empty.currentIndex); assertEquals(0f, empty.progress, 1e-6f)
    }

    /** 返回：浮层打开先收口 Sheet 不留半屏；无浮层才判定退出。 */
    @Test
    fun `返回 浮层打开先关 Sheet 无浮层才退出`() {
        val open = marxChapterInitial(total = 4).selectChapter(1).openChapter("marx-ch-07")
        val back = open.onBack()
        assertTrue(back is MarxChapterBack.DismissSheet)
        val dismissed = (back as MarxChapterBack.DismissSheet).state
        assertEquals(null, dismissed.openChapterId); assertEquals(1, dismissed.currentIndex)
        assertTrue(marxChapterInitial(4).selectChapter(1).onBack() is MarxChapterBack.Exit)
    }
}
