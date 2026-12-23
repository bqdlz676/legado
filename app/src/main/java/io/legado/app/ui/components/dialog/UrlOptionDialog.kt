package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Url 选项编辑弹窗（旧 `dialog_url_option_edit` / `UrlOptionDialog` 重写，规则族）。
 *
 * 旧宿主行为对照：
 * - useWebView 勾选；method（POST / GET）、charset、headers、body、retry、type、webJs、js、
 *   bodyJs、dnsIp 共十个文本字段；
 * - 确定时整表序列化为 JSON 回传（旧 `GSON.toJson(getUrlOption())`）；序列化与字段校验归宿主。
 *
 * 形参纪律：只收表单快照与变更 / 确认回调；不接 AnalyzeUrl / Context / SP。
 */

/** Url 选项状态快照。 */
data class UrlOptionState(
    val useWebView: Boolean,
    val method: String,
    val charset: String,
    val headers: String,
    val body: String,
    val retry: String,
    val type: String,
    val webJs: String,
    val js: String,
    val bodyJs: String,
    val dnsIp: String,
)

/**
 * @param onUpdate 任一字段变更，回传整表副本
 * @param onOk 确认提交
 * @param onDismiss 关闭弹窗
 */
@Composable
fun UrlOptionDialog(
    state: UrlOptionState,
    onUpdate: (UrlOptionState) -> Unit,
    onOk: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 十字段表单自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = "Url 选项", onClose = onDismiss)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DialogCheckRow(
                label = "useWebView",
                checked = state.useWebView,
                onCheckedChange = { onUpdate(state.copy(useWebView = it)) },
            )

            DialogTextField(
                hint = "method",
                value = state.method,
                onValueChange = { onUpdate(state.copy(method = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "charset",
                value = state.charset,
                onValueChange = { onUpdate(state.copy(charset = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "headers",
                value = state.headers,
                onValueChange = { onUpdate(state.copy(headers = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "body",
                value = state.body,
                onValueChange = { onUpdate(state.copy(body = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "retry",
                value = state.retry,
                onValueChange = { onUpdate(state.copy(retry = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "type",
                value = state.type,
                onValueChange = { onUpdate(state.copy(type = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "webJs",
                value = state.webJs,
                onValueChange = { onUpdate(state.copy(webJs = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "js",
                value = state.js,
                onValueChange = { onUpdate(state.copy(js = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "bodyJs",
                value = state.bodyJs,
                onValueChange = { onUpdate(state.copy(bodyJs = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "dnsIp",
                value = state.dnsIp,
                onValueChange = { onUpdate(state.copy(dnsIp = it)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogGhostButton("取消", onClick = onDismiss)
            DialogPrimaryButton("确定", onClick = onOk)
        }
    }
}
