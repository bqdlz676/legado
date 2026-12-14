package io.legado.app.ui.book.bookmark

import android.app.Application
import android.net.Uri
import io.legado.app.base.BaseViewModel
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.utils.FileDoc
import io.legado.app.utils.GSON
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.writeToOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AllBookmarkViewModel(application: Application) : BaseViewModel(application) {


    /**
     * 导出书签
     */
    fun exportBookmark(treeUri: Uri) {
        execute {
            val dateFormat = SimpleDateFormat("yyMMddHHmmss", Locale.getDefault())
            val fileName = "bookmark-${dateFormat.format(Date())}.json"
            val dirDoc = FileDoc.fromUri(treeUri, true)
            dirDoc.createFileIfNotExist(fileName).openOutputStream().getOrThrow().use {
                GSON.writeToOutputStream(it, appDb.bookmarkDao.all)
            }
        }.onError {
            AppLog.put("导出失败\n${it.localizedMessage}", it, true)
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_ERROR)
        }.onSuccess {
            context.toastOnUi("导出成功")
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_SUCCESS)
        }
    }


    fun exportBookmarkMd(treeUri: Uri) {
        execute {
            val dateFormat = SimpleDateFormat("yyMMddHHmmss", Locale.getDefault())
            val fileName = "bookmark-${dateFormat.format(Date())}.md"
            val dirDoc = FileDoc.fromUri(treeUri, true)
            val fileDoc = dirDoc.createFileIfNotExist(fileName).openOutputStream().getOrThrow()
            fileDoc.use { outputStream ->
                var name = ""
                var author = ""
                appDb.bookmarkDao.all.forEach {
                    if (it.bookName != name && it.bookAuthor != author) {
                        name = it.bookName
                        author = it.bookAuthor
                        outputStream.write("## ${it.bookName} ${it.bookAuthor}\n\n".toByteArray())
                    }
                    outputStream.write("#### ${it.chapterName}\n\n".toByteArray())
                    outputStream.write("###### 原文\n ${it.bookText}\n\n".toByteArray())
                    outputStream.write("###### 摘要\n ${it.content}\n\n".toByteArray())
                }
            }
        }.onError {
            AppLog.put("导出失败\n${it.localizedMessage}", it, true)
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_ERROR)
        }.onSuccess {
            context.toastOnUi("导出成功")
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_SUCCESS)
        }
    }

    /**
     * 批量真删：勾选条目回书签表；删除结果由全量 Flow 自动推回列表，VM 内不造删除快照。
     *
     * 〔边界〕DAO 抛错收口 [AppLog]，已落库部分不回滚、不假报全量。
     */
    fun deleteSelected(bookmarks: List<Bookmark>, onSuccess: (Int) -> Unit) {
        execute {
            if (bookmarks.isNotEmpty()) appDb.bookmarkDao.delete(*bookmarks.toTypedArray())
            bookmarks.size
        }.onSuccess { onSuccess(it) }
            .onError { AppLog.put("批量删除书签失败\n${it.localizedMessage}", it, true) }
    }

}