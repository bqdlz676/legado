package io.legado.app.ui.main.bookshelf.annot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

/**
 * 批注集竖排 PDF 写出器（原生 [PdfDocument] + Canvas，不依赖第三方库）。
 *
 * 版式契约：
 * - A4 竖版纸白；封面书名大号竖排 + 阅读起止日期 + 「落文 · 阅读笔记」；
 * - 四章 字词 | 典故 | 人物 | 批注，每章首页竖排章标题；正文竖排逐列、右起向左；
 *   字义/说明横排小字注在条目旁侧；空章落空态兜底行；
 * - 字体优先 assets/fonts/NotoSerifSC-Regular.otf，不可用回落系统 serif；
 * - 全程 runCatching 收口：失败返回 null，由宿主回落 Markdown，不向 UI 抛崩。
 */
object AnnotationSetPdfWriter {

    /** 版式常量集中处：PdfDocument 单位为 pt，字号/边距不内联散落。 */
    private object Layout {
        const val PAGE_WIDTH = 595f              // A4 宽 pt
        const val PAGE_HEIGHT = 842f             // A4 高 pt
        const val MARGIN = 48f                   // 四周边距
        const val BAND_WIDTH = 66f               // 单条目横带宽：主字居左半，旁注居右半横排换行
        const val COVER_TITLE_SIZE = 40f         // 封面书名字号
        const val COVER_META_SIZE = 13f          // 封面日期/落款字号
        const val CHAPTER_TITLE_SIZE = 26f       // 章标题字号
        const val BODY_SIZE = 17f                // 正文字号
        const val NOTE_SIZE = 10f                // 旁注小字字号
        const val CHAR_GAP = 8f                  // 竖排字距
        const val COLUMN_GAP = 24f               // 列距（右起向左）
        const val NOTE_LINE_GAP = 4f             // 旁注行距
        const val NOTE_GAP = 6f                  // 主字列与右侧旁注列间距，避免两列文字叠印
        const val MAX_CHARS_PER_COLUMN = 26      // 单列正文字数上限，超出另起列
    }

    private const val FONT_ASSET = "fonts/NotoSerifSC-Regular.otf"

    /** 写出 PDF 字节；任何异常返回 null（宿主回落 Markdown 路径）。 */
    fun write(context: Context, data: AnnotationSetData): ByteArray? = runCatching {
        val typeface = loadTypeface(context)
        val pdf = PdfDocument()
        try {
            renderCover(pdf, data, typeface)
            renderChapters(pdf, data, typeface)
            val out = ByteArrayOutputStream()
            pdf.writeTo(out)
            out.toByteArray()
        } finally {
            // 显式释放原生文档资源，避免中途异常后依赖 GC 回收；close 自身异常吞掉不影响主流程。
            runCatching { pdf.close() }
        }
    }.getOrNull()

    private fun loadTypeface(context: Context): Typeface = runCatching {
        Typeface.createFromAsset(context.assets, FONT_ASSET)
    }.getOrElse { Typeface.SERIF }

    private fun renderCover(pdf: PdfDocument, data: AnnotationSetData, typeface: Typeface) {
        val info = PdfDocument.PageInfo.Builder(
            Layout.PAGE_WIDTH.toInt(),
            Layout.PAGE_HEIGHT.toInt(),
            1,
        ).create()
        val page = pdf.startPage(info)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.BLACK
            textSize = Layout.COVER_TITLE_SIZE
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.DKGRAY
            textSize = Layout.COVER_META_SIZE
        }

        // 书名大号竖排，居中起于页面上三分之一处。
        val cx = Layout.PAGE_WIDTH / 2f
        var y = Layout.PAGE_HEIGHT * 0.22f
        data.bookName.forEach { ch ->
            canvas.drawText(ch.toString(), cx, y + Layout.COVER_TITLE_SIZE, titlePaint)
            y += Layout.COVER_TITLE_SIZE + Layout.CHAR_GAP
        }

