package io.legado.app.ui.book.read.ink

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.entities.TextChapter

/**
 * 对照阅读宿主（Y-04 接线件）：把 [ParallelReadingPanel] 挂到独立全屏 Activity，由阅读页菜单进入。
 *
 * 只读口径：本类只采集当前章节既有排版正文与本章既有批注，不写回章节进度、字号、主题、
 * 翻页模式等任何阅读状态；退出（系统返回键 / 回退栈出栈）后阅读页状态原样保留。
 *
 * 数据口径：
 * - 底本：[ReadBook.curTextChapter] 既有排版结果 [TextChapter.getContent]；章节尚未加载时为空串，
 *   由面板自身出「底本无正文」兜底，不在宿主层伪造正文。
 * - 注本 variants：本章带批注（note 非空）的既有高亮条目，一条批注拼成「原文：批注」一行；
 *   无批注则返回空列表，面板自带「暂无对照本」空态。后续若落章节级异文 / 注本快照源，
 *   只改 [buildVariants] 的取数口径，面板契约不动。
 */
class ParallelReadingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 底本取当前章节既有排版结果；章节缺失 / 未排版时 body 为空串，交面板空态兜底。
        val chapter = ReadBook.curTextChapter
        val base = ParallelText(
            id = chapter?.chapter?.url.orEmpty(),
            editionName = chapter?.title?.ifBlank { ParallelReadingTokens.BASE_LABEL }
                ?: ParallelReadingTokens.BASE_LABEL,
            body = chapter?.getContent().orEmpty(),
        )
        val variants = buildVariants(chapter)

        setContent {
            ParallelReadingPanel(
                base = base,
                variants = variants,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    /**
     * 注本装配：只读进程内既有批注内存表，不落库、不反查阅读设置；
     * 匹配口径为当前书 + 当前章节（chapterUrl 或章节名任一命中），批注为空则整条忽略。
     */
    private fun buildVariants(chapter: TextChapter?): List<ParallelText> {
        if (chapter == null) return emptyList()
        val bookUrl = ReadBook.book?.bookUrl.orEmpty()
        val notes = ReadBook.highlights
            .filter {
                it.bookUrl == bookUrl &&
                    (it.chapterUrl == chapter.chapter.url || it.chapterName == chapter.title)
            }
            .filter { it.note.isNotBlank() }
            .map { "${it.bookText.trim()}：${it.note.trim()}" }
        if (notes.isEmpty()) return emptyList()
        return listOf(
            ParallelText(
                id = "chapter_notes",
                editionName = "批注注本",
                body = notes.joinToString("\n"),
            ),
        )
    }
}
