package io.legado.app.ui.config.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import io.legado.app.R
import io.legado.app.ui.config.b3.A11yPreferenceBridge
import io.legado.app.ui.config.settings.InkSwitch
import io.legado.app.ui.config.settings.RowTitleBlock
import io.legado.app.ui.config.settings.SettingRowShell

/**
 * PRIV-ACCESS-01 无障碍四开关设置分区（朗读 / 大字 / 高对比 / 减弱动效）。
 *
 * 装配口径：
 *  - 初始态经 [A11yPreferenceBridge.loadSnapshot] 从既有偏好键读取，缺键 / 坏值回落出厂默认；
 *  - 切换后 [A11yPreferenceBridge.saveSnapshot] 逐项落盘既有偏好键，不新增同义分叉键；
 *  - 控件标签经桥接注册表解析，未登记回落可见文案，保证 TalkBack 不缺文本替代。
 *
 * 边界：本件只做四开关行装配，不接主题 / 字号 / 音效既有链路；行壳、标题块、开关栓体
 * 复用设置组件库既有件，不另造视觉。
 */
@Composable
fun A11yPreferenceSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(A11yPreferenceBridge.loadSnapshot(context)) }

    Column(modifier = modifier) {
        A11ySwitchRow(
            title = A11yPreferenceBridge.labelFor("reader.tts", stringResource(R.string.read_aloud)),
            checked = snapshot.readAloud,
            onToggle = { next ->
                snapshot = snapshot.copy(readAloud = next)
                A11yPreferenceBridge.saveSnapshot(context, snapshot)
            },
        )
        A11ySwitchRow(
            title = A11yPreferenceBridge.labelFor("reader.large_text", stringResource(R.string.a11y_large_text)),
            checked = snapshot.largeText,
            onToggle = { next ->
                snapshot = snapshot.copy(largeText = next)
                A11yPreferenceBridge.saveSnapshot(context, snapshot)
            },
        )
        A11ySwitchRow(
            title = A11yPreferenceBridge.labelFor("reader.high_contrast", stringResource(R.string.a11y_high_contrast)),
            checked = snapshot.highContrast,
            onToggle = { next ->
                snapshot = snapshot.copy(highContrast = next)
                A11yPreferenceBridge.saveSnapshot(context, snapshot)
            },
        )
        A11ySwitchRow(
            title = A11yPreferenceBridge.labelFor("reader.reduce_motion", stringResource(R.string.a11y_reduce_motion)),
            checked = snapshot.reduceMotion,
            onToggle = { next ->
                snapshot = snapshot.copy(reduceMotion = next)
                A11yPreferenceBridge.saveSnapshot(context, snapshot)
            },
        )
    }
}

/**
 * 单个无障碍开关行：左标题块 + 右侧开关栓体；点击行体与栓体同一切换口径。
 *
 * 标签同时进开关语义树（[InkSwitch.label]），TalkBack 播报「标题 开 / 关」；
 * 不在行体上重复挂第二份描述，避免同一控件被念两遍。
 */
@Composable
private fun A11ySwitchRow(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    SettingRowShell(onClick = null, enabled = true) {
        RowTitleBlock(title, null, modifier = Modifier.weight(1f))
        InkSwitch(
            checked = checked,
            enabled = true,
            onCheckedChange = onToggle,
            label = title,
        )
    }
}
