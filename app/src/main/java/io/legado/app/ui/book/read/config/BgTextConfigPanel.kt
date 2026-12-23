package io.legado.app.ui.book.read.config

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 阅读背景 / 文字配置面板（对应旧 `dialog_read_bg_text.xml`，阅读样式族）。
 *
 * 旧链路口径（BgTextConfigDialog.kt）：样式名编辑与恢复；暗色状态栏图标开关；下划线线型
 * 下拉、正文 / 标题下划线开关、粗细与间距滑杆；字色 / 底色 / 强调色按钮；批注图标模板 /
 * 尺寸 / 颜色按钮；导入 / 导出 / 删除；底色透明度滑杆；横向背景图条。
 *
 * 颜色选择器、图标模板弹窗、背景图导入导出、样式实体与落库全部归宿主；本组件只收纯展示状态与
 * 回调 lambda，不持 Context / VM / SP / DAO。磨砂毛玻璃底 + 暖金描边复用 [DialogPanel]，
 * 滑杆松手走组件库对话弹簧回弹。批注 SVG 模板三列预览网格见 [ReviewSvgTemplateGrid]，
 * 预览位图解码在网格子组件内按 svg 缓存，增删改落库仍由宿主完成。
 */

/** 背景图条目快照。 */
data class BgImageUi(
    val label: String,
    val selected: Boolean,
)

/** 面板快照。 */
data class BgTextConfigState(
    val styleName: String,
    val darkStatusIcon: Boolean,
    val underlineKindLabel: String,
    val underlineBody: Boolean,
    val underlineTitle: Boolean,
    val underlineWidth: Int,
    val underlineDistance: Int,
    val bgAlpha: Int,
    val underlineColorLabel: String,
    val textColorLabel: String,
    val bgColorLabel: String,
    val accentColorLabel: String,
    val reviewSvgLabel: String,
    val reviewSizeLabel: String,
    val reviewColorLabel: String,
    val reviewSvgTemplates: List<ReviewSvgTemplateUi>,
    val bgImages: List<BgImageUi>,
)

/**
 * @param state 面板快照。
 * @param onEditName 编辑样式名。
 * @param onRestore 恢复默认样式。
 * @param onDarkStatusIcon 暗色状态栏图标开关变化。
 * @param onPickUnderlineKind 选择下划线线型。
 * @param onUnderlineBody 正文下划线开关变化。
 * @param onUnderlineTitle 标题下划线开关变化。
 * @param onUnderlineWidth 下划线粗细变化。
 * @param onUnderlineDistance 下划线间距变化。
 * @param onPickUnderlineColor 取下划线颜色。
 * @param onPickTextColor 取字色。
 * @param onPickBgColor 取底色。
 * @param onPickAccentColor 取强调色。
 * @param onPickReviewSvg 编辑当前批注图标 SVG 文本。
 * @param onPickReviewSize 选批注图标尺寸。
 * @param onPickReviewColor 取批注图标颜色。
 * @param onLongClickReviewColor 长按批注颜色条目：恢复跟随主题（色值清零），旧 View 壳长按口径。
 * @param onApplyReviewSvgTemplate 点按网格模板套用该 SVG。
 * @param onLongClickReviewSvgTemplate 长按网格模板，宿主弹重命名 / 另存 / 删除菜单。
 * @param onSaveReviewSvgTemplate 把当前 SVG 另存为新模板。
 * @param onImport 导入样式。
 * @param onExport 导出样式。
 * @param onDelete 删除样式。
 * @param onBgAlpha 底色透明度变化。
 * @param onSelectBgImage 点选背景图条目。
 */
