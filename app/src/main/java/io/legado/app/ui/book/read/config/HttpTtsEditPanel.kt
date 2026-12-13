package io.legado.app.ui.book.read.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogTextField

/**
 * HTTP TTS 编辑面板（对应旧 `dialog_http_tts_edit.xml`，规则编辑族）。
 *
 * 旧链路口径（HttpTtsEditDialog.kt）：名称、停顿时长、URL、Content-Type、并发速率、
 * 登录 URL、登录 UI、登录校验 JS、请求头、jsLib 十个文本槽 + 自动保存 Cookie 勾选；
 * 顶栏菜单可查看登录头。规则实体、SP / 数据库读写、JS 注入与 CookieJar 归宿主。
 *
 * 本组件只收纯展示状态与回调 lambda，不持 Context / VM / SP / DAO / 位图。
 */

/** 表单快照。 */
data class HttpTtsEditState(
    val name: String,
    val pauseDuration: String,
    val url: String,
    val contentType: String,
    val concurrentRate: String,
    val loginUrl: String,
    val loginUi: String,
    val loginCheckJs: String,
    val headers: String,
    val jsLib: String,
    val enabledCookieJar: Boolean,
)

/**
 * @param state 表单快照。
 * @param onName 名称变化。
 * @param onPauseDuration 停顿时长变化（数值串，区间校验归宿主）。
 * @param onUrl 请求地址变化。
 * @param onContentType Content-Type 变化。
 * @param onConcurrentRate 并发速率变化。
 * @param onLoginUrl 登录地址变化。
 * @param onLoginUi 登录 UI 规则变化。
 * @param onLoginCheckJs 登录校验 JS 变化。
 * @param onHeaders 请求头变化。
 * @param onJsLib jsLib 变化。
 * @param onCookieJar 自动保存 Cookie 勾选变化。
 * @param onShowLoginHeader 顶栏查看登录头。
 */
@Composable
fun HttpTtsEditPanel(
    state: HttpTtsEditState,
    onName: (String) -> Unit,
    onPauseDuration: (String) -> Unit,
    onUrl: (String) -> Unit,
    onContentType: (String) -> Unit,
    onConcurrentRate: (String) -> Unit,
    onLoginUrl: (String) -> Unit,
    onLoginUi: (String) -> Unit,
    onLoginCheckJs: (String) -> Unit,
    onHeaders: (String) -> Unit,
    onJsLib: (String) -> Unit,
    onCookieJar: (Boolean) -> Unit,
    onShowLoginHeader: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "Speech engine")

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DialogTextField(
                hint = "Name",
                value = state.name,
                onValueChange = onName,
                singleLine = true,
            )
            DialogTextField(
                hint = "Pause duration (ms)",
                value = state.pauseDuration,
                onValueChange = onPauseDuration,
                singleLine = true,
                monospace = true,
            )
            DialogTextField(
                hint = "URL",
                value = state.url,
                onValueChange = onUrl,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "Content-Type",
                value = state.contentType,
                onValueChange = onContentType,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "Concurrent rate",
                value = state.concurrentRate,
                onValueChange = onConcurrentRate,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "Login URL",
                value = state.loginUrl,
                onValueChange = onLoginUrl,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "Login UI",
                value = state.loginUi,
                onValueChange = onLoginUi,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "Login check JS",
                value = state.loginCheckJs,
                onValueChange = onLoginCheckJs,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "HTTP headers",
                value = state.headers,
                onValueChange = onHeaders,
                singleLine = false,
                monospace = true,
            )
            DialogTextField(
                hint = "jsLib",
                value = state.jsLib,
                onValueChange = onJsLib,
                singleLine = false,
                monospace = true,
            )

            DialogCheckRow(
                label = "Auto save cookie",
                checked = state.enabledCookieJar,
                onCheckedChange = onCookieJar,
            )
        }
    }
}
