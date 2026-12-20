package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.core.view.get
import androidx.core.view.size
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeChapterSourceDialog
import io.legado.app.ui.widget.PopupAction
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.dpToPx
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 阅读页菜单子系统控制器：溢出弹层装配、换源 / 刷新章节、菜单可见性收口在此。
 * 纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；宿主视图、协调器与 VM 经
 * [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class ReaderMenuController(private val activity: ReadBookActivity) {

    private var readerOverflowPopup: PopupAction? = null

    private companion object {
        private const val ACTION_READER_ITEM_PREFIX = "readerItem:"
        private const val ACTION_READER_MORE = "readerMore"
        private const val ACTION_READER_CONFIG = "readerConfig"
        private const val ACTION_TTS_PANEL = "ttsPanel"
    }

    /**
     * 更新菜单
     */
    internal fun upMenu() {
        val menu = activity.exposedMenu ?: return
        // Keep configuration reachable if the shared popup must fall back to the native menu.
        menu.findItem(R.id.menu_reader_all_features)?.isVisible = true
        val book = ReadBook.book ?: return
        val onLine = !book.isLocal
        for (i in 0 until menu.size) {
            val item = menu[i]
            when (item.groupId) {
                R.id.menu_group_on_line -> item.isVisible = onLine
                R.id.menu_group_local -> item.isVisible = !onLine
                R.id.menu_group_text -> item.isVisible = book.isLocalTxt
                R.id.menu_group_epub -> item.isVisible = book.isEpub
                else -> when (item.itemId) {
                    R.id.menu_enable_replace -> {
                        item.isVisible = !AppConfig.manualReplaceRule
                        item.isChecked = book.getUseReplaceRule()
                    }
                    R.id.menu_manual_replace_rule -> item.isVisible = AppConfig.manualReplaceRule
                    R.id.menu_re_segment -> item.isChecked = book.getReSegment()
                    // 评审调试菜单（menu_enable_review）已下线：旧显隐与勾选分支随注释移除，宿主无残留接线

                    R.id.menu_reimport_source -> item.isVisible = onLine
                    R.id.menu_reverse_content -> {
                        item.isVisible = onLine
                        item.isChecked = ReadBook.curTextChapter?.chapter?.takeIf {
                            it.bookUrl == book.bookUrl && it.index == ReadBook.durChapterIndex
                        }?.let { BookHelp.isContentReversed(book, it) } == true
                    }
                    R.id.menu_del_ruby_tag -> item.isChecked = book.getDelTag(Book.rubyTag)
                    R.id.menu_del_h_tag -> item.isChecked = book.getDelTag(Book.hTag)
                }
            }
        }
        activity.lifecycleScope.launch {
            val show = ReadBook.inBookshelf && withContext(IO) {
                AppWebDav.isOk
            }
            menu.findItem(R.id.menu_get_progress)?.isVisible = show
            menu.findItem(R.id.menu_cover_progress)?.isVisible = show
            menu.findItem(R.id.menu_reader_more)?.isVisible = hasHiddenReaderItems(menu)
        }
        menu.findItem(R.id.menu_reader_more)?.isVisible = hasHiddenReaderItems(menu)
    }

    @SuppressLint("RestrictedApi")
    internal fun showReaderOverflowMenu(anchor: View, menu: Menu) {
        val overflowItems = menu.visibleReaderOverflowItems()
        val visibleByKey = menu.readerOverflowItemsByKey()
        val config = loadReaderMenuConfig(activity)
        val primaryItems = config.primary.mapNotNull { visibleByKey[it] }.toMutableList()
        val moreItems = config.more.mapNotNull { visibleByKey[it] }
        val placedIds = (primaryItems + moreItems).mapTo(HashSet()) { it.itemId }

        // Keep newly added overflow actions available until they get a config entry.
        overflowItems
            .filter { item ->
                item.itemId !in placedIds &&
                    item.itemId != R.id.menu_reader_more &&
                    item.itemId != R.id.menu_reader_all_features
            }
            .forEach { primaryItems += it }

        val popupItems = buildList {
            addAll(primaryItems.map(::toReaderPopupItem))
            add(
                PopupAction.PopupActionItem(
                    title = "朗读面板",
                    value = ACTION_TTS_PANEL,
                )
            )
            if (moreItems.isNotEmpty()) {
                add(
                    PopupAction.PopupActionItem(
                        title = activity.getString(R.string.reader_menu_more),
                        value = ACTION_READER_MORE
                    )
                )
            }
            add(
                PopupAction.PopupActionItem(
                    title = activity.getString(R.string.reader_menu_all_features),
                    value = ACTION_READER_CONFIG
                )
            )
        }
        readerOverflowPopup?.dismiss()
        val popup = PopupAction(activity)
        readerOverflowPopup = popup
        popup.setVertical(true)
        popup.setActionItems(popupItems)
        popup.onActionClick = { action ->
            popup.dismiss()
            when {
                action == ACTION_READER_MORE -> showReaderMoreMenu(anchor, menu)
                action == ACTION_READER_CONFIG -> activity.showReaderMenuConfig()
                action == ACTION_TTS_PANEL -> activity.ttsReaderHostAccessor.togglePanel()
                action.startsWith(ACTION_READER_ITEM_PREFIX) -> action
                    .removePrefix(ACTION_READER_ITEM_PREFIX)
                    .toIntOrNull()
                    ?.let { id -> menu.findItem(id)?.let(activity::dispatchCompatOptionsItemSelected) }
            }
        }
        popup.setOnDismissListener {
            if (readerOverflowPopup === popup) readerOverflowPopup = null
        }
        popup.showAsDropDown(anchor, 0, 4.dpToPx())
    }

    @SuppressLint("RestrictedApi")
    internal fun showReaderMoreMenu(anchor: View, menu: Menu) {
        val visibleByKey = menu.readerOverflowItemsByKey()
        val config = loadReaderMenuConfig(activity)
        val moreItems = config.more.mapNotNull { visibleByKey[it] }
        if (moreItems.isEmpty()) return
        readerOverflowPopup?.dismiss()
        val popup = PopupAction(activity)
        readerOverflowPopup = popup
        popup.setVertical(true)
        popup.setActionItems(moreItems.map(::toReaderPopupItem))
        popup.onActionClick = { action ->
            popup.dismiss()
            action.removePrefix(ACTION_READER_ITEM_PREFIX)
                .toIntOrNull()
                ?.let { id -> menu.findItem(id)?.let(activity::dispatchCompatOptionsItemSelected) }
        }
        popup.setOnDismissListener {
            if (readerOverflowPopup === popup) readerOverflowPopup = null
        }
        popup.showAsDropDown(anchor, 0, 4.dpToPx())
    }

    private fun toReaderPopupItem(item: MenuItem): PopupAction.PopupActionItem {
        return PopupAction.PopupActionItem(
            title = item.title?.toString().orEmpty(),
            value = ACTION_READER_ITEM_PREFIX + item.itemId,
            icon = item.icon?.constantState?.newDrawable()?.mutate(),
            enabled = item.isEnabled,
            checkable = item.isCheckable,
            checked = item.isChecked
        )
    }

    private fun hasHiddenReaderItems(menu: Menu): Boolean {
        val visibleKeys = menu.readerOverflowItemsByKey().keys
        return loadReaderMenuConfig(activity).more.any(visibleKeys::contains)
    }

    @SuppressLint("RestrictedApi")
    private fun Menu.visibleReaderOverflowItems(): List<MenuItem> {
        return (0 until size()).mapNotNull { index ->
            getItem(index).takeIf { item ->
                if (!item.isVisible) return@takeIf false
                val impl = item as? MenuItemImpl ?: return@takeIf false
                impl.requiresOverflow() || impl.requestsActionButton() && !impl.isActionButton
            }
        }
    }

    @SuppressLint("RestrictedApi")
    private fun Menu.readerOverflowItemsByKey(): Map<String, MenuItem> {
        val overflowIds = visibleReaderOverflowItems().mapTo(HashSet()) { it.itemId }
        return ReaderMenuItem.entries.mapNotNull { descriptor ->
            descriptor.findVisible(this)
                ?.takeIf { it.itemId in overflowIds }
                ?.let { descriptor.key to it }
        }.toMap()
    }

    internal fun showChangeSourceMenu(anchor: View) {
        popupActionMenu(activity) {
            item(activity.getString(R.string.chapter_change_source), "chapter")
            item(activity.getString(R.string.batch_chapter_change_source), "batchChapter")
            item(activity.getString(R.string.book_change_source), "book")
        }.show(anchor) { action ->
            when (action) {
                "chapter" -> showChapterChangeSource()
                "batchChapter" -> showChapterChangeSource(batchMode = true)
                "book" -> showBookChangeSource()
            }
        }
    }

    internal fun showRefreshMenu(anchor: View) {
        popupActionMenu(activity) {
            item(activity.getString(R.string.menu_refresh_dur), "dur")
            item(activity.getString(R.string.menu_refresh_after), "after")
            item(activity.getString(R.string.menu_refresh_all), "all")
            item(activity.getString(R.string.menu_refresh_resources), "resources")
        }.show(anchor) { action ->
            when (action) {
                "dur" -> refreshDurChapter()
                "after" -> refreshAfterChapters()
                "all" -> refreshAllChapters()
                "resources" -> {
                    activity.reviewSummaryCoordinator.resetReviewSummaryState()
                    ReadBook.book?.let { activity.readViewModel.refreshResources(it, includePreloaded = true) }
                }
            }
        }
    }

    internal fun showBookChangeSource() {
        activity.exposedReadMenu.runMenuOut()
        ReadBook.book?.let {
            // [legacy 不可达 · X27] 本 Activity 仅在 manifest 注册（exported=false），仓内无显式
            // Intent 启动站点；旧 ChangeBookSourceDialog 启动点保留仅作历史回源对照，阅读页换源
            // 入口已由 ui/book/search/SourceCompareSheetDialog 取代。不可达故不改指向，
            // 不另挂第二套换源链路；旧弹窗类本体随 changesource 保留壳另行处置。
            activity.showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
        }
    }

    private fun showChapterChangeSource(batchMode: Boolean = false) {
        activity.lifecycleScope.launch {
            val book = ReadBook.book ?: return@launch
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
                ?: return@launch
            activity.exposedReadMenu.runMenuOut()
            activity.showDialogFragment(
                ChangeChapterSourceDialog(
                    book.name,
                    book.author,
                    chapter.index,
                    chapter.title,
                    batchMode = batchMode,
                )
            )
        }
    }

    internal fun refreshDurChapter() {
        activity.reviewSummaryCoordinator.resetReviewSummaryState()
        if (ReadBook.bookSource == null) {
            activity.upContent()
        } else {
            ReadBook.book?.let {
                if (activity.readViewModel.resourceThemeChanged(it)) {
                    activity.readViewModel.refreshResources(it, includePreloaded = false)
                    return@let
                }
                ReadBook.preserveCurrentPositionForRefresh()
                ReadBook.curTextChapter = null
                activity.readView.upContent()
                activity.readViewModel.refreshContentDur(it)
            }
        }
    }

    private fun refreshAfterChapters() {
        activity.reviewSummaryCoordinator.resetReviewSummaryState()
        if (ReadBook.bookSource == null) {
            activity.upContent()
        } else {
            ReadBook.book?.let {
                ReadBook.clearTextChapter()
                activity.readView.upContent()
                activity.readViewModel.refreshContentAfter(it)
            }
        }
    }

    private fun refreshAllChapters() {
        if (ReadBook.bookSource == null) {
            activity.reviewSummaryCoordinator.resetReviewSummaryState()
            activity.upContent()
        } else {
            ReadBook.book?.let {
                refreshContentAll(it)
            }
        }
    }

    internal fun refreshContentAll(book: Book) {
        activity.reviewSummaryCoordinator.resetReviewSummaryState()
        ReadBook.clearTextChapter()
        activity.readView.upContent()
        activity.readViewModel.refreshContentAll(book)
    }

    /** 宿主销毁时收口溢出弹层，避免窗口残留引用。 */
    internal fun dismissOverflowPopup() {
        readerOverflowPopup?.dismiss()
    }
}
