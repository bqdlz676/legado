package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * cURL / AnalyzeUrl 互转弹窗（对应旧 `dialog_curl_analyze_url.xml`）。
 *
 * 旧链路口径（CurlAnalyzeUrlDialog.kt）：
 * - 顶栏标题“cURL / AnalyzeUrl converter”；菜单：转换、复制、插入（插入入口仅可回填时可见）；
 * - 方向单选：cURL → AnalyzeUrl（默认）/ AnalyzeUrl → cURL；输入 / 输出占位随方向切换；
 * - 输入区等宽多行；输出区等宽多行、只读可选；复制 / 插入仅在有产出时启用。
 *
 * 本组件只收纯展示状态与回调；转换逻辑 / 剪贴板 / 回填归宿主，组件不接 Context。
 */
data class CurlAnalyzeUrlState(
    val title: String,
    val directionIsCurlToAnalyze: Boolean,
    val input: String,
    val output: String,
    val canInsert: Boolean,
    val copyEnabled: Boolean,
    val insertEnabled: Boolean,
    val inputHint: String,
    val outputHint: String,
)

@Composable
fun CurlAnalyzeUrlDialog(
    state: CurlAnalyzeUrlState,
    onDirectionChange: (toCurl: Boolean) -> Unit,
    onInputChange: (String) -> Unit,
    onConvert: () -> Unit,
    onCopy: () -> Unit,
    onInsert: () -> Unit,
) {
    // 双栏输入/输出各自滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = state.title)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogRadioOption(
                label = "cURL to AnalyzeUrl",
                selected = state.directionIsCurlToAnalyze,
                onClick = { onDirectionChange(true) },
                modifier = Modifier.weight(1f),
            )
            DialogRadioOption(
                label = "AnalyzeUrl to cURL",
                selected = !state.directionIsCurlToAnalyze,
                onClick = { onDirectionChange(false) },
                modifier = Modifier.weight(1f),
            )
        }

        DialogTextField(
            hint = state.inputHint,
            value = state.input,
            onValueChange = onInputChange,
            singleLine = false,
            monospace = true,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 110.dp)
                .verticalScroll(rememberScrollState()),
        )

        DialogTextField(
            hint = state.outputHint,
            value = state.output,
            onValueChange = {},
            singleLine = false,
            monospace = true,
            enabled = false,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 110.dp)
                .verticalScroll(rememberScrollState()),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogGhostButton("Copy", onClick = onCopy, enabled = state.copyEnabled)
            if (state.canInsert) {
                DialogGhostButton("Insert", onClick = onInsert, enabled = state.insertEnabled)
            }
            DialogPrimaryButton("Convert", onClick = onConvert, modifier = Modifier.fillMaxWidth())
        }
    }
}
