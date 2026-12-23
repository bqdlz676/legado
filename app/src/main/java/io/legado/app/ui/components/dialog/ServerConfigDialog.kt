package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * WebDAV 服务器配置弹窗（旧 `dialog_webdav_server` / `ServerConfigDialog` 重写，网络配置族）。
 *
 * 旧宿主行为对照：
 * - 名称字段；类型下拉（旧 `@array/server_type`，当前仅 WEBDAV）；
 * - 动态注入三行：url、username、password；密码行旧宿主按密码输入类型处理；
 * - 保存时整表序列化落库，校验与同步由宿主配置层负责。
 *
 * 形参纪律：只收表单快照与回调；密码明文切换状态也在快照内；不接 DAO / Context / SP。
 */

/** 服务器配置状态快照。 */
data class ServerConfigState(
    val name: String,
    val typeIndex: Int,
    val typeOptions: List<String>,
    val url: String,
    val username: String,
    val password: String,
    val passwordVisible: Boolean,
)

/**
 * @param onNameChange 名称变更
 * @param onTypeChange 类型档位变更
 * @param onUrlChange 地址变更
 * @param onUsernameChange 用户名变更
 * @param onPasswordChange 密码变更
 * @param onTogglePasswordVisible 密码明文 / 密文切换
 * @param onSave 保存服务器
 * @param onDismiss 关闭弹窗
 */
@Composable
fun ServerConfigDialog(
    state: ServerConfigState,
    onNameChange: (String) -> Unit,
    onTypeChange: (Int) -> Unit,
    onUrlChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisible: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "服务器配置", onClose = onDismiss)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DialogTextField(
                hint = "名称",
                value = state.name,
                onValueChange = onNameChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    "TYPE",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.padding(end = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.typeOptions.forEachIndexed { index, label ->
                        TypeChip(
                            label = label,
                            selected = state.typeIndex == index,
                            onClick = { onTypeChange(index) },
                        )
                    }
                }
            }

            DialogTextField(
                hint = "url",
                value = state.url,
                onValueChange = onUrlChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "username",
                value = state.username,
                onValueChange = onUsernameChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "password",
                value = state.password,
                onValueChange = onPasswordChange,
                label = "密码",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (state.passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailing = {
                    DialogGhostButton(
                        if (state.passwordVisible) "隐藏" else "显示",
                        onClick = onTogglePasswordVisible,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        DialogFooter(
            primaryLabel = "保存",
            onPrimary = onSave,
            secondaryLabel = "取消",
            onSecondary = onDismiss,
        )
    }
}

@Composable
private fun TypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .background(if (selected) ComponentTokens.brandGold else ComponentTokens.bgSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            label,
            style = TextStyle(
                // R78：金底标签取深墨（金底 8.06），去掉纸白压金底（2.01 不达标）；未选同为正文墨。
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
