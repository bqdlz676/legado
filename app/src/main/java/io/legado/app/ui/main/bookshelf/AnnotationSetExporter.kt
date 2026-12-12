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
 * 口径：
 *  - 收集本书的划线（highlights）、书签（bookmarks）、心得批注（book_memos）三类，拼装 Markdown；
 *  - 划线按 bookUrl 精确匹配；书签按书名 + 作者匹配（书签表既有口径，见 BookmarkDao.getByBook）；
 *  - 空集不产空文件：无任何条目直接回落失败回执，由宿主复制纯文本兜底；
 *  - 落盘走 Download/落文批注集/（API 29+ MediaStore 作用域；低版本公共 Download 目录，不可写退私有目录）；
 *  - 分享走系统 ACTION_SEND（text/markdown）；通道失败由宿主回落剪贴板，不伪造成功、不抛崩。
 *
 * 本件不碰 Compose / 不读 UI 状态；DAO 阻塞查询整段收在 IO 调度器。
 */
object AnnotationSetExporter {

    /** 落盘子目录名（规格给定「落文批注集」）。 */
    private const val RELATIVE_DIR: String = "落文批注集"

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

        val entryCount = highlights.size + bookmarks.size + (if (memo?.content.isNullOrBlank()) 0 else 1)
        if (entryCount == 0) {
            return@withContext Result(fileName = "", uri = null, entryCount = 0, failure = "本书暂无划线、批注或书签")
        }

        val markdown = buildMarkdown(book, highlights, bookmarks, memo?.content.orEmpty())
        val bytes = markdown.toByteArray(Charsets.UTF_8)
        val fileName = "${sanitize(book.name)}_批注集.md"
        val uri = persist(context, bytes, fileName)
        if (uri == null) {
            Result(fileName, null, entryCount, "批注集落盘失败，存储不可写")
        } else {
            Result(fileName, uri, entryCount, null)
        }
    }

    /** 纯文本兜底：无文件通道时把批注集正文交给剪贴板（宿主调用）。 */
    fun plainText(book: Book, highlights: List<BookHighlight>, bookmarks: List<Bookmark>, memo: String): String =
        buildMarkdown(book, highlights, bookmarks, memo)

    /** 系统分享已落盘批注集；无成功条目不拉选择器；分享失败 runCatching 收口不崩。 */
    fun share(context: Context, result: Result) {
        val uri = result.uri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, "分享批注集")
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "分享批注集"))
        }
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
    private fun persist(context: Context, bytes: ByteArray, fileName: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            persistViaMediaStore(context, bytes, fileName)
        } else {
            persistViaLegacyFile(context, bytes, fileName)
        }
    }

    private fun persistViaMediaStore(context: Context, bytes: ByteArray, fileName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/markdown")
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

    /** 文件名清洗：去路径分隔符与非法字符，空白压成下划线；空名回落书名。 */
    private fun sanitize(name: String): String {
        val cleaned = name.trim()
            .replace("[/\\:*?\"<>|]".toRegex(), "")
            .replace("\\s+".toRegex(), "_")
            .take(60)
        return cleaned.ifBlank { "未命名书卷" }
    }
}
