package io.legado.app.ui.book.read.config

import android.app.Dialog
import android.content.Context
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.utils.getPrefString
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.putPrefString
import io.legado.app.utils.setLayout

/**
 * 自定义翻页按键弹窗（C4 Compose 重写，保留 `Dialog(context)` 构造口径供既有调用点）。
 *
 * 旧 XML / ViewBinding 承载移除，改由 [ComposeView] 自绘；按键捕获规则、偏好读写
 * （[PreferKey.prevKeys] / [PreferKey.nextKeys]）与旧版逐字对齐。
 */
class PageKeyDialog(context: Context) : Dialog(context) {

    private val prevState = mutableStateOf(context.getPrefString(PreferKey.prevKeys).orEmpty())
    private val nextState = mutableStateOf(context.getPrefString(PreferKey.nextKeys).orEmpty())

    /** 当前聚焦字段：0 = 上一页键，1 = 下一页键；与旧 `hasFocus()` 口径一致。 */
    private val focusedField = mutableStateOf(0)

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    init {
        setContentView(ComposeView(context).apply {
            setContent { PageKeyContent() }
        })
    }

    @androidx.compose.runtime.Composable
    private fun PageKeyContent() {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.text.BasicText(
                text = context.getString(R.string.custom_page_key),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )

            KeyField(
                hint = context.getString(R.string.prev_page_key),
                text = prevState.value,
                onTextChange = { prevState.value = it },
                onFocus = { focusedField.value = 0 },
            )
            KeyField(
                hint = context.getString(R.string.next_page_key),
                text = nextState.value,
                onTextChange = { nextState.value = it },
                onFocus = { focusedField.value = 1 },
            )

            androidx.compose.foundation.text.BasicText(
                text = context.getString(R.string.page_key_set_help),
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                InkButton(
                    context.getString(R.string.reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    prevState.value = ""
                    nextState.value = ""
                }
                InkButton(
                    context.getString(R.string.ok),
                    modifier = Modifier.weight(1f),
                ) {
                    context.putPrefString(PreferKey.prevKeys, prevState.value)
                    context.putPrefString(PreferKey.nextKeys, nextState.value)
                    dismiss()
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun KeyField(
        hint: String,
        text: String,
        onTextChange: (String) -> Unit,
        onFocus: () -> Unit,
    ) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocus() },
            decorationBox = { inner ->
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    if (text.isEmpty()) {
                        androidx.compose.foundation.text.BasicText(
                            hint,
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.SansSerif,
                            ),
                        )
                    }
                    inner()
                }
            },
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_DEL) {
            val target = if (focusedField.value == 0) prevState else nextState
            val editableText = target.value
            target.value = if (editableText.isEmpty() || editableText.endsWith(",")) {
                editableText + keyCode.toString()
            } else {
                "$editableText,$keyCode"
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dismiss() {
        super.dismiss()
        currentFocus?.hideSoftInput()
    }
}
