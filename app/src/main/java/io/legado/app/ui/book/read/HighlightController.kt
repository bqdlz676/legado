package io.legado.app.ui.book.read

import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightColors
import io.legado.app.help.HighlightStyle
import io.legado.app.help.annot.AnnotationProvider
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.BG_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.REVIEW_ICON_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_ACCENT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.UNDERLINE_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_DIVIDER_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TITLE_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TITLE_NUMBER_COLOR
import io.legado.app.ui.highlight.HighlightRuleActivity
import io.legado.app.ui.highlight.edit.HighlightRuleEditDialog
import io.legado.app.ui.widget.PopupAction
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.hexString
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity

/**
 * 高亮 / 注记子系统控制器：高亮动作菜单、批注弹窗、高亮规则、样式宿主与章句注释条
 * 收口在此。纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；宿主视图、状态
 * 与 VM 经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class HighlightController(private val activity: ReadBookActivity) {

    private companion object {
        private const val ACTION_HIGHLIGHT_STYLE = "highlightStyle"
        private const val ACTION_HIGHLIGHT_NOTE = "highlightNote"
        private const val ACTION_HIGHLIGHT_CREATE_RULE = "highlightCreateRule"
        private const val ACTION_HIGHLIGHT_COPY = "highlightCopy"
        private const val ACTION_HIGHLIGHT_DELETE = "highlightDelete"
        private const val ACTION_HIGHLIGHT_RULE_EDIT = "highlightRuleEdit"
        private const val ACTION_HIGHLIGHT_RULE_MANAGE = "highlightRuleManage"
        private const val ACTION_HIGHLIGHT_RULE_DISABLE = "highlightRuleDisable"
    }

    private var editingHighlightTime: Long? = null
    private var editingHighlightSnapshot: BookHighlight? = null
    internal var editingHighlight: BookHighlight?
        get() {
            val time = editingHighlightTime ?: return null
            val snapshot = editingHighlightSnapshot
            return ReadBook.highlights.firstOrNull {
                it.time == time && (snapshot == null ||
                        it.bookName == snapshot.bookName && it.bookAuthor == snapshot.bookAuthor)
            } ?: snapshot?.takeIf { it.time == time }
        }
        set(value) {
            editingHighlightTime = value?.time
            editingHighlightSnapshot = value
        }
    private var highlightStyleDialog: HighlightStyleDialog? = null
    private var highlightPopup: PopupAction? = null

    internal fun showHighlightActionMenu(highlight: BookHighlight, x: Float, y: Float) {
        editingHighlight = highlight
        activity.textMenuPosition.x = x
        activity.textMenuPosition.y = y
        highlightPopup?.dismiss()
        highlightPopup = popupActionMenu(activity) {
            item(activity.getString(R.string.highlight_style), ACTION_HIGHLIGHT_STYLE)
            item(activity.getString(R.string.highlight_note), ACTION_HIGHLIGHT_NOTE)
            item(activity.getString(R.string.highlight_create_rule), ACTION_HIGHLIGHT_CREATE_RULE)
            item(activity.getString(android.R.string.copy), ACTION_HIGHLIGHT_COPY)
            item(activity.getString(R.string.delete), ACTION_HIGHLIGHT_DELETE)
            danger(ACTION_HIGHLIGHT_DELETE)
        }.show(activity.textMenuPosition) { action ->
            when (action) {
                ACTION_HIGHLIGHT_STYLE -> {
                    val dialog = HighlightStyleDialog()
                    highlightStyleDialog = dialog
                    activity.showDialogFragment(dialog)
                }

                ACTION_HIGHLIGHT_NOTE -> openHighlightNoteDialog(highlight)
                ACTION_HIGHLIGHT_CREATE_RULE -> activity.showDialogFragment(
                    HighlightRuleEditDialog.create(
                        pattern = highlight.bookText,
                        scope = ReadBook.book?.name,
                        style = highlight.style
                    )
                )
                ACTION_HIGHLIGHT_COPY -> activity.sendToClip(highlight.bookText)
                ACTION_HIGHLIGHT_DELETE -> {
                    ReadBook.removeHighlight(highlight)
                    if (editingHighlight?.time == highlight.time) editingHighlight = null
                }
            }
        }
    }

    /**
     * B30 宿主级离场闸接线：批注弹窗的唯一宿主打开点。第一道过 [noteEntryGate] 的
     * [NoteDialogExitGate.canOpen]——离场动画段（EXITING）第二次发起打开直接拒收，口径同
     * B21 `ReaderSheetState.open` 的 `exitGate.canOpen` 兜底闸；第二道经
     * [NoteDialogExitGate.tryOpen] 挡在场段（OPEN）重复节点；两道都通过才 show。
     * 阶段镜像见 [ReadBookActivity.registerNoteEntryGateMirror]。对照 B21 `openReaderSheet` 的
     * `isOpen || isExiting` 双闸口径。
     */
    internal fun openHighlightNoteDialog(highlight: BookHighlight) {
        // 第一道：离场段拒收（动画播放中不叠新弹窗）；在场段判重不归本闸，走第二道。
        if (!activity.noteEntryGate.canOpen) return
        // 第二道：在场段不叠第二个 Fragment 节点；tryOpen 仅 REMOVED 放行并登记新会话。
        if (!activity.noteEntryGate.tryOpen()) return
        activity.showDialogFragment(HighlightNoteDialog(highlight))
    }

    internal fun onHighlightClick(highlight: BookHighlight, x: Float, y: Float) {
        showHighlightActionMenu(highlight, x, y)
    }

    internal fun onHighlightRuleClick(ruleId: Long, x: Float, y: Float) {
        activity.textMenuPosition.x = x
        activity.textMenuPosition.y = y
        highlightPopup?.dismiss()
        highlightPopup = popupActionMenu(activity) {
            item(activity.getString(R.string.edit), ACTION_HIGHLIGHT_RULE_EDIT)
            item(activity.getString(R.string.highlight_rule), ACTION_HIGHLIGHT_RULE_MANAGE)
            item(activity.getString(R.string.highlight_rule_disable), ACTION_HIGHLIGHT_RULE_DISABLE)
            danger(ACTION_HIGHLIGHT_RULE_DISABLE)
        }.show(activity.textMenuPosition) { action ->
            when (action) {
                ACTION_HIGHLIGHT_RULE_EDIT -> activity.showDialogFragment(
                    HighlightRuleEditDialog.edit(ruleId)
                )

                ACTION_HIGHLIGHT_RULE_MANAGE -> activity.startActivity<HighlightRuleActivity>()
                ACTION_HIGHLIGHT_RULE_DISABLE -> disableHighlightRule(ruleId)
            }
        }
    }

    private fun disableHighlightRule(ruleId: Long) {
        val rule = ReadBook.highlightRules.firstOrNull { it.id == ruleId }
            ?.copy(isEnabled = false) ?: return
        Coroutine.async(activity.lifecycleScope) { appDb.highlightRuleDao.update(rule) }
            .onFinally { ReadBook.upHighlightRules() }
    }

    internal fun currentHighlightStyle(): HighlightStyle {
        return editingHighlight?.styleObj() ?: HighlightStyle()
    }

    internal fun onHighlightStyleChanged(style: HighlightStyle) {
        editingHighlight?.let { highlight ->
            ReadBook.updateHighlightStyle(highlight, style)
            ReadBook.saveLastHighlightStyle(style)
        }
    }

    internal fun pickHighlightColor(dialogId: Int, initial: Int, withAlpha: Boolean) {
        val presets = if (withAlpha) HighlightColors.bg else HighlightColors.text
        ColorPickerDialog.newBuilder()
            .setColor(initial.takeIf { it != 0 } ?: presets.first())
            .setShowAlphaSlider(withAlpha)
            .setDialogType(ColorPickerDialog.TYPE_PRESETS)
            .setPresets(presets)
            .setDialogId(dialogId)
            .show(activity)
    }

    private fun refreshHighlightStyleDialog() {
        highlightStyleDialog?.refresh()
        (activity.supportFragmentManager.findFragmentByTag(HighlightStyleDialog::class.simpleName)
                as? HighlightStyleDialog)?.refresh()
    }

    private var annotationCacheKey: String = ""
    private var annotationCache: List<io.legado.app.help.annot.ChapterAnnotation> = emptyList()

    /**
     * 刷新注释条（规格 §8）：当前章注释表 + 首行偏移回灌 [activity.annotationBarState]；
     * 无注 / 无命中 / 排版未就绪由状态件兜底空条，不崩、不占位。注释表按章缓存，不每帧读 assets。
     */
    internal fun refreshAnnotationBar() {
        val book = ReadBook.book?.name.orEmpty()
        val title = ReadBook.curTextChapter?.title.orEmpty()
        val key = "$book/$title"
        val annotations = if (key == annotationCacheKey) {
            annotationCache
        } else {
            AnnotationProvider.loadChapter(activity, book, title)
                .also { annotationCache = it; annotationCacheKey = key }
        }
        activity.annotationBarState.refresh(annotations, currentFirstLineOffset())
    }

    /** 当前屏幕首行章节偏移；章节 / 页 / 行缺失回落 null，不猜最近行。 */
    private fun currentFirstLineOffset(): Int? {
        val chapter = ReadBook.curTextChapter ?: return null
        val page = chapter.getPage(ReadBook.durPageIndex) ?: return null
        return page.lines.firstOrNull()?.chapterPosition
    }

    internal fun onColorSelected(dialogId: Int, color: Int) = ReadBookConfig.durConfig.run {
        when (dialogId) {
            TEXT_COLOR -> {
                setCurTextColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            TEXT_ACCENT_COLOR -> {
                setCurTextAccentColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            BG_COLOR -> {
                setCurBg(0, "#${color.hexString}")
                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            REVIEW_ICON_COLOR -> {
                ReadBookConfig.reviewIconColor = color
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 11))
            }

            UNDERLINE_COLOR -> {
                ReadBookConfig.underlineColor = color
                postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
            }

            HighlightStyleDialog.HL_FILL,
            HighlightStyleDialog.HL_TEXT,
            HighlightStyleDialog.HL_UNDERLINE,
            HighlightStyleDialog.HL_STRIKE,
            HighlightStyleDialog.HL_BOX,
            HighlightStyleDialog.HL_EMPHASIS,
            HighlightStyleDialog.HL_SHADOW -> {
                val style = HighlightStyleDialog.applyChannelColor(
                    currentHighlightStyle(),
                    dialogId,
                    color
                )
                onHighlightStyleChanged(style)
                refreshHighlightStyleDialog()
            }

            TIP_COLOR -> {
                ReadTipConfig.tipColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }

            TIP_DIVIDER_COLOR -> {
                ReadTipConfig.tipDividerColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }

            TITLE_NUMBER_COLOR -> {
                ReadBookConfig.titleNumberColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }

            TITLE_COLOR -> {
                ReadBookConfig.titleColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }
        }
    }

    /** 宿主翻页 / 销毁时收口高亮动作弹层，避免窗口残留引用。 */
    internal fun dismissHighlightPopup() {
        highlightPopup?.dismiss()
    }
}
