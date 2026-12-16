package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.github.liuyueyi.quick.transfer.constants.TransType
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ink.InkStylePanelSheet
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment

/**
 * 正文样式对话框（旧 DialogFragment 壳保留，内部承载切到 ink Compose 承接件）。
 *
 * 对外口径逐字冻结：[ReadStyleDialog] 构造、[curFontPath]、[selectFont]、Fragment 生命周期
 * 与 [FontSelectDialog.CallBack] 接口签名不变；宿主按 showDialogFragment<ReadStyleDialog>()
 * 既有方式拉起。旧 item 样式预设列表 / 旧 Binding 已移除，组合层挂载 [InkStylePanelSheet]
 * （面板主体 ReadStyleConfigPanel：行距 / 标题行距 / 标题数字间距 / 提示字号）。
 *
 * 挂账缺口（ink 面板尚未全量对齐，见回执对照表）：字体选择 FontSelectDialog 链、样式预设
 * 列表、字号 / 字距 / 段距滑杆、分享布局 / 中文转换 / 字重 / 缩进 / 边距 / 提示 / 翻页模式条目。
 */
class ReadStyleDialog : BaseDialogFragment(R.layout.dialog_read_book_style),
    FontSelectDialog.CallBack {

    private val callBack get() = activity as? ReadBookActivity

    override val curFontPath: String
        get() = ReadBookConfig.textFont

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                InkStylePanelSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    onStyleChanged = { postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5)) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(R.color.background)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        (activity as ReadBookActivity).bottomDialog++
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        ReadBookConfig.save()
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun selectFont(path: String) {
        if (path != ReadBookConfig.textFont || path.isEmpty()) {
            ReadBookConfig.textFont = path
            postEvent(EventBus.UP_CONFIG, arrayListOf(2, 5))
        }
    }

    // ── 旧条目保留派发（挂载位挂账：待 ink 样式面板补齐对应条目后接回组合层） ──

    /** 旧「字体」条目：拉起字体选择链（FontSelectDialog 回调经 [selectFont] 回写）。 */
    private fun openFontSelect() {
        showDialogFragment<FontSelectDialog>()
    }

    /** 旧「缩进」条目：全角空格档位选择，回写 paragraphIndent。 */
    private fun openIndentSelector() {
        context?.selector(
            title = getString(R.string.text_indent),
            items = resources.getStringArray(R.array.indent).toList()
        ) { _, index ->
            ReadBookConfig.paragraphIndent = "　".repeat(index)
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
    }

    /** 旧「边距」条目：收起本框并拉起边距配置对话框。 */
    private fun openPaddingConfig() {
        dismissAllowingStateLoss()
        callBack?.showPaddingConfig()
    }

    /** 旧「提示」条目：拉起 TipConfigDialog。 */
    private fun openTipConfig() {
        TipConfigDialog().show(childFragmentManager, "tipConfigDialog")
    }

    /** 旧「分享布局」开关：回写 shareLayout，翻页模式随其变化时刷新页面动画。 */
    private fun applyShareLayout(isChecked: Boolean) {
        val oldPageAnim = ReadBook.pageAnim()
        ReadBookConfig.shareLayout = isChecked
        if (ReadBook.pageAnim() != oldPageAnim) callBack?.upPageAnim(false)
        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
    }

    /** 旧中文转换器条目：卸载翻译类型并回灌配置。 */
    private fun onChineseConverterChanged() {
        ChineseUtils.unLoad(*TransType.entries.toTypedArray())
        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
    }

    /** 旧字重转换器条目：回灌字重 / 行距 / 段落配置。 */
    private fun onFontWeightConverterChanged() {
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
    }

    /** 旧字号滑杆：数值口径旧壳为 progress + 5。 */
    private fun applyTextSize(progress: Int) {
        ReadBookConfig.textSize = progress + 5
        ReadBookConfig.textSizeExplicitlySet = true
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 旧字距滑杆：数值口径旧壳为 (progress - 50) / 100f。 */
    private fun applyLetterSpacing(progress: Int) {
        ReadBookConfig.letterSpacing = (progress - 50) / 100f
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 旧行距滑杆：进度换算走文件底部 lineSpacing 纯函数层。 */
    private fun applyLineSpacing(progress: Int) {
        ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(progress)
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 旧段距滑杆：progress 直接回写 paragraphSpacing。 */
    private fun applyParagraphSpacing(progress: Int) {
        ReadBookConfig.paragraphSpacing = progress
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 旧预设点选：切换样式预设，翻页模式变化时刷新页面动画并回灌配置。 */
    private fun changeBgTextConfig(index: Int) {
        val oldIndex = ReadBookConfig.styleSelect
        if (index != oldIndex) {
            val oldPageAnim = ReadBook.pageAnim()
            ReadBookConfig.styleSelect = index
            if (ReadBook.pageAnim() != oldPageAnim) callBack?.upPageAnim(false)
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
            if (AppConfig.readBarStyleFollowPage) {
                postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
            }
        }
    }

    /** 旧预设长按：收起本框、切换预设并拉起背景文字配置。 */
    private fun showBgTextConfig(index: Int): Boolean {
        dismissAllowingStateLoss()
        changeBgTextConfig(index)
        callBack?.showBgTextConfig()
        return true
    }
}

private const val LINE_SPACING_CONFIG_MIN = -10
private const val LINE_SPACING_CONFIG_MAX = 40
private const val LINE_SPACING_PROGRESS_OFFSET = 10

internal fun lineSpacingToProgress(value: Int): Int {
    return (value + LINE_SPACING_PROGRESS_OFFSET)
        .coerceIn(0, LINE_SPACING_CONFIG_MAX - LINE_SPACING_CONFIG_MIN)
}

internal fun lineSpacingFromProgress(progress: Int): Int {
    return (progress - LINE_SPACING_PROGRESS_OFFSET)
        .coerceIn(LINE_SPACING_CONFIG_MIN, LINE_SPACING_CONFIG_MAX)
}

internal fun lineSpacingDisplayValue(progress: Int): String {
    return ((lineSpacingFromProgress(progress) - 10) / 10f).toString()
}
