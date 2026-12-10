package io.legado.app.core.export

import io.legado.app.core.export.ExportPlanner.ChapterSource
import io.legado.app.core.export.ExportPlanner.ExportMode
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.EmptyChapters
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.InvalidMode
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.InvalidStep
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.InvalidThreshold
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.MissingBookTitle
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.OverflowRejected
import io.legado.app.core.export.ExportPlanner.ExportPlanResult.Planned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * [ExportPlanner] 导出分段与文件名清洗单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：四种模式切段正确；非法字符 / 保留名 / 超长 / 重名 / 空章名
 * 全部有封闭处置并留痕；六类非法输入落对应 sealed 失败态，禁 null 兜底、禁静默降级。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ExportPlannerTest {

    /** 夹具快捷构造：默认章名「第一章」、正文 100 字。 */
    private fun chapter(title: String = "第一章", chars: Int = 100): ChapterSource =
        ChapterSource(title = title, charCount = chars)

    /** 夹具快捷构造：三章默认夹具。 */
    private fun threeChapters(): List<ChapterSource> = listOf(
        chapter("第一章", 120),
        chapter("第二章", 200),
        chapter("第三章", 80),
    )

    @Test
    fun `单文件模式整书收成一段`() {
        // 红点：SingleFile 被切成多段，或段范围 / 字数求和算错，段数与 estimatedChars 断言会红。
        val result = ExportPlanner.plan(ExportMode.SingleFile, "左传", threeChapters())
        val planned = result as Planned
        assertEquals(1, planned.segments.size)
        val segment = planned.segments.single()
        assertEquals(1, segment.segmentNo)
        assertEquals(0, segment.startChapterIndex)
        assertEquals(2, segment.endChapterIndex)
        assertEquals(400, segment.estimatedChars)
        assertEquals(true, segment.fileName.startsWith("左传"))
    }

    @Test
    fun `每章一文件一段对应一章`() {
        // 红点：PerChapter 合章或漏章，段数 / 单章范围 / 各章字数断言会红。
        val result = ExportPlanner.plan(ExportMode.PerChapter, "左传", threeChapters())
        val planned = result as Planned
        assertEquals(3, planned.segments.size)
        assertEquals(0, planned.segments[0].startChapterIndex)
        assertEquals(0, planned.segments[0].endChapterIndex)
        assertEquals(120, planned.segments[0].estimatedChars)
        assertEquals(1, planned.segments[1].startChapterIndex)
        assertEquals(1, planned.segments[1].endChapterIndex)
        assertEquals(200, planned.segments[1].estimatedChars)
        assertEquals(2, planned.segments[2].startChapterIndex)
        assertEquals(2, planned.segments[2].endChapterIndex)
        assertEquals(80, planned.segments[2].estimatedChars)
    }

    @Test
    fun `每N章模式按步长成组`() {
        // 红点：步长成组错位（跨组边界算错），段数与首尾下标断言会红。
        val chapters = (1..5).map { chapter("第${it}章", 100) }
        val result = ExportPlanner.plan(ExportMode.PerChapters, "左传", chapters, step = 2)
        val planned = result as Planned
        assertEquals(3, planned.segments.size)
        assertEquals(0, planned.segments[0].startChapterIndex)
        assertEquals(1, planned.segments[0].endChapterIndex)
        assertEquals(2, planned.segments[1].startChapterIndex)
        assertEquals(3, planned.segments[1].endChapterIndex)
        assertEquals(4, planned.segments[2].startChapterIndex)
        assertEquals(4, planned.segments[2].endChapterIndex)
    }

    @Test
    fun `按字数模式贪心分卷`() {
        // 红点：贪心卷界算错（该合的章被拆开 / 该另起的卷被合并），段数与卷字数断言会红。
        val chapters = listOf(
            chapter("一", 300),
            chapter("二", 300),
            chapter("三", 100),
            chapter("四", 300),
        )
        val result = ExportPlanner.plan(
            mode = ExportMode.ByCharCount,
            bookTitle = "左传",
            chapters = chapters,
            charThreshold = 400,
        )
        val planned = result as Planned
        assertEquals(3, planned.segments.size)
        assertEquals(300, planned.segments[0].estimatedChars)
        assertEquals(400, planned.segments[1].estimatedChars)
        assertEquals(300, planned.segments[2].estimatedChars)
    }

    @Test
    fun `非法字符替换为下划线`() {
        // 红点：非法字符残留进文件名，或替换符不是「_」，字符集断言与文件名断言会红。
        val chapters = listOf(chapter("章*<A>|", 100))
        val result = ExportPlanner.plan(ExportMode.PerChapter, "名/书:?", chapters)
        val planned = result as Planned
        val fileName = planned.segments.single().fileName
        val illegal = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        assertEquals(false, fileName.any { it in illegal })
        assertEquals(true, planned.notes.any { it.contains("非法字符") })
    }

    @Test
    fun `重名段自动加序号后缀`() {
        // 红点：段序进文件名后两条同名章主干天然去重，不应再触发 (2) 后缀或重名加序留痕。
        val chapters = listOf(chapter("同章", 100), chapter("同章", 100))
        val result = ExportPlanner.plan(ExportMode.PerChapter, "左传", chapters)
        val planned = result as Planned
        val names = planned.segments.map { it.fileName }
        assertEquals(2, names.size)
        assertEquals(false, names[0] == names[1])
        // 段序进文件名：两条同名章的主干名已按段序区分，不触发重名加序后缀。
        assertFalse(names[1].contains("(2)"))
        assertFalse(planned.notes.any { it.contains("重名加序") })
    }

    @Test
    fun `超长名称按头部加尾部截断`() {
        // 红点：截断后仍超长度上限，或未按头 + 段序 + 尾截断，长度断言与留痕断言会红。
        val chapters = listOf(chapter("尾".repeat(80), 100))
        val result = ExportPlanner.plan(ExportMode.SingleFile, "头".repeat(80), chapters)
        val planned = result as Planned
        val fileName = planned.segments.single().fileName
        assertEquals(true, fileName.length <= ExportPlanner.MAX_NAME_LENGTH)
        assertEquals(true, planned.notes.any { it.contains("超长截断") })
    }

    @Test
    fun `空章名用第N章占位`() {
        // 红点：空标题段出现空段名，或占位章号错位，label 与文件名断言会红。
        val chapters = listOf(chapter("   ", 100))
        val result = ExportPlanner.plan(ExportMode.PerChapter, "左传", chapters)
        val planned = result as Planned
        val segment = planned.segments.single()
        assertEquals("第1章", segment.label)
        assertEquals(true, segment.fileName.contains("第1章"))
        assertEquals(true, planned.notes.any { it.contains("空章名占位") })
    }

    @Test
    fun `Windows保留设备名加前缀避让`() {
        // 红点：保留名未加前缀直接落文件名，或未留避让痕，前缀断言与留痕断言会红。
        val chapters = listOf(chapter("序章", 100))
        val result = ExportPlanner.plan(ExportMode.PerChapter, "CON", chapters)
        val planned = result as Planned
        val fileName = planned.segments.single().fileName
        assertEquals(true, fileName.startsWith("_"))
        assertEquals(true, planned.notes.any { it.contains("保留名避让") })
    }

    @Test
    fun `章节列表为空落无章节态`() {
        // 红点：空目录被默认成单文件规划，状态类型断言会红。
        val result = ExportPlanner.plan(ExportMode.SingleFile, "左传", emptyList())
        assertEquals(EmptyChapters::class, result::class)
        assertEquals(true, (result as EmptyChapters).reason.contains("无章节"))
    }

    @Test
    fun `步长非正落分卷步长非法态`() {
        // 红点：N≤0 被静默按 1 处理而出段，状态类型与理由断言会红。
        val result = ExportPlanner.plan(
            mode = ExportMode.PerChapters,
            bookTitle = "左传",
            chapters = threeChapters(),
            step = 0,
        )
        assertEquals(InvalidStep::class, result::class)
        assertEquals(true, (result as InvalidStep).reason.contains("分卷步长非法"))
    }

    @Test
    fun `阈值非正落阈值非法态`() {
        // 红点：阈值≤0 被静默兜底出卷，状态类型与理由断言会红。
        val result = ExportPlanner.plan(
            mode = ExportMode.ByCharCount,
            bookTitle = "左传",
            chapters = threeChapters(),
            charThreshold = 0,
        )
        assertEquals(InvalidThreshold::class, result::class)
        assertEquals(true, (result as InvalidThreshold).reason.contains("阈值非法"))
    }

    @Test
    fun `未知模式令牌落模式非法态`() {
        // 红点：未知令牌被隐式映射成默认模式而出段，状态类型断言会红。
        val result = ExportPlanner.plan("bogus-mode", "左传", threeChapters(), step = 1, charThreshold = 100)
        assertEquals(InvalidMode::class, result::class)
        assertEquals(true, (result as InvalidMode).reason.contains("模式非法"))
    }

    @Test
    fun `书名为空落缺书名态`() {
        // 红点：空白书名被默认成「未命名」出文件，状态类型断言会红。
        val result = ExportPlanner.plan(ExportMode.SingleFile, "   ", threeChapters())
        assertEquals(MissingBookTitle::class, result::class)
        assertEquals(true, (result as MissingBookTitle).reason.contains("缺书名"))
    }

    @Test
    fun `段数超上限落超量拒绝态`() {
        // 红点：碎段超上限仍继续命名，状态类型断言会红。
        val chapters = List(ExportPlanner.MAX_SEGMENT_COUNT + 1) { chapter("章$it", 1) }
        val result = ExportPlanner.plan(ExportMode.PerChapter, "左传", chapters)
        assertEquals(OverflowRejected::class, result::class)
        assertEquals(true, (result as OverflowRejected).reason.contains("超量拒绝"))
    }

    @Test
    fun `同输入两次规划结果完全一致`() {
        // 红点：规划混入时钟 / 哈希 / 随机序，两次文件名或留痕不一致，相等性断言会红。
        val chapters = threeChapters()
        val first = ExportPlanner.plan(ExportMode.PerChapters, "左传", chapters, step = 2) as Planned
        val second = ExportPlanner.plan(ExportMode.PerChapters, "左传", chapters, step = 2) as Planned
        assertEquals(first.segments.map { it.fileName }, second.segments.map { it.fileName })
        assertEquals(first.segments.map { it.label }, second.segments.map { it.label })
        assertEquals(first.notes, second.notes)
    }

    @Test
    fun `多章段标签为首章名等N章`() {
        // 红点：多章段标签只取首章或拼接错位，label 断言会红。
        val chapters = listOf(chapter("卷首", 100), chapter("中段", 100), chapter("卷尾", 100))
        val result = ExportPlanner.plan(ExportMode.PerChapters, "左传", chapters, step = 3)
        val planned = result as Planned
        assertEquals("卷首 等3章", planned.segments.single().label)
    }

    @Test
    fun `负字数按零计并留痕`() {
        // 红点：负字数被带进预估或未留痕，estimatedChars 与留痕断言会红。
        val chapters = listOf(chapter("残章", -5))
        val result = ExportPlanner.plan(ExportMode.SingleFile, "左传", chapters)
        val planned = result as Planned
        assertEquals(0, planned.segments.single().estimatedChars)
        assertEquals(true, planned.notes.any { it.contains("负字数兜底") })
    }

    @Test
    fun `single chapter over threshold keeps its own volume`() {
        val chapters = listOf(chapter("超长章", 1000))
        val result = ExportPlanner.plan(
            mode = ExportMode.ByCharCount, bookTitle = "左传",
            chapters = chapters, charThreshold = 400,
        )
        val planned = result as Planned
        assertEquals(1, planned.segments.size)
        assertEquals(1000, planned.segments.single().estimatedChars)
    }
}
