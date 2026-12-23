package io.legado.app.ui2.importpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.importpage.state.ImportOptionsUi
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 导入选项面板：编码输入、txt 文件名正则输入，外加替换封面 / 判重两个开关。
 *
 * 文本框用 [BasicTextField] 自绘，占位文案取 textTertiary；开关行只回传翻转结果，
 * 不持有选项态。选项合法性（正则能否编译）归解析层兜底，本面板不校验、不报错。
 * 颜色全部取自皮肤色板。
 */
@Composable
fun ImportOptionsPanel(
    options: ImportOptionsUi,
    onEncodingChange: (String) -> Unit,
    onPatternChange: (String) -> Unit,
    onCoverReplaceChange: (Boolean) -> Unit,
    onDedupeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FieldRow(
            label = "文本编码",
            value = options.encoding,
            placeholder = "如 UTF-8 / GBK，留空自动",
            onChange = onEncodingChange,
        )
        FieldRow(
            label = "文件名正则",
            value = options.txtPattern,
            placeholder = "如 ^第.*回\\.txt$",
            onChange = onPatternChange,
        )
        ToggleRow(
            label = "替换已有封面",
            checked = options.coverReplace,
            onChange = onCoverReplaceChange,
        )
        ToggleRow(
            label = "同名同大小判重",
            checked = options.dedupe,
            onChange = onDedupeChange,
        )
    }
}

/** 标签 + 自绘输入框：占位文案在值为空时叠在输入层之下。 */
@Composable
private fun FieldRow(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
) {
    val spec = LocalSkin.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 13.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 14.sp,
            ),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = TextStyle(
                            color = Color(spec.palette.textTertiary),
                            fontSize = 13.sp,
                        ),
                    )
                }
                inner()
            },
            modifier = Modifier
                .weight(2f)
                .background(Color(spec.palette.paperSunken), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/** 开关行：右侧胶囊形自绘开关，点击翻转。 */
@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val spec = LocalSkin.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 14.sp,
            ),
        )
        val track = if (checked) Color(spec.palette.gold2) else Color(spec.palette.paperSunken)
        Box(
            Modifier
                .background(track, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            BasicText(
                text = if (checked) "开" else "关",
                style = TextStyle(
                    color = Color(spec.palette.textSecondary),
                    fontSize = 12.sp,
                ),
            )
        }
    }
}
