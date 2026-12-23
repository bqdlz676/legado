package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 听书 · 跳过片头片尾弹窗（对应旧 `dialog_audio_skip_credits.xml`）。
 *
 * 旧链路口径（AudioSkipCredits.kt）：
 * - 作用域单选：本书 / 全局默认；选中态来自 `book.isAudioSkipUsingGlobal()`；
 * - 片头滑杆：max 180s，值来自 `book.getOpenCredits()`，变更按作用域落 AppConfig 或 Book；
 * - 片尾滑杆：max 180s，值来自 `book.getCloseCredits()`，变更同上；
 * - 关闭时宿主保存自定义封面。
 *
 * 本组件只收纯展示状态与回调：不读 SP / DAO / Context，不进位图；滑杆与单选均可点实现。
 */
data class AudioSkipCreditsState(
    val useGlobal: Boolean,
    val openSeconds: Int,
    val closeSeconds: Int,
    val maxSeconds: Int = 180,
    val title: String = "Skip opening and closing",
    val scopeBookLabel: String = "This book",
    val scopeGlobalLabel: String = "Global default",
    val openTitle: String = "Opening (seconds)",
    val closeTitle: String = "Closing (seconds)",
)

@Composable
fun AudioSkipCreditsDialog(
    state: AudioSkipCreditsState,
    onScopeChange: (useGlobal: Boolean) -> Unit,
    onOpenSecondsChange: (Int) -> Unit,
    onCloseSecondsChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, onClose = onDismiss)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogRadioOption(
                label = state.scopeBookLabel,
                selected = !state.useGlobal,
                onClick = { onScopeChange(false) },
                modifier = Modifier.weight(1f),
            )
            DialogRadioOption(
                label = state.scopeGlobalLabel,
                selected = state.useGlobal,
                onClick = { onScopeChange(true) },
                modifier = Modifier.weight(1f),
            )
        }

        DialogSliderRow(
            title = state.openTitle,
            value = state.openSeconds,
            max = state.maxSeconds,
            onValueChange = onOpenSecondsChange,
            valueLabel = "${state.openSeconds}s",
        )

        DialogSliderRow(
            title = state.closeTitle,
            value = state.closeSeconds,
            max = state.maxSeconds,
            onValueChange = onCloseSecondsChange,
            valueLabel = "${state.closeSeconds}s",
        )
    }
}
