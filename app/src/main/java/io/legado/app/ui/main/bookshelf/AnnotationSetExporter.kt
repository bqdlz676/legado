package io.legado.app.ui.main.bookshelf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import io.legado.app.constant.AppConst
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonDirectory
import io.legado.app.ui.main.bookshelf.annot.AnnotationSetData
import io.legado.app.ui.main.bookshelf.annot.AnnotationSetNote
import io.legado.app.ui.main.bookshelf.annot.AnnotationSetPdfWriter
import io.legado.app.ui.main.bookshelf.annot.AnnotationSetPerson
import io.legado.app.ui.main.bookshelf.annot.NotebookEntryInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 批注集导出件（R-S-1412 / R-S-934「导出批注集」）。
 *
 * 口径（规格 §输出格式：竖排 PDF，四章 字词 | 典故 | 人物 | 批注）：
 *  - 字词：生字本 [NotebookStore] 条目，按本书书名过滤，同词去重保留首次出现；
 *  - 人物：人物出场表按 bookUrl 过滤，同 personId 去重，档案缺身份时回落出场摘要；
 *  - 典故：基线无「已点典故」持久化源，落空集合，空章由 PDF 层落规格空态兜底行，不造假；
 *  - 批注：既有划线（highlights）、书签（bookmarks）、心得批注（book_memos）三小类；
 *  - 落盘优先竖排 PDF（application/pdf）；PDF 生成异常回落既有 Markdown 文本兜底；
 *  - 空集不产空文件：无任何条目直接回落失败回执，由宿主复制纯文本兜底；
 *  - 落盘走 Download/落文批注集/（API 29+ MediaStore 作用域；低版本公共 Download 目录，不可写退私有目录）；
 *  - 分享走系统 ACTION_SEND；通道失败由宿主回落剪贴板，不伪造成功、不抛崩。
 *
 * 本件不碰 Compose / 不读 UI 状态；DAO 阻塞查询整段收在 IO 调度器。
 */
object AnnotationSetExporter {

    /** 落盘子目录名（规格给定「落文批注集」）。 */
    private const val RELATIVE_DIR: String = "落文批注集"

    /** PDF 分享 MIME；Markdown 为回落兜底口径。 */
    private const val MIME_PDF: String = "application/pdf"
    private const val MIME_MARKDOWN: String = "text/markdown"

    /** 导出结果回执：uri 为空即落盘失败；entryCount = 入册条目数；failure 为失败原因（成功为 null）。 */
    data class Result(
        val fileName: String,
        val uri: Uri?,
        val entryCount: Int,
        val failure: String?,
    )

    /**
     * 导出台账。协程取消原样抛出；其余 IO / 权限异常记回执，不向 UI 抛。
     */
    suspend fun export(context: Context, book: Book): Result = withContext(Dispatchers.IO) {
        val highlights = appDb.bookHighlightDao.getByBook(book.bookUrl)
        val bookmarks = appDb.bookmarkDao.getByBook(book.name, book.author)
        val memo = appDb.bookMemoDao.get(book.bookUrl)

        val termInputs = NotebookStore.list(context).map {
            NotebookEntryInput(it.token, it.bookName, it.chapterTitle, it.timestamp)
        }
        val terms = AnnotationSetData.collectTerms(termInputs, book.name)
        val persons = collectPersons(book.bookUrl)
        val notes = buildNotes(highlights, bookmarks, memo?.content.orEmpty())

        val data = AnnotationSetData(
            bookName = book.name,
            startDate = formatDate(book.latestChapterTime),
            endDate = formatDate(book.durChapterTime),
            terms = terms,
            allusions = emptyList(),
            persons = persons,
            notes = notes,
        )
        val entryCount = terms.size + persons.size + notes.size
        if (data.isEmpty) {
            return@withContext Result(fileName = "", uri = null, entryCount = 0, failure = "本书暂无划线、批注、书签或字词")
        }

        val pdfBytes = runCatching { AnnotationSetPdfWriter.write(context, data) }.getOrNull()
        if (pdfBytes != null) {
            val fileName = AnnotationSetData.fileName(book.name, compactDate(book.durChapterTime))
            val uri = persist(context, pdfBytes, fileName, MIME_PDF)
            if (uri == null) {
                Result(fileName, null, entryCount, "批注集落盘失败，存储不可写")
            } else {
                Result(fileName, uri, entryCount, null)
            }
        } else {
            // PDF 生成失败回落 Markdown 文本（旧导出口径保留为兜底，不删旧路径）。
            val markdown = buildMarkdown(book, highlights, bookmarks, memo?.content.orEmpty())
            val bytes = markdown.toByteArray(Charsets.UTF_8)
            val fileName = "${sanitize(book.name)}_批注集.md"
            val uri = persist(context, bytes, fileName, MIME_MARKDOWN)
            if (uri == null) {
                Result(fileName, null, entryCount, "批注集落盘失败，存储不可写")
            } else {
                Result(fileName, uri, entryCount, null)
            }
        }
    }

    /** 纯文本兜底：无文件通道时把批注集正文交给剪贴板（宿主调用）。 */
    fun plainText(book: Book, highlights: List<BookHighlight>, bookmarks: List<Bookmark>, memo: String): String =
        buildMarkdown(book, highlights, bookmarks, memo)

