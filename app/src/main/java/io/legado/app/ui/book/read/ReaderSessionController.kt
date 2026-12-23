package io.legado.app.ui.book.read

import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.data.entities.BookProgress
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.update
import io.legado.app.help.storage.Backup
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.book.read.ink.PackMissingHintConnector
import io.legado.app.utils.getPrefString
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 阅读会话收尾控制器：缺包提示 / 上次进度恢复确认 / 进度同步确认 / 定时备份 / 读完回调 / 熄屏超时，
 * 纯搬移自 [ReadBookActivity]；方法体、分支顺序与注释逐字保留。
 * 宿主 Activity / Context 扩展调用经 [activity] 透传；与生命周期骨架共享的状态件（backupJob、
 * screenTimeOut、confirmRestoreProcess）留在 Activity 并提权 internal，控制器经 activity. 直读直写，
 * 不新增第二份状态真值。
 */
internal class ReaderSessionController(private val activity: ReadBookActivity) {

    /** 已提示过缺包的书籍 bookUrl；同一本书只提示一次，换书后按新 bookUrl 重新判定（口径同 InkReadActivity）。 */
    private var hintedBookUrl: String? = null

    /** 进度同步确认对话框句柄：云端进度覆盖本地前可取消，重弹先 dismiss 旧框。 */
    private var syncDialog: AlertDialog? = null

    /**
     * 缺包提示：书籍归属未安装数据包时弹可操作提示（去补齐 → 跳数据馆）。
     * 判定 / 跳转口径复用 [PackMissingHintConnector]，与 InkReadActivity 同口径，旧壳不另写匹配规则；
     * 同一本书只提示一次。
     */
    internal fun checkMissingPackHint() {
        val book = ReadBook.book ?: return
        if (hintedBookUrl == book.bookUrl) return
        hintedBookUrl = book.bookUrl
        when (val state = PackMissingHintConnector.evaluate(book)) {
            is PackMissingHintConnector.PackHintState.Absent -> Unit
            is PackMissingHintConnector.PackHintState.Present -> showMissingPackHint(state)
        }
    }

    /** 缺包提示框：主按钮跳数据馆补齐；次按钮关闭，不阻断阅读。 */
    private fun showMissingPackHint(state: PackMissingHintConnector.PackHintState.Present) {
        activity.alert("数据包未安装") {
            setMessage(state.reason)
            positiveButton("去补齐") {
                PackMissingHintConnector.requestOpenDataStore(state.packId, state.reason)
            }
            negativeButton("暂不")
        }
    }

    /* 恢复到 全文搜索/进度条跳转前的位置 */
    internal fun restoreLastBookProcess() {
        if (activity.confirmRestoreProcess == true) {
            ReadBook.restoreLastBookProgress()
        } else if (activity.confirmRestoreProcess == null) {
            activity.alert(R.string.draw) {
                setMessage(R.string.restore_last_book_process)
                yesButton {
                    activity.confirmRestoreProcess = true
                    ReadBook.restoreLastBookProgress() //恢复启动全文搜索前的进度
                }
                noButton {
                    ReadBook.lastBookProgress = null
                    activity.confirmRestoreProcess = false
                }
                onCancelled {
                    ReadBook.lastBookProgress = null
                    activity.confirmRestoreProcess = false
                }
            }
        }
    }

    internal fun sureSyncProgress(progress: BookProgress) {
        activity.alert(R.string.get_book_progress) {
            setMessage(R.string.current_progress_exceeds_cloud)
            okButton {
                ReadBook.setProgress(progress)
            }
            noButton()
        }
    }

    internal fun sureNewProgress(progress: BookProgress) {
        syncDialog?.dismiss()
        syncDialog = activity.alert(R.string.get_book_progress) {
            setMessage(R.string.cloud_progress_exceeds_current)
            okButton {
                ReadAloud.detachReadAloudFollow()
                ReadBook.setProgress(progress)
            }
            noButton()
        }
    }

    internal fun startBackupJob() {
        activity.backupJob?.cancel()
        activity.backupJob = activity.lifecycleScope.launch(IO) {
            delay(300000)
            ReadBook.book?.let {
                AppWebDav.uploadBookProgress(it)
                ensureActive()
                it.update()
                Backup.autoBack(activity)
            }
        }
    }

    internal fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, ReadBook.bookSource, ReadBook.book, ReadBook.curTextChapter?.chapter)
    }

    internal fun upScreenTimeOut() {
        val keepLightPrefer = activity.getPrefString(PreferKey.keepLight)?.toInt() ?: 0
        activity.screenTimeOut = keepLightPrefer * 1000L
        activity.screenOffTimerStart()
    }
}
