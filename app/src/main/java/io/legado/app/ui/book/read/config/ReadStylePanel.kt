package io.legado.app.ui.book.read.config

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogRadioOption
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 阅读书籍样式面板（对应旧 `dialog_read_book_style.xml`，阅读样式族）。
 *
 * 旧链路口径（ReadStyleDialog.kt）：
 * - 顶部工具条：字重、字体、首行缩进、简繁转换、内边距、信息提示六个入口；
 * - 四条滑杆：字号 max 95、字距 max 100、行距 max 50、段距 max 20；
 * - 翻页动画五选：覆盖 / 滑动 / 仿真 / 滚动 / 无；
 * - 文字背景样式标签 + 样式随布局分享勾选；横向样式预设条。
 *
 * 样式实体、字体 / 缩进 / 转换子弹窗、预设样式列表数据全部归宿主；本组件只收纯展示状态与
 * 回调 lambda，不持 Context / VM / SP / DAO / 位图。磨砂毛玻璃底 + 暖金描边复用 [DialogPanel]，
 * 滑杆松手走组件库对话弹簧回弹。
 */

/** 翻页动画枚举（对齐旧 PageAnim 取值）。 */
enum class PageAnim(val label: String) {
    COVER("Cover"),
    SLIDE("Slide"),
    SIMULATION("Simulation"),
    SCROLL("Scroll"),
    NONE("None"),
}

/** 样式预设条目快照。 */
data class StylePresetUi(
    val label: String,
    val selected: Boolean,
)

/** 面板快照。 */
data class ReadStyleState(
    val textSize: Int,
    val letterSpacing: Int,
    val lineSize: Int,
    val paragraphSpacing: Int,
    val pageAnim: PageAnim,
    val shareLayout: Boolean,
    val presets: List<StylePresetUi>,
)

/**
 * @param state 面板快照。
 * @param onOpenFontWeight 打开字重入口。
 * @param onOpenFont 打开字体选择。
 * @param onOpenIndent 打开首行缩进入口。
 * @param onOpenChineseConverter 打开简繁转换入口。
 * @param onOpenPadding 打开内边距面板。
 * @param onOpenTip 打开信息提示入口。
 * @param onTextSize 字号变化。
 * @param onLetterSpacing 字距变化。
 * @param onLineSize 行距变化。
 * @param onParagraphSpacing 段距变化。
 * @param onPageAnim 翻页动画切换。
 * @param onShareLayout 样式随布局分享勾选变化。
 * @param onSelectPreset 点选样式预设。
 */
@Composable
fun ReadStylePanel(
    state: ReadStyleState,
    onOpenFontWeight: () -> Unit,
    onOpenFont: () -> Unit,
    onOpenIndent: () -> Unit,
    onOpenChineseConverter: () -> Unit,
    onOpenPadding: () -> Unit,
    onOpenTip: () -> Unit,
    onTextSize: (Int) -> Unit,
    onLetterSpacing: (Int) -> Unit,
    onLineSize: (Int) -> Unit,
    onParagraphSpacing: (Int) -> Unit,
    onPageAnim: (PageAnim) -> Unit,
    onShareLayout: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
) {
    DialogPanel {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolTag("Font weight", onOpenFontWeight, Modifier.weight(1f))
            ToolTag("Font", onOpenFont, Modifier.weight(1f))
            ToolTag("Indent", onOpenIndent, Modifier.weight(1f))
            ToolTag("Chinese", onOpenChineseConverter, Modifier.weight(1f))
            ToolTag("Padding", onOpenPadding, Modifier.weight(1f))
            ToolTag("Tip", onOpenTip, Modifier.weight(1f))
        }

        DialogSliderRow(title = "Text size", value = state.textSize, max = 95, onValueChange = onTextSize)
        DialogSliderRow(title = "Letter spacing", value = state.letterSpacing, max = 100, onValueChange = onLetterSpacing)
        DialogSliderRow(title = "Line size", value = state.lineSize, max = 50, onValueChange = onLineSize)
        DialogSliderRow(title = "Paragraph spacing", value = state.paragraphSpacing, max = 20, onValueChange = onParagraphSpacing)

        DialogSectionLabel("Page animation")
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PageAnim.entries.forEach { anim ->
                DialogRadioOption(
                    label = anim.label,
                    selected = state.pageAnim == anim,
                    onClick = { onPageAnim(anim) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        DialogCheckRow(
            label = "Share style with layout",
            checked = state.shareLayout,
            onCheckedChange = onShareLayout,
        )

        if (state.presets.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.presets.forEachIndexed { index, preset ->
                    PresetTag(
                        label = preset.label,
                        selected = preset.selected,
                        onClick = { onSelectPreset(index) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolTag(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(ComponentTokens.bgSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun PresetTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(
                if (selected) ComponentTokens.brandGold.copy(alpha = 0.16f)
                else ComponentTokens.bgSurface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
