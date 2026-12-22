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
 * F-1 挂载对照表（配置项 → 可达入口）：
 *  - 字距 / 共用布局 / 正文字重 / 繁简转换：已挂到新皮 `TypographyPanel`（字距滑杆、共用布局
 *    开关、字重循环档、繁简转换循环档），回写既有配置链；
 *  - 字号 / 行距 / 段距 / 边距 / 缩进 / 字体 / 翻页模式：`TypographyPanel` 既有条目承接；
 *  - 下列旧派发方法当前未被组合层调用，属保留的旧链死接线，逐条标注「未挂载」，
 *    待对应条目在新皮补全后再清理，避免与可达入口混淆：字体选择链、提示余项、
 *    背景文字预设（BgTextConfigDialog）、边距 / 缩进旧选择器；其中中文转换 / 字重旧派发方法
 *    仅留作旧链事件口径参照，新皮可达入口已在 `TypographyPanel`。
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

    // ── 旧条目保留派发（F-1：以下方法均未挂载到新皮组合层，属旧链死接线；逐条标注「未挂载」，
    //    待对应条目在新皮面板补全并接管后再整体清理，不在本壳内自行拉起） ──

    /** 未挂载：旧「字体」条目，拉起字体选择链（FontSelectDialog 回调经 [selectFont] 回写）。 */
    private fun openFontSelect() {
        showDialogFragment<FontSelectDialog>()
    }

    /** 未挂载：旧「缩进」条目，全角空格档位选择，回写 paragraphIndent。 */
    private fun openIndentSelector() {
        context?.selector(
            title = getString(R.string.text_indent),
            items = resources.getStringArray(R.array.indent).toList()
        ) { _, index ->
            ReadBookConfig.paragraphIndent = "　".repeat(index)
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
    }

    /** 未挂载：旧「边距」条目，收起本框并拉起边距配置对话框。 */
    private fun openPaddingConfig() {
        dismissAllowingStateLoss()
        callBack?.showPaddingConfig()
    }

    /** 未挂载：旧「提示」条目，拉起 TipConfigDialog（提示余项待新皮半屏承接件补入口）。 */
    private fun openTipConfig() {
        TipConfigDialog().show(childFragmentManager, "tipConfigDialog")
    }

    /** 未挂载：旧「分享布局」开关；新皮入口已在 TypographyPanel 共用布局开关，本旧派发方法保留待清理。 */
    private fun applyShareLayout(isChecked: Boolean) {
        val oldPageAnim = ReadBook.pageAnim()
        ReadBookConfig.shareLayout = isChecked
        if (ReadBook.pageAnim() != oldPageAnim) callBack?.upPageAnim(false)
        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
    }

    /** 旧链参照：繁简转换条目新皮可达入口已在 TypographyPanel（转换循环档）；本方法未被组合层调用，保留旧链卸载 / 回灌口径待清理。 */
    private fun onChineseConverterChanged() {
        ChineseUtils.unLoad(*TransType.entries.toTypedArray())
        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
    }

    /** 旧链参照：正文字重条目新皮可达入口已在 TypographyPanel（字重循环档）；本方法未被组合层调用，保留旧链事件口径待清理。 */
    private fun onFontWeightConverterChanged() {
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
    }

    /** 未挂载：旧字号滑杆；新皮字号条目已在 TypographyPanel，本旧派发方法保留待清理。 */
    private fun applyTextSize(progress: Int) {
        ReadBookConfig.textSize = progress + 5
        ReadBookConfig.textSizeExplicitlySet = true
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 未挂载：旧字距滑杆；新皮字距条目已在 TypographyPanel，本旧派发方法保留待清理。 */
    private fun applyLetterSpacing(progress: Int) {
        ReadBookConfig.letterSpacing = (progress - 50) / 100f
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 未挂载：旧行距滑杆；新皮行距条目已在 TypographyPanel，本旧派发方法保留待清理。 */
    private fun applyLineSpacing(progress: Int) {
        ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(progress)
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 未挂载：旧段距滑杆；新皮段距条目已在 TypographyPanel，本旧派发方法保留待清理。 */
    private fun applyParagraphSpacing(progress: Int) {
        ReadBookConfig.paragraphSpacing = progress
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 未挂载：旧预设点选，切换样式预设并回灌配置；背景 / 文字预设列表待新皮半屏承接件挂回入口。 */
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

    /** 未挂载：旧预设长按，收起本框、切换预设并拉起背景文字配置（BgTextConfigDialog 旧链唯一旧路径）。 */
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
