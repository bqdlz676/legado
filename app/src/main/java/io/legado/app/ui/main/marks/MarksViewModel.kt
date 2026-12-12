package io.legado.app.ui.main.marks

import android.app.Application
import android.net.Uri
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.toastOnUi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 书摘管理页 ViewModel：单条删除与文本导出。
 *
 * 〔数据源〕全部回真实 DAO：书签 `appDb.bookmarkDao`、划线 `appDb.bookHighlightDao`；
 * 不在 ViewModel 内造假数据快照。导出走 SAF 选目录建文件写流，回显文件名 / 路径 / 体积。
 */
class MarksViewModel(application: Application) : BaseViewModel(application) {

    /**
     * 单条真删：书签回书签表，划线回划线表；删除成功回调交 Activity 刷新列表。
     *
     * 〔边界〕划线表无「全量 Flow」，删除后需 Activity 手动重查；DAO 抛错收口
     * [AppLog] 与可读 toast，不把整页打成死态。
     */
    fun delete(entry: MarkEntry, onSuccess: () -> Unit) {
        execute {
            when (entry) {
                is MarkEntry.BookmarkEntry -> appDb.bookmarkDao.delete(entry.bookmark)
                is MarkEntry.HighlightEntry -> appDb.bookHighlightDao.delete(entry.highlight)
            }
        }.onSuccess { onSuccess() }
            .onError { AppLog.put("删除书摘失败\n${it.localizedMessage}", it, true) }
    }

    /**
     * 导出全部书摘为纯文本：SAF 选目录 → 建文件 → 写流；成功回显文件名、路径与体积，
     * 失败收口日志 + toast，不留假成功。空列表不写空文件，直接提示。
     */
    fun exportMarks(treeUri: Uri, entries: List<MarkEntry>) {
        if (entries.isEmpty()) {
            context.toastOnUi("暂无书摘可导出")
            return
        }
        execute {
            val dateFormat = SimpleDateFormat("yyMMddHHmmss", Locale.getDefault())
            val fileName = "marks-${dateFormat.format(Date())}.txt"
            val dirDoc = FileDoc.fromUri(treeUri, true)
            val fileDoc = dirDoc.createFileIfNotExist(fileName)
            val body = buildMarksText(entries)
            val bytes = body.toByteArray(Charsets.UTF_8)
            fileDoc.openOutputStream().getOrThrow().use { output ->
                output.write(bytes)
            }
            // 体积优先读回文档长度；读不到时回落本地写出字节数，保证回显不为 0。
            val readBackSize = runCatching { FileDoc.fromUri(fileDoc.uri, false).size }
                .getOrDefault(bytes.size)
            ExportResult(
                name = fileDoc.name,
                path = fileDoc.uri.toString(),
                size = readBackSize.coerceAtLeast(bytes.size),
            )
        }.onSuccess { result ->
            context.toastOnUi(
                "已导出 ${result.name}（${ConvertUtils.formatFileSize(result.size)}）\n${result.path}"
            )
        }.onError {
            AppLog.put("导出书摘失败\n${it.localizedMessage}", it, true)
            context.toastOnUi("导出失败，稍后再试")
        }
    }

    /** 文本装配：按书分组，原文 / 批注 / 时间逐条目落盘；批注为空不占行。 */
    private fun buildMarksText(entries: List<MarkEntry>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val sb = StringBuilder()
        var currentBook = ""
        entries.forEach { entry ->
            val bookKey = "${entry.bookName} ${entry.bookAuthor}"
            if (bookKey != currentBook) {
                currentBook = bookKey
                sb.append("## ${entry.bookName} ${entry.bookAuthor}\n\n")
            }
            sb.append("### ${entry.chapterName.ifBlank { "未命名章节" }}\n\n")
            sb.append("【类型】${if (entry.type == MarkFilter.BOOKMARK) "书签" else "划线"}\n")
            sb.append("【原文】${entry.excerpt}\n")
            if (entry.note.isNotBlank()) {
                sb.append("【批注】${entry.note}\n")
            }
            sb.append("【时间】${dateFormat.format(Date(entry.time))}\n\n")
        }
        return sb.toString()
    }

    private data class ExportResult(val name: String, val path: String, val size: Long)
}
