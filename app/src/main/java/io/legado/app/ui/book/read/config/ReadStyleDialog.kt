package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ink.InkStylePanelSheet
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.utils.postEvent

/**
 * 正文样式对话框（旧 DialogFragment 壳保留，内部承载切到 ink Compose 承接件）。
 *
 * 对外口径逐字冻结：[ReadStyleDialog] 构造、[curFontPath]、[selectFont]、Fragment 生命周期
 * 与 [FontSelectDialog.CallBack] 接口签名不变；宿主按 showDialogFragment<ReadStyleDialog>()
 * 既有方式拉起。旧 item 样式预设列表 / 旧 Binding 已移除，组合层挂载 [InkStylePanelSheet]
 * （面板主体 ReadStyleConfigPanel：行距 / 标题行距 / 标题数字间距 / 提示字号 / 章节标题族）。
 *
 * F-1 挂载对照（配置项 → 可达入口）：
 *  - 字号 / 行距 / 段距 / 字距 / 共用布局 / 正文字重 / 繁简转换 / 边距 / 缩进 / 字体 / 翻页模式：
 *    已由新皮 `TypographyPanel` 条目承接，回写既有配置链；
 *  - 标题位置 / 标题字号 / 标题字体 / 标题字重 / 编号分行 / 编号字号 / 标题上下边距：
 *    已由新皮 `ReadStyleConfigPanel` 标题族条目承接；
 *  - 下列旧派发方法已随新皮条目接管删除：字体选择、缩进选择、边距选择、共用布局、繁简转换、
 *    字重、字距 / 行距 / 段距滑杆旧回调；残留旧链仅保留仍被需要的两条：
 *    ① [openTipConfig]：标题 / 提示自定义颜色选择器仍走旧 TipConfigDialog（新皮未重建 Compose
 *      取色器，颜色常量通道由 HighlightController 消费）；
 *    ② [changeBgTextConfig] / [showBgTextConfig]：背景 / 文字 / 批注预设旧链，待新皮预设半屏挂回。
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

    /**
     * 保留：旧「提示」条目，拉起 TipConfigDialog。
     * 标题 / 提示自定义颜色（章节名颜色 / 编号颜色 / 提示颜色 / 分隔线颜色）取色链尚未在
     * 新皮 Compose 重建，旧对话框仍是唯一可写入口；其颜色常量由 HighlightController 消费。
     */
    private fun openTipConfig() {
        TipConfigDialog().show(childFragmentManager, "tipConfigDialog")
    }

    /** 保留：旧字号滑杆回调；`textSizeExplicitlySet` 标志接线守卫钉住本方法置位口径。 */
    private fun applyTextSize(progress: Int) {
        ReadBookConfig.textSize = progress + 5
        ReadBookConfig.textSizeExplicitlySet = true
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    /** 保留：旧预设点选，切换样式预设并回灌配置；背景 / 文字预设列表待新皮半屏承接件挂回入口。 */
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

    /** 保留：旧预设长按，收起本框、切换预设并拉起背景文字配置（BgTextConfigDialog 旧链唯一旧路径）。 */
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
