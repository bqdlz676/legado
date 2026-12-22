package io.legado.app.ui.book.read

import android.content.Intent
import android.view.MenuItem
import android.view.View
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isMobi
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.ReadBook
import io.legado.app.model.localBook.EpubFile
import io.legado.app.model.localBook.MobiFile
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.toc.rule.TxtTocRuleDialog
import io.legado.app.ui.highlight.HighlightRuleActivity
import io.legado.app.ui.main.RelationActivity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi

/**
 * 阅读页菜单命令分派控制器：纯搬移自 [ReadBookActivity.onCompatOptionsItemSelected]，
 * 方法体与分支顺序逐字保留；宿主 Activity / Context 扩展调用经 [activity] 透传，
 * 私有控制器与 VM 经 Activity 既有 internal 访问器读写，不新增第二份状态真值。
 */
internal class MenuActionController(private val activity: ReadBookActivity) {

    /**
     * 菜单
     */
    internal fun dispatch(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_reader_more -> {
                val anchor = activity.exposedReadMenu.findViewById<View>(R.id.title_bar)
                    ?: activity.exposedReadMenu
                activity.exposedMenu?.let { activity.readerMenuController.showReaderMoreMenu(anchor, it) }
                return true
            }

            R.id.menu_reader_all_features -> {
                activity.showReaderMenuConfig()
                return true
            }

            R.id.menu_change_source -> activity.readerMenuController.showBookChangeSource()

            R.id.menu_refresh -> activity.readerMenuController.refreshDurChapter()

            R.id.menu_download -> activity.showDownloadDialog()
            R.id.menu_add_bookmark -> activity.bookmarkController.addBookmark()
            R.id.menu_hand_annotate -> activity.inkToolbarController.startHandAnnotation()
            R.id.menu_relation -> activity.startActivity(Intent(activity, RelationActivity::class.java))
            R.id.menu_highlight_rule -> activity.startActivity<HighlightRuleActivity>()
            R.id.menu_simulated_reading -> activity.showSimulatedReading()
            R.id.menu_edit_content -> ContentEditDialog.newInstance()?.let {
                activity.showDialogFragment(it)
            }
            R.id.menu_reimport_source -> activity.readViewModel.prepareSourceReimport()
            R.id.menu_update_toc -> ReadBook.book?.let {
                if (it.isEpub) {
                    BookHelp.clearCache(it)
                    EpubFile.clear()
                }
                if (it.isMobi) {
                    MobiFile.clear()
                }
                activity.loadChapterList(it)
            }

            R.id.menu_enable_replace -> activity.changeReplaceRuleState()
            R.id.menu_manual_replace_rule -> activity.showDialogFragment<ManualReplaceRulesDialog>()
            R.id.menu_re_segment -> ReadBook.book?.let {
                it.setReSegment(!it.getReSegment())
                item.isChecked = it.getReSegment()
                ReadBook.loadContent(false)
            }

            // 评审调试菜单切换分支已下线：旧反转配置勾选与重载正文的注释分支移除，不另挂第二套评审链路

            R.id.menu_del_ruby_tag -> ReadBook.book?.let {
                item.isChecked = !item.isChecked
                if (item.isChecked) {
                    it.addDelTag(Book.rubyTag)
                } else {
                    it.removeDelTag(Book.rubyTag)
                }
                activity.readerMenuController.refreshContentAll(it)
            }

            R.id.menu_del_h_tag -> ReadBook.book?.let {
                item.isChecked = !item.isChecked
                if (item.isChecked) {
                    it.addDelTag(Book.hTag)
                } else {
                    it.removeDelTag(Book.hTag)
                }
                activity.readerMenuController.refreshContentAll(it)
            }

            R.id.menu_page_anim -> activity.showPageAnimConfig {
                activity.readView.upPageAnim()
                ReadBook.loadContent(false)
            }

            R.id.menu_log -> activity.showDialogFragment<AppLogDialog>()
            R.id.menu_toc_regex -> activity.showDialogFragment(
                TxtTocRuleDialog(ReadBook.book?.tocUrl)
            )

            R.id.menu_reverse_content -> ReadBook.book?.let {
                activity.readViewModel.reverseContent(it)
            }

            R.id.menu_set_charset -> activity.showCharsetConfig()
            R.id.menu_image_style -> {
                val imgStyles =
                    arrayListOf(
                        Book.imgStyleDefault, Book.imgStyleFull, Book.imgStyleText,
                        Book.imgStyleSingle
                    )
                activity.selector(
                    R.string.image_style,
                    imgStyles
                ) { _, index ->
                    val imageStyle = imgStyles[index]
                    ReadBook.book?.setImageStyle(imageStyle)
                    if (imageStyle == Book.imgStyleSingle) {
                        ReadBook.book?.setPageAnim(0)  // 切换图片样式single后，自动切换为覆盖
                        activity.readView.upPageAnim()
                    }
                    ReadBook.loadContent(false)
                }
            }

            R.id.menu_get_progress -> ReadBook.book?.let {
                activity.readViewModel.syncBookProgress(it) { progress ->
                    activity.sureSyncProgress(progress)
                }
            }

            R.id.menu_cover_progress -> ReadBook.book?.let {
                ReadBook.uploadProgress(true) { activity.toastOnUi(R.string.upload_book_success) }
            }

            R.id.menu_same_title_removed -> {
                ReadBook.book?.let {
                    val contentProcessor = ContentProcessor.get(it)
                    val textChapter = ReadBook.curTextChapter
                    if (textChapter != null
                        && !textChapter.sameTitleRemoved
                        && !contentProcessor.removeSameTitleCache.contains(
                            textChapter.chapter.getFileName("nr")
                        )
                    ) {
                        activity.toastOnUi(activity.getString(R.string.repeat_title_not_found))
                    }
                }
                activity.readViewModel.reverseRemoveSameTitle()
            }

            R.id.menu_effective_replaces -> activity.showDialogFragment<EffectiveReplacesDialog>()

            R.id.menu_help -> activity.showHelp()
        }
        return false
    }
}
