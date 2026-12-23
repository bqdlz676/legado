package io.legado.app.ui.login

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogIconButton
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogTextField

/**
 * 源登录面板（对应旧 `dialog_login.xml`）。
 *
 * 旧链路口径（SourceLoginDialog.kt / SourceLoginV2Delegate.kt）：
 * - 顶栏标题 + 五枚动作：确认登录、查看登录头、删除登录头、清空登录信息、查看日志；
 * - 表单行由源 loginUi 描述驱动：文本 / 密码 / 单选 / 按钮 / 开关 / 标签；
 * - 渲染期居中加载指示。
 *
 * 登录信息存取、JS 引擎求值、V2 状态机 / 倒计时、登录头剪贴板等全部归宿主；本组件只收纯展示
 * 状态与回调 lambda，不持 Context / VM / SP / DAO / 位图。
 *
 * 边界说明：V2 委托的动态行树由 JS 求值结果逐轮驱动（含倒计时文案、错误挂回、状态命令），
 * 不映射为静态快照；本面板承接 V1 通用行渲染与壳层动作，V2 专用行的动态编排仍由宿主委托件
 * 经既有视图链路完成，未在本组件内伪造第二套状态机。
 */

/** 表单行类型（对齐 RowUi.Type）。 */
enum class LoginRowKind { TEXT, PASSWORD, SELECT, BUTTON, TOGGLE, LABEL }

/** 顶栏动作枚举（对齐 R.menu.source_login 条目）。 */
enum class LoginMenuAction { OK, HEADER_SHOW, HEADER_DEL, CLEAR_INFO, LOG }

/** 表单行快照。 */
data class LoginRowUi(
    val key: String,
    val kind: LoginRowKind,
    val label: String,
    val value: String,
    val options: List<String> = emptyList(),
    val leftToggle: Boolean = true,
)

/** 弹窗快照。 */
data class SourceLoginState(
    val title: String,
    val rows: List<LoginRowUi>,
    val loading: Boolean,
)

/**
 * @param state 弹窗快照。
 * @param onTextChange 文本 / 密码行文案变化。
 * @param onSelect 单选行选定某项。
 * @param onAction 按钮行点击。
 * @param onToggle 开关行切换。
 * @param onMenu 顶栏动作点击。
 * @param onDismiss 关闭弹窗。
 */
@Composable
fun SourceLoginPanel(
    state: SourceLoginState,
    onTextChange: (String, String) -> Unit,
    onSelect: (String, String) -> Unit,
    onAction: (String) -> Unit,
    onToggle: (String) -> Unit,
    onMenu: (LoginMenuAction) -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(
            title = state.title,
            onClose = onDismiss,
            actionSlot = {
                DialogIconButton(glyph = "✓", label = "ok", onClick = { onMenu(LoginMenuAction.OK) })
                DialogIconButton(glyph = "≡", label = "login header", onClick = { onMenu(LoginMenuAction.HEADER_SHOW) })
                DialogIconButton(glyph = "✕", label = "delete header", onClick = { onMenu(LoginMenuAction.HEADER_DEL) })
                DialogIconButton(glyph = "⌫", label = "clear info", onClick = { onMenu(LoginMenuAction.CLEAR_INFO) })
                DialogIconButton(glyph = "☷", label = "log", onClick = { onMenu(LoginMenuAction.LOG) })
            },
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.rows.forEach { row ->
                when (row.kind) {
                    LoginRowKind.TEXT -> DialogTextField(
                        hint = row.label,
                        value = row.value,
                        onValueChange = { onTextChange(row.key, it) },
                        singleLine = true,
                    )

                    LoginRowKind.PASSWORD -> DialogTextField(
                        hint = row.label,
                        value = row.value,
                        onValueChange = { onTextChange(row.key, it) },
                        singleLine = true,
                    )

                    LoginRowKind.SELECT -> SelectRow(
                        row = row,
                        onSelect = { onSelect(row.key, it) },
                    )

                    LoginRowKind.BUTTON -> ActionButtonRow(
                        row = row,
                        onAction = { onAction(row.key) },
                    )

                    LoginRowKind.TOGGLE -> ToggleRow(
                        row = row,
                        onToggle = { onToggle(row.key) },
                    )

                    LoginRowKind.LABEL -> RowLabel(row.label)
                }
            }

            if (state.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.text.BasicText(
                        "…",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 16.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectRow(row: LoginRowUi, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickableRow { onSelect(row.value) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            row.label,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        androidx.compose.foundation.text.BasicText(
            row.value,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun ActionButtonRow(row: LoginRowUi, onAction: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickableRow(onAction)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            row.label,
            style = TextStyle(
                color = ComponentTokens.textAccent,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

@Composable
private fun ToggleRow(row: LoginRowUi, onToggle: () -> Unit) {
    val text = if (row.leftToggle) "${row.value}${row.label}" else "${row.label}${row.value}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickableRow(onToggle)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

@Composable
private fun RowLabel(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 登录行墨触：无涟漪，整行可点。 */
@Composable
private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this
    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
    .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    )
