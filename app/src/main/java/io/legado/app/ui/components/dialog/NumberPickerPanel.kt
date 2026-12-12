package io.legado.app.ui.components.dialog

import android.widget.NumberPicker
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.components.DialogFooter
import io.legado.app.ui.components.DialogHeader
import io.legado.app.ui.components.DialogPanel

/**
 * 数值选择弹窗（对应旧 `dialog_number_picker.xml`）。
 *
 * 旧链路口径（NumberPickerDialog.kt）：原生 [NumberPicker] 居中，可配 min / max / 初值 /
 * 展示文案数组；可选中性按钮（默认恢复）；确定回传选中值，取消关闭。
 *
 * 原生滚轮控件保留在 [AndroidView] 内承载——Compose 侧未自绘滚轮，且原生滚动惯性 / 数字
 * 录入行为不允许降级；控件工厂在组合期内部取 Context，形参表不收 Context / VM / SP / DAO / 位图。
 * 展示文案（小数倍率 / 枚举标签）由宿主换算后经 [NumberPickerState.displayedValues] 注入。
 */

/** 弹窗快照。 */
data class NumberPickerState(
    val title: String,
    val min: Int,
    val max: Int,
    val value: Int,
    val displayedValues: List<String>? = null,
    val neutralLabel: String? = null,
)

/**
 * @param state 弹窗快照。
 * @param onValueChange 滚轮选中值变化时回传新值。
 * @param onNeutral 中性按钮点击（可选；默认恢复动作归宿主）。
 * @param onCancel 取消关闭。
 * @param onOk 确定提交选中值。
 */
@Composable
fun NumberPickerPanel(
    state: NumberPickerState,
    onValueChange: (Int) -> Unit,
    onNeutral: (() -> Unit)? = null,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title)

        Column(modifier = Modifier.fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    NumberPicker(ctx).apply {
                        setOnValueChangedListener { _, _, newVal -> onValueChange(newVal) }
                    }
                },
                update = { picker ->
                    picker.minValue = state.min
                    picker.maxValue = state.max
                    state.displayedValues?.let { picker.displayedValues = it }
                    picker.value = state.value.coerceIn(state.min, state.max)
                },
            )
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = onOk,
            secondaryLabel = "Cancel",
            onSecondary = onCancel,
            dangerLabel = state.neutralLabel,
            onDanger = onNeutral,
        )
    }
}