        // 阅读起止日期横排居中；落款固定文案置底。
        val dateLine = listOf(data.startDate, data.endDate)
            .filter { it.isNotBlank() }
            .joinToString(" 至 ")
        if (dateLine.isNotBlank()) {
            canvas.drawText(dateLine, Layout.PAGE_WIDTH / 2f, Layout.PAGE_HEIGHT - 120f, metaPaint)
        }
        val footer = AnnotationSetData.COVER_FOOTER
        canvas.drawText(footer, Layout.PAGE_WIDTH / 2f, Layout.PAGE_HEIGHT - 76f, metaPaint)
        pdf.finishPage(page)
    }

    private fun renderChapters(pdf: PdfDocument, data: AnnotationSetData, typeface: Typeface) {
        val flow = ChapterFlow(pdf, typeface)
        AnnotationSetData.chapterTitles.forEachIndexed { index, title ->
            flow.chapterTitle(title)
            when (index) {
                0 -> data.terms.forEach { flow.block(it.token, noteSource(it.source)) }
                1 -> data.allusions.forEach { flow.block(it.word, noteAllusion(it.meaning, it.source)) }
                2 -> data.persons.forEach { flow.block(it.name, notePerson(it.identity, it.chapter)) }
                else -> data.notes.forEach { flow.block(it.text, noteAnnotation(it.kind, it.chapterName, it.note)) }
            }
            if (data.chapterEmpty(index)) {
                flow.block(AnnotationSetData.EMPTY_CHAPTER_LABEL, "")
            }
        }
        flow.finish()
    }

    private fun noteSource(source: String): String =
        if (source.isBlank()) "" else "出处：$source"

    private fun noteAllusion(meaning: String, source: String): String =
        listOf(meaning.trim(), source.takeIf { it.isNotBlank() }?.let { "出处：$it" })
            .filterNotNull()
            .filter { it.isNotEmpty() }
            .joinToString("　")

    private fun notePerson(identity: String, chapter: String): String =
        listOf(identity.trim(), chapter.takeIf { it.isNotBlank() })
            .filterNotNull()
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

    private fun noteAnnotation(kind: String, chapterName: String, note: String): String =
        listOf(
            kind.takeIf { it.isNotBlank() }?.let { "【$it】" },
            chapterName.takeIf { it.isNotBlank() },
            note.takeIf { it.isNotBlank() }?.let { "批注：$it" },
        ).filterNotNull().filter { it.isNotEmpty() }.joinToString("　")

    /**
     * 竖排分栏流水：右起逐列，列满换左列，页满另起页；主字竖排居横带左半，
     * 旁注横排小字居横带右半、逐行换行。状态全部私有，不跨章泄漏。
     */
    private class ChapterFlow(
        private val pdf: PdfDocument,
        typeface: Typeface,
    ) {
        private var page: PdfDocument.Page? = null
        private var bandRightX = 0f
        private var cursorY = 0f
        private var pageNo = 1

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.BLACK
            textSize = Layout.BODY_SIZE
        }
        private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.DKGRAY
            textSize = Layout.NOTE_SIZE
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.BLACK
            textSize = Layout.CHAPTER_TITLE_SIZE
        }

        /** 每章另起首页，章标题竖排于最右列。 */
        fun chapterTitle(title: String) {
            startPage()
            val cx = bandRightX - Layout.BAND_WIDTH / 2f
            var y = Layout.MARGIN
            title.forEach { ch ->
                canvas()?.drawText(ch.toString(), cx, y + Layout.CHAPTER_TITLE_SIZE, titlePaint)
                y += Layout.CHAPTER_TITLE_SIZE + Layout.CHAR_GAP
            }
            // 标题独占一列，正文从其左起一列。
            bandRightX -= Layout.BAND_WIDTH + Layout.COLUMN_GAP
            cursorY = Layout.MARGIN
        }

        /** 画一个条目：主字竖排，旁注横排；主字过长按单列上限切段续列。 */
        fun block(main: String, note: String) {
            // ifEmpty 兜底值必须与接收者同为 String；再 toList 得到 List<Char>，chunked 切段后 chunk.size / Char 遍历才类型自洽。
            val chars = main.filter { !it.isWhitespace() }.ifEmpty { "—" }.toList()
            val noteLines = wrapNote(note)
            var noteAttached = false
            chars.chunked(Layout.MAX_CHARS_PER_COLUMN).forEach { chunk ->
                val noteForChunk = if (noteAttached) emptyList() else noteLines
                noteAttached = true
                val height = chunk.size * (Layout.BODY_SIZE + Layout.CHAR_GAP) +
                    noteForChunk.size * (Layout.NOTE_SIZE + Layout.NOTE_LINE_GAP)
                if (cursorY + height > Layout.PAGE_HEIGHT - Layout.MARGIN) {
                    nextColumn()
                }
                // 主字列居中于横带左半；旁注列起于主字列右侧（规格 §44：字义横排小字注在右侧），两列以 NOTE_GAP 隔开不叠印。
                val mainCx = bandRightX - Layout.BAND_WIDTH * 3 / 4f
                val noteX = bandRightX - Layout.BAND_WIDTH / 2f + Layout.NOTE_GAP
                var y = cursorY
                chunk.forEach { ch ->
                    canvas()?.drawText(ch.toString(), mainCx, y + Layout.BODY_SIZE, bodyPaint)
                    y += Layout.BODY_SIZE + Layout.CHAR_GAP
                }
                noteForChunk.forEach { line ->
                    y += Layout.NOTE_LINE_GAP
                    canvas()?.drawText(line, noteX, y + Layout.NOTE_SIZE, notePaint)
                    y += Layout.NOTE_SIZE
                }
                cursorY = y + Layout.COLUMN_GAP
            }
        }

        fun finish() {
            page?.let { pdf.finishPage(it) }
            page = null
        }

        private fun nextColumn() {
            bandRightX -= Layout.BAND_WIDTH + Layout.COLUMN_GAP
            cursorY = Layout.MARGIN
            if (bandRightX - Layout.BAND_WIDTH < Layout.MARGIN) startPage()
        }

        private fun startPage() {
            page?.let { pdf.finishPage(it) }
            pageNo++
            val info = PdfDocument.PageInfo.Builder(
                Layout.PAGE_WIDTH.toInt(),
                Layout.PAGE_HEIGHT.toInt(),
                pageNo,
            ).create()
            page = pdf.startPage(info)
            canvas()?.drawColor(Color.WHITE)
            bandRightX = Layout.PAGE_WIDTH - Layout.MARGIN
            cursorY = Layout.MARGIN
        }

        /** 画布随页面非空才取：page 为空（装配异常路径）时返回 null，调用点安全跳过，不再强解包 NPE。 */
        private fun canvas(): Canvas? = page?.canvas

        private fun wrapNote(text: String): List<String> {
            if (text.isBlank()) return emptyList()
            // 旁注仅占横带右半，换行字数按右半可用宽度折算，避免注文溢出主字列或超出横带右缘。
            val noteWidth = Layout.BAND_WIDTH / 2f - Layout.NOTE_GAP
            val maxChars = (noteWidth / Layout.NOTE_SIZE).toInt().coerceAtLeast(1)
            return text.trim().chunked(maxChars)
        }
    }
}