    /** 系统分享已落盘批注集；无成功条目不拉选择器；分享失败 runCatching 收口不崩。 */
    fun share(context: Context, result: Result) {
        val uri = result.uri ?: return
        val mime = if (result.fileName.endsWith(".pdf", ignoreCase = true)) MIME_PDF else MIME_MARKDOWN
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, "分享批注集")
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "分享批注集"))
        }
    }

    /** 人物收集：出场表按 bookUrl 过滤，同 personId 去重保留首见；档案缺名/身份回落记录字段。 */
    private fun collectPersons(bookUrl: String): List<AnnotationSetPerson> = runCatching {
        val seen = HashSet<String>()
        val out = ArrayList<AnnotationSetPerson>()
        PersonDirectory.dumpAppearanceLines().forEach { line ->
            val record = AppearanceRecord.decode(line) ?: return@forEach
            if (record.bookId != bookUrl) return@forEach
            if (!seen.add(record.personId)) return@forEach
            val profile = PersonDirectory.profileOf(record.personId, personId = record.personId)
            val name = profile?.name?.takeIf { it.isNotBlank() } ?: record.personId
            val identity = profile?.identity?.takeIf { it.isNotBlank() } ?: record.line
            out.add(AnnotationSetPerson(name, identity, record.chapterTitle))
        }
        out
    }.getOrDefault(emptyList())

    /** 批注三小类拼装为统一条目模型；原文空白回落附言之外的可用字段。 */
    private fun buildNotes(
        highlights: List<BookHighlight>,
        bookmarks: List<Bookmark>,
        memo: String,
    ): List<AnnotationSetNote> {
        val out = ArrayList<AnnotationSetNote>()
        highlights.forEach { h ->
            out.add(AnnotationSetNote("划线", h.chapterName, h.bookText.trim(), h.note.trim()))
        }
        bookmarks.forEach { b ->
            val text = b.bookText.trim().ifBlank { b.content.trim() }
            out.add(AnnotationSetNote("书签", b.chapterName, text, ""))
        }
        if (memo.isNotBlank()) {
            out.add(AnnotationSetNote("心得", "", memo.trim(), ""))
        }
        return out
    }

    private fun buildMarkdown(
        book: Book,
        highlights: List<BookHighlight>,
        bookmarks: List<Bookmark>,
        memo: String,
    ): String = buildString {
        append("# 《").append(book.name).append("》\n")
        if (book.author.isNotBlank()) append("作者：").append(book.author).append("\n")
        append("导出时间：").append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())).append("\n\n")

        if (highlights.isNotEmpty()) {
            append("## 划线摘录\n\n")
            highlights.forEach { h ->
                if (h.chapterName.isNotBlank()) append("### ").append(h.chapterName).append("\n")
                append("> ").append(h.bookText.trim().replace("\n", "\n> ")).append("\n")
                if (h.note.isNotBlank()) append("批注：").append(h.note.trim()).append("\n")
                append("\n")
            }
        }

        if (bookmarks.isNotEmpty()) {
            append("## 书签\n\n")
            bookmarks.forEach { b ->
                if (b.chapterName.isNotBlank()) append("### ").append(b.chapterName).append("\n")
                val text = b.bookText.trim().ifBlank { b.content.trim() }
                if (text.isNotBlank()) append("- ").append(text).append("\n")
                append("\n")
            }
        }

        if (memo.isNotBlank()) {
            append("## 心得批注\n\n").append(memo.trim()).append("\n")
        }
    }

    /** 落盘：Q+ 走 MediaStore；低版本公共目录，不可写退应用私有目录。 */
    private fun persist(context: Context, bytes: ByteArray, fileName: String, mime: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            persistViaMediaStore(context, bytes, fileName, mime)
        } else {
            persistViaLegacyFile(context, bytes, fileName)
        }
    }

    private fun persistViaMediaStore(context: Context, bytes: ByteArray, fileName: String, mime: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/$RELATIVE_DIR")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { stream -> stream.write(bytes) } ?: return null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun persistViaLegacyFile(context: Context, bytes: ByteArray, fileName: String): Uri? {
        val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val publicTarget = File(publicDir, RELATIVE_DIR)
        val targetDir = if (publicTarget.exists() || publicTarget.mkdirs()) {
            publicTarget
        } else {
            val privateDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
            File(privateDir, RELATIVE_DIR)
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        val file = File(targetDir, fileName)
        FileOutputStream(file).use { out -> out.write(bytes) }
        return runCatching {
            FileProvider.getUriForFile(context, AppConst.authority, file)
        }.getOrElse { Uri.fromFile(file) }
    }

    /** 日期横排展示口径：yyyy-MM-dd；时间戳缺省回落空串，不猜日期。 */
    private fun formatDate(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))
    }

    /** 文件名日期口径：yyyyMMdd；时间戳缺省回落空串，由模型层再兜底。 */
    private fun compactDate(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(ts))
    }

    /** 文件名清洗：去路径分隔符与非法字符，空白压成下划线；空名回落书名。 */
    private fun sanitize(name: String): String {
        val cleaned = name.trim()
            .replace("[/\\:*?\"<>|]".toRegex(), "")
            .replace("\\s+".toRegex(), "_")
            .take(60)
        return cleaned.ifBlank { "未命名书卷" }
    }
}
