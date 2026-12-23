package io.legado.app.ui.rss.source.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssMonoFamily
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTagRadius
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * RSS 源编辑列表 · Compose 行件族（退役旧 `item_source_edit.xml` /
 * `item_source_edit_check_box.xml`）。
 *
 * 数值口径单点读 [io.legado.app.ui.rss.source.edit.ink.RssSourceEditRowContract.CURRENT]，
 * 色值只走 RSS 域 token（rss*），行件内不写裸 hex；旧 CodeView 高亮 / 补全端口归全屏
 * 编辑器链路，内联行只承接文案编辑与安全态预览。
 */

/**
 * 规则文本行：绢帛磨砂面 + 标签 + 多行等宽输入区。
 *
 * 对齐旧 `item_source_edit.xml`：输入区 minHeight 48dp、水平 12dp、上下 12dp、多行；
 * [editable] = false 时为安全态预览（超长 / 组合字符），文案只读展示，点按或长按走
 * [onOpenFullEditor] 拉起全屏编辑器，无障碍描述挂预览文案。
 *
 * @param hint 行标签（旧 `TextInputLayout.hint`）。
 * @param text 行文案（旧 `CodeView.text`）。
 * @param editable 是否内联可编辑（旧安全态 `isInlineEditable`）。
 * @param maxLines 内联 / 预览最大行数（旧 `maxLines`）。
 * @param contentDescription 安全态无障碍描述（旧 `contentDescription`）。
 * @param onTextChange 文案回写（旧 `TextWatcher.afterTextChanged`）。
 * @param onOpenFullEditor 安全态点按 / 长按回调（旧点击 / 长按监听）。
 */
@Composable
fun RssSourceEditFieldRow(
    hint: String,
    text: String,
    editable: Boolean,
    maxLines: Int,
    contentDescription: String?,
    onTextChange: (String) -> Unit,
    onOpenFullEditor: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hint.isNotBlank()) {
            BasicText(
                text = hint,
                style = TextStyle(
                    fontFamily = rssSerifFamily,
                    fontSize = 12.sp,
                    color = rssTertiary,
                ),
            )
        }
        val fieldModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
        if (editable) {
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                maxLines = maxLines,
                textStyle = TextStyle(
                    fontFamily = rssMonoFamily,
                    fontSize = 13.sp,
                    color = rssInk,
                ),
                modifier = fieldModifier,
            )
        } else {
            val previewModifier = if (contentDescription != null) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else {
                Modifier
            }
            BasicText(
                text = text,
                maxLines = maxLines,
                style = TextStyle(
                    fontFamily = rssMonoFamily,
                    fontSize = 13.sp,
                    color = rssInk,
                ),
                modifier = fieldModifier
                    .clip(RoundedCornerShape(rssCardRadius))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenFullEditor,
                    )
                    .then(previewModifier),
            )
        }
    }
}

/**
 * 复选框行：自绘勾选框 + 主文案 + 底部发丝分隔线。
 *
 * 对齐旧 `item_source_edit_check_box.xml`：根 padding 3dp、勾选区垂直 padding 12dp、
 * 1dp 次级墨色分隔线；点按整行切换勾选态，回写由适配器落 `EditEntity.value`。
 *
 * @param label 主文案（旧 `ThemeCheckBox.text` = `EditEntity.hint`）。
 * @param checked 勾选态（旧 `isChecked` = `value.isTrue()`）。
 * @param onCheckedChange 切换回调（旧 `setOnUserCheckedChangeListener`）。
 */
@Composable
fun RssSourceCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(3.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(rssCardRadius))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onCheckedChange(!checked) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(rssTagRadius))
                    .background(if (checked) rssGold else rssPaper)
                    .border(
                        1.dp,
                        if (checked) rssGold else rssSecondary,
                        RoundedCornerShape(rssTagRadius),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) {
                    BasicText(
                        text = "✓",
                        style = TextStyle(
                            fontFamily = rssBodyFamily,
                            fontSize = 12.sp,
                            color = rssPaper,
                        ),
                    )
                }
            }
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = rssSerifFamily,
                    fontSize = 15.sp,
                    color = rssInk,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(rssSecondary),
        )
    }
}
