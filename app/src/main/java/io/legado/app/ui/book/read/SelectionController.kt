package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.help.HighlightStyle
import io.legado.app.help.annot.AnnotationKeywordRouter
import io.legado.app.help.config.AppConfig
import io.legado.app.constant.PreferKey
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.bookmark.BookmarkDialog
import io.legado.app.ui.book.read.config.TextSelectMenuConfigDialog
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString
import io.legado.app.utils.invisible
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.launch

/**
 * 选区 / 光标 / 文本动作菜单子系统控制器：光标拖拽、选区起落锚点、动作菜单装配与
 * 菜单项分发收口在此。纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；
 * 宿主视图、状态与 VM 经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class SelectionController(private val activity: ReadBookActivity) {

    private var cursorTouchOffsetX = 0f
    private var cursorTouchOffsetY = 0f

    // 光标图标尺寸, 不含扩大触摸范围的内边距
    private val View.iconWidth get() = width - paddingLeft - paddingRight
    private val View.iconHeight get() = height - paddingTop - paddingBottom

    /**
     * view触摸,文字选择
     */
    @SuppressLint("ClickableViewAccessibility")
    internal fun onTouch(v: View, event: MotionEvent): Boolean = run {
        if (!activity.readView.isTextSelected) {
            return false
        }
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                activity.textActionMenu.dismiss()
                cursorTouchOffsetX =
                    SelectCursorGeometry.touchOffset(event.x, v.paddingLeft, v.iconWidth)
                cursorTouchOffsetY =
                    SelectCursorGeometry.touchOffset(event.y, v.paddingTop, v.iconHeight)
            }

            MotionEvent.ACTION_MOVE -> {
                val rawX = event.rawX + cursorTouchOffsetX
                val rawY = event.rawY + cursorTouchOffsetY
                when {
                    v === activity.cursorLeft -> if (!activity.readView.curPage.getReverseStartCursor()) {
                        activity.readView.selectStartMoveAtRaw(
                            rawX + activity.cursorLeft.iconWidth,
                            rawY - activity.cursorLeft.iconHeight
                        )
                    } else {
                        activity.readView.selectEndMoveAtRaw(
                            rawX - activity.cursorRight.iconWidth,
                            rawY - activity.cursorRight.iconHeight
                        )
                    }

                    v === activity.cursorRight -> if (activity.readView.curPage.getReverseEndCursor()) {
                        activity.readView.selectStartMoveAtRaw(
                            rawX + activity.cursorLeft.iconWidth,
                            rawY - activity.cursorLeft.iconHeight
                        )
                    } else {
                        activity.readView.selectEndMoveAtRaw(
                            rawX - activity.cursorRight.iconWidth,
                            rawY - activity.cursorRight.iconHeight
                        )
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activity.readView.dismissTextMagnifier()
                activity.readView.curPage.resetReverseCursor()
                showTextActionMenu()
            }
        }
        return true
    }

    /**
     * 更新文字选择开始位置
     */
    internal fun upSelectedStart(x: Float, y: Float, top: Float) = run {
        activity.cursorLeft.x =
            SelectCursorGeometry.startCursorX(x, activity.cursorLeft.width, activity.cursorLeft.paddingRight)
        activity.cursorLeft.y = SelectCursorGeometry.cursorY(y, activity.cursorLeft.paddingTop)
        activity.cursorLeft.visible(true)
        activity.textMenuPosition.x = x
        activity.textMenuPosition.y = top
    }

    /**
     * 更新文字选择结束位置
     */
    internal fun upSelectedEnd(x: Float, y: Float) = run {
        activity.cursorRight.x = SelectCursorGeometry.endCursorX(x, activity.cursorRight.paddingLeft)
        activity.cursorRight.y = SelectCursorGeometry.cursorY(y, activity.cursorRight.paddingTop)
        activity.cursorRight.visible(true)
    }

    /**
     * 取消文字选择
     */
    internal fun onCancelSelect() = run {
        activity.cursorLeft.invisible()
        activity.cursorRight.invisible()
        activity.textActionMenu.dismiss()
    }

    internal fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean {
        return activity.readView.onTouchEvent(event)
    }

    /**
     * 显示文本操作菜单
     */
    internal fun showTextActionMenu() {
        activity.textActionMenu.show(
            activity.textMenuPosition,
            activity.readView.rootView.height,
            activity.textMenuPosition.x.toInt(),
            activity.textMenuPosition.y.toInt(),
            activity.cursorLeft.y.toInt() + activity.cursorLeft.height,
            activity.cursorRight.x.toInt(),
            activity.cursorRight.y.toInt() + activity.cursorRight.height
        )
    }

    /**
     * 当前选择的文本
     */
    internal fun selectedText(): String = activity.readView.getSelectText()

    /**
     * 文本选择菜单操作
     */
    internal fun onMenuItemSelected(itemId: Int): Boolean {
        when (itemId) {
            R.id.menu_aloud_from_here -> activity.lifecycleScope.launch {
                activity.readView.aloudStartSelect()
            }

            R.id.menu_aloud -> when (AppConfig.contentSelectSpeakMod) {
                1 -> activity.lifecycleScope.launch {
                    activity.readView.aloudStartSelect()
                }

                else -> activity.speak(activity.readView.getSelectText())
            }

            R.id.menu_bookmark -> activity.readView.curPage.let {
                val bookmark = it.createBookmark()
                if (bookmark == null) {
                    activity.toastOnUi(R.string.create_bookmark_error)
                } else {
                    activity.showDialogFragment(BookmarkDialog(bookmark))
                }
                return true
            }

            R.id.menu_highlight -> activity.readView.curPage.let {
                val style = visibleHighlightStyle(
                    GSON.fromJsonObject<HighlightStyle>(
                        activity.getPrefString(PreferKey.highlightLastStyle)
                    ).getOrNull()
                )
                val anchorX = activity.textMenuPosition.x
                val anchorY = activity.textMenuPosition.y
                val highlight = it.createHighlight(style)
                if (highlight == null) {
                    activity.toastOnUi(R.string.create_highlight_error)
                } else {
                    ReadBook.addHighlight(highlight)
                    activity.readView.post {
                        activity.highlightController.showHighlightActionMenu(highlight, anchorX, anchorY)
                    }
                }
                return true
            }

            R.id.menu_replace -> {
                val scopes = arrayListOf<String>()
                ReadBook.book?.name?.let {
                    scopes.add(it)
                }
                ReadBook.bookSource?.bookSourceUrl?.let {
                    scopes.add(it)
                }
                val text = selectedText().lineSequence().joinToString("\n") { it.trim() }
                activity.replaceActivity.launch(
                    ReplaceEditActivity.startIntent(
                        activity,
                        id = -1L,
                        pattern = text,
                        scope = scopes.joinToString(";")
                    )
                )
                return true
            }

            R.id.menu_search_content -> {
                // Y-04 注释条关键词：先规整成干净词条再走既有书内检索链路；取不到词不发空检索。
                val keyword = AnnotationKeywordRouter.normalizeKeyword(selectedText())
                if (keyword.isEmpty()) {
                    activity.toastOnUi("未取到可检索的关键词")
                    return true
                }
                activity.readViewModel.searchContentQuery = keyword
                activity.openSearchActivity(keyword)
                return true
            }

            R.id.menu_dict -> {
                // Y-04 注释条关键词：复用既有词典气泡链路；空词由路由器轻提示并兜底，不新建检索器。
                AnnotationKeywordRouter.openDict(activity, selectedText())
                return true
            }
        }
        return false
    }

    /**
     * 文本选择菜单操作完成
     */
    internal fun onMenuActionFinally() = run {
        activity.textActionMenu.dismiss()
        activity.readView.cancelSelect()
    }

    internal fun onEditTextActionMenu() {
        showTextSelectMenuConfig()
    }

    internal fun showTextSelectMenuConfig() {
        activity.showDialogFragment(TextSelectMenuConfigDialog())
    }

    internal fun cancelSelect() {
        activity.runOnUiThread {
            activity.readView.cancelSelect()
        }
    }
}
