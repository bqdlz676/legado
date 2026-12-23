package io.legado.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 通用触感档位（组件库公共件）。
 *
 * 为什么独立成件：此前触感档位只在地图壳私有映射（交战重触 / 溃散 / 存档 / 终局），
 * 通用按钮 / 开关 / 行件按压零触感；本件把跨屏复用的轻击 / 长按 / 勾选 / 成功 / 失败五档
 * 收口为枚举，分发层按档位取平台常数，组件只报档位、不抄系统常数。
 *
 * 权限口径：走 View 级 `performHapticFeedback`，不 new `Vibrator`、不申请
 * `VIBRATE` 权限；跟随系统触感设置。
 */
enum class HapticCue {
    /** 轻击：按钮 / 行件 / 底栏切槽点按反馈（短、弱）。 */
    TAP,

    /** 长按：长按菜单 / 拖拽起点反馈。 */
    LONG_PRESS,

    /** 勾选：复选框 / 单选 / 开关切换确认。 */
    CHECK,

    /** 成功：操作完成 / 回执成功。 */
    SUCCESS,

    /** 失败：操作失败 / 删除警示。 */
    FAILURE,
}

/**
 * 记住一个触感分发 lambda：组合期读一次 [LocalView]，点击回调里按档位触发 View 级常数。
 *
 * 档位映射（J-16）：轻击 / 勾选 / 长按各取独立常数；成功 / 失败在 API 30+ 取 CONFIRM / REJECT
 * 明确区分，低版本回落轻击 / 键盘档兜底。Compose 侧仅暴露两档的限制由 View 级常数补足，
 * 仍不引新权限；常数不可用时 `performHapticFeedback` 静默回落，不抛异常。
 */
@Composable
fun rememberHapticCueDispatcher(): (HapticCue) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { cue ->
            val constant = when (cue) {
                HapticCue.TAP -> HapticFeedbackConstants.CONTEXT_CLICK
                HapticCue.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
                HapticCue.CHECK -> HapticFeedbackConstants.KEYBOARD_TAP
                HapticCue.SUCCESS ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.CONTEXT_CLICK
                    }
                HapticCue.FAILURE ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.REJECT
                    } else {
                        HapticFeedbackConstants.KEYBOARD_TAP
                    }
            }
            view.performHapticFeedback(constant)
        }
    }
}
