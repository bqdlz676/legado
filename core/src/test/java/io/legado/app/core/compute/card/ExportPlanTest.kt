package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExportPlanner] 批量计划单测：顺序保留、同键去重、目标尺寸随预设、文件名清洗、空表兜底
 * 逐条钉死；纯 JVM，只用 org.junit，不访问文件系统、不读时钟。
 */
class ExportPlanTest {

    private fun src(book: String, chapter: String = "第一回", text: String = "摘录正文") =
        ExportSource(bookTitle = book, chapterTitle = chapter, text = text)

    @Test
    fun `distinct sources keep input order and carry source index`() {
        // 红点：顺序被打乱，或原始位置丢失，本断言红。
        val tasks = ExportPlanner.plan(
            listOf(src("甲"), src("乙"), src("丙")),
            CardPreset.Portrait3x4, 300,
        )
        assertEquals(3, tasks.size)
        assertEquals(listOf(0, 1, 2), tasks.map { it.sourceIndex })
        assertEquals(listOf(0, 1, 2), tasks.map { it.taskIndex })
        assertEquals("摘录_甲_1.png", tasks[0].suggestedFileName)
        assertEquals("摘录_乙_2.png", tasks[1].suggestedFileName)
        assertEquals("摘录_丙_3.png", tasks[2].suggestedFileName)
    }

    @Test
    fun `duplicate key keeps first occurrence only`() {
        // 红点：同键重复条目被重复排任务，本断言红。
        val tasks = ExportPlanner.plan(
            listOf(src("甲", "章一", "同文"), src("甲", "章一", "同文"), src("乙")),
            CardPreset.Square1x1, 300,
        )
        assertEquals(2, tasks.size)
        assertEquals(0, tasks[0].sourceIndex)
        assertEquals(2, tasks[1].sourceIndex)
        assertEquals(tasks[0].dedupeKey, ExportPlanner.dedupeKey(src("甲", "章一", "同文")))
    }

    @Test
    fun `different chapter produces different dedupe key`() {
        // 红点：异章同文被误判同键去重，本断言红。
        val keyA = ExportPlanner.dedupeKey(src("甲", "章一", "文"))
        val keyB = ExportPlanner.dedupeKey(src("甲", "章二", "文"))
        assertTrue(keyA != keyB)
    }

    @Test
    fun `task target size follows preset`() {
        // 红点：任务宽高未按预设档推算，本断言红。
        val tasks = ExportPlanner.plan(listOf(src("甲")), CardPreset.Long1x2, 300)
        assertEquals(300, tasks.single().widthPx)
        assertEquals(600, tasks.single().heightPx)
    }

    @Test
    fun `illegal filename chars are replaced and empty book falls back`() {
        // 红点：书名非法字符未清洗，或空书名落空文件名，本断言红。
        val tasks = ExportPlanner.plan(listOf(src("红楼·梦"), src("   ")), CardPreset.Square1x1, 300)
        assertEquals("摘录_红楼_梦_1.png", tasks[0].suggestedFileName)
        assertEquals("摘录_未命名_2.png", tasks[1].suggestedFileName)
    }

    @Test
    fun `empty source list produces empty task list`() {
        // 红点：空输入造出空任务条目，本断言红。
        assertTrue(ExportPlanner.plan(emptyList(), CardPreset.Square1x1, 300).isEmpty())
    }
}