@Composable
fun BgTextConfigPanel(
    state: BgTextConfigState,
    onEditName: () -> Unit,
    onRestore: () -> Unit,
    onDarkStatusIcon: (Boolean) -> Unit,
    onPickUnderlineKind: () -> Unit,
    onUnderlineBody: (Boolean) -> Unit,
    onUnderlineTitle: (Boolean) -> Unit,
    onUnderlineWidth: (Int) -> Unit,
    onUnderlineDistance: (Int) -> Unit,
    onPickUnderlineColor: () -> Unit,
    onPickTextColor: () -> Unit,
    onPickBgColor: () -> Unit,
    onPickAccentColor: () -> Unit,
    onPickReviewSvg: () -> Unit,
    onPickReviewSize: () -> Unit,
    onPickReviewColor: () -> Unit,
    onLongClickReviewColor: () -> Unit,
    onApplyReviewSvgTemplate: (ReviewSvgTemplateUi) -> Unit,
    onLongClickReviewSvgTemplate: (ReviewSvgTemplateUi) -> Unit,
    onSaveReviewSvgTemplate: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onBgAlpha: (Int) -> Unit,
    onSelectBgImage: (Int) -> Unit,
) {
    DialogPanel {
        // 样式名行
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.foundation.text.BasicText(
                stringResource(R.string.bg_text_style),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            androidx.compose.foundation.text.BasicText(
                state.styleName,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            EntryButton(stringResource(R.string.edit), onEditName)
            EntryButton(stringResource(R.string.bg_text_restore), onRestore)
        }

        DialogCheckRow(
            label = stringResource(R.string.bg_text_dark_status_icon),
            checked = state.darkStatusIcon,
            onCheckedChange = onDarkStatusIcon,
        )

        DialogSectionLabel(stringResource(R.string.bg_text_underline))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.text.BasicText(
                stringResource(R.string.bg_text_underline_style),
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            EntryButton(state.underlineKindLabel, onPickUnderlineKind)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryButton(state.underlineColorLabel, onPickUnderlineColor, Modifier.weight(1f))
            DialogCheckRow(
                label = stringResource(R.string.bg_text_body),
                checked = state.underlineBody,
                onCheckedChange = onUnderlineBody,
                modifier = Modifier.weight(1f),
            )
            DialogCheckRow(
                label = stringResource(R.string.title),
                checked = state.underlineTitle,
                onCheckedChange = onUnderlineTitle,
                modifier = Modifier.weight(1f),
            )
        }
        DialogSliderRow(title = stringResource(R.string.bg_text_underline_width), value = state.underlineWidth, max = 20, onValueChange = onUnderlineWidth)
        DialogSliderRow(title = stringResource(R.string.bg_text_underline_distance), value = state.underlineDistance, max = 60, onValueChange = onUnderlineDistance)

        DialogSectionLabel(stringResource(R.string.bg_text_colors))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryButton(state.textColorLabel, onPickTextColor, Modifier.weight(1f))
            EntryButton(state.bgColorLabel, onPickBgColor, Modifier.weight(1f))
            EntryButton(state.accentColorLabel, onPickAccentColor, Modifier.weight(1f))
        }

        DialogSectionLabel(stringResource(R.string.bg_text_review_icon))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryButton(state.reviewSvgLabel, onPickReviewSvg, Modifier.weight(1f))
            EntryButton(state.reviewSizeLabel, onPickReviewSize, Modifier.weight(1f))
            EntryButton(state.reviewColorLabel, onPickReviewColor, Modifier.weight(1f), onLongClickReviewColor)
        }

        DialogSectionLabel(stringResource(R.string.bg_text_review_templates))
        ReviewSvgTemplateGrid(
            templates = state.reviewSvgTemplates,
            onApply = onApplyReviewSvgTemplate,
            onLongClick = onLongClickReviewSvgTemplate,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryButton(stringResource(R.string.bg_text_save_svg), onSaveReviewSvgTemplate, Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryButton(stringResource(R.string.bg_text_import), onImport, Modifier.weight(1f))
            EntryButton(stringResource(R.string.export), onExport, Modifier.weight(1f))
            EntryButton(stringResource(R.string.delete), onDelete, Modifier.weight(1f))
        }

        DialogSliderRow(title = stringResource(R.string.bg_text_background_alpha), value = state.bgAlpha, max = 100, onValueChange = onBgAlpha)

        if (state.bgImages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.bgImages.forEachIndexed { index, image ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                            .clickable { onSelectBgImage(index) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            image.label,
                            style = TextStyle(
                                color = if (image.selected) ComponentTokens.textAccent
                                else ComponentTokens.textPrimary,
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeSansFamily,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit = {},
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            // onLongClick 默认空：仅批注颜色条目需要长按恢复默认，其余条目保持单点按。
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = ComponentTokens.textAccent,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
