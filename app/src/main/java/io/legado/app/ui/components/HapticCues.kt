package io.legado.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * 通用触感档位（组件库公共件）。
 *
 * 为什么独立成件：此前触感档位只在地图壳私有映射（交战重触 / 溃散 / 存档 / 终局），
 * 通用按钮 / 开关 / 行件按压零触感；本件把跨屏复用的轻击 / 长按 / 勾选 / 成功 / 失败五档
 * 收口为枚举，分发层按档位取平台常数，组件只报档位、不抄系统常数。
 *
 * 权限口径：走 View / Compose 级 `performHapticFeedback`，不 new `Vibrator`、不申请
 * `VIBRATE` 权限；跟随系统触感设置。
 */
enum class HapticCue {
    /** 轻击：按钮 / 行件点按反馈（短、弱）。 */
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
 * 记住一个触感分发 lambda：组合期读一次 [LocalHapticFeedback]，点击回调里按档位触发。
 *
 * Compose 侧常量只暴露 `LongPress` / `TextHandleMove` 两档；CHECK / SUCCESS / FAILURE
 * 暂归轻档，需要更强区分时由分发层接 View 级 `HapticFeedbackConstants`，本件不引新权限。
 */
@Composable
fun rememberHapticCueDispatcher(): (HapticCue) -> Unit {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) {
        { cue ->
            val type = when (cue) {
                HapticCue.LONG_PRESS -> HapticFeedbackType.LongPress
                else -> HapticFeedbackType.TextHandleMove
            }
            feedback.performHapticFeedback(type)
        }
    }
}
