package io.legado.app.ui.book.read.config

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogFooter
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.dialog.DialogTextField

/**
 * 阅读页信息模板编辑面板（对应旧 `dialog_reader_info_template.xml`）。
 *
 * 旧链路口径（TipConfigDialog.kt 模板子弹窗）：模板单行编辑框；占位符说明；可点占位符芯片，
 * 点选即插入模板光标处。模板实体、占位符表与落库归宿主。
 *
 * 本组件只收纯展示状态与回调 lambda，不持 Context / VM / SP / DAO / 位图。
 */

/** 面板快照。 */
data class ReaderInfoTemplateState(
    val template: String,
    val placeholders: List<String>,
)

/**
 * @param state 面板快照。
 * @param onTemplateChange 模板文案变化。
 * @param onInsertPlaceholder 点选占位符插入模板。
 * @param onCancel 取消关闭。
 * @param onOk 确认提交。
 */
@Composable
fun ReaderInfoTemplatePanel(
    state: ReaderInfoTemplateState,
    onTemplateChange: (String) -> Unit,
    onInsertPlaceholder: (String) -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = stringResource(R.string.reader_info_template_title))

        DialogTextField(
            hint = stringResource(R.string.reader_info_template_hint),
            value = state.template,
            onValueChange = onTemplateChange,
            singleLine = true,
            monospace = true,
        )

        DialogSectionLabel(stringResource(R.string.reader_info_placeholders))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.placeholders.forEach { placeholder ->
                androidx.compose.foundation.text.BasicText(
                    placeholder,
                    modifier = Modifier
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onInsertPlaceholder(placeholder) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onOk,
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
        )
    }
}
