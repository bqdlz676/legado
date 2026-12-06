package io.legado.app.ui.video.config

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.model.VideoPlay
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkSwitch

/**
 * 落文 · 播放器设置弹窗（C8 Compose 自绘壳）。
 *
 * 旧实现为 `BaseDialogFragment` + `dialog_video_settings.xml`；开关改 InkSwitch，
 * 长按倍速改 Compose 步进弹窗。配置读写仍落 [VideoPlay] 静态项，口径不变。
 */
class SettingsDialog(
    private val context: Context,
    private val callBack: CallBack? = null,
) : DialogFragment() {

    private var autoPlay by mutableStateOf(VideoPlay.autoPlay)
    private var defaultFloatWindow by mutableStateOf(VideoPlay.defaultFloatWindow)
    private var startFull by mutableStateOf(VideoPlay.startFull)
    private var fullBottomProgressBar by mutableStateOf(VideoPlay.fullBottomProgressBar)
    private var pressSpeed by mutableStateOf(VideoPlay.longPressSpeed / 10.0f)
    private var speedPickerOpen by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(ComponentTokens.bgSurface)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BasicText(
                        getString(R.string.config_settings),
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 18.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        ),
                    )
                    SwitchRow(
                        label = getString(R.string.auto_play),
                        checked = autoPlay,
                        onToggle = {
                            autoPlay = it
                            VideoPlay.autoPlay = it
                        },
                    )
                    if (autoPlay) {
                        SwitchRow(
                            label = getString(R.string.start_full),
                            checked = startFull,
                            onToggle = {
                                startFull = it
                                VideoPlay.startFull = it
                            },
                        )
                    }
                    SwitchRow(
                        label = getString(R.string.default_float_window),
                        checked = defaultFloatWindow,
                        onToggle = {
                            defaultFloatWindow = it
                            VideoPlay.defaultFloatWindow = it
                        },
                    )
                    SwitchRow(
                        label = getString(R.string.full_bottom_progress),
                        checked = fullBottomProgressBar,
                        onToggle = {
                            fullBottomProgressBar = it
                            VideoPlay.fullBottomProgressBar = it
                        },
                    )
                    SpeedRow { speedPickerOpen = true }
                }
                if (speedPickerOpen) {
                    SpeedPickerDialog()
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SwitchRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                label,
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                modifier = Modifier.weight(1f),
            )
            InkSwitch(checked = checked, onToggle = onToggle)
        }
    }

    @androidx.compose.runtime.Composable
    private fun SpeedRow(onClick: () -> Unit) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                getString(R.string.press_speed),
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clickableNoRipple(onClick)
                    .padding(horizontal = 8.dp),
            ) {
                BasicText(
                    getString(R.string.press_speed_summary, pressSpeed),
                    style = TextStyle(color = ComponentTokens.stoneBlue, fontSize = 14.sp),
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SpeedPickerDialog() {
        androidx.compose.ui.window.Dialog(onDismissRequest = { speedPickerOpen = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(
                    getString(R.string.press_speed),
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InkButton("-", { stepSpeed(-1) }, variant = InkButtonVariant.GHOST)
                    Spacer(Modifier.width(16.dp))
                    BasicText(
                        getString(R.string.press_speed_summary, pressSpeed),
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                    )
                    Spacer(Modifier.width(16.dp))
                    InkButton("+", { stepSpeed(1) }, variant = InkButtonVariant.GHOST)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InkButton(
                        getString(R.string.btn_default_s),
                        { resetSpeed() },
                        variant = InkButtonVariant.GHOST,
                    )
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.confirm), { speedPickerOpen = false })
                }
            }
        }
    }

    private fun stepSpeed(deltaTenths: Int) {
        val next = (VideoPlay.longPressSpeed + deltaTenths).coerceIn(5, 60)
        VideoPlay.longPressSpeed = next
        pressSpeed = next / 10.0f
    }

    private fun resetSpeed() {
        VideoPlay.longPressSpeed = 30
        pressSpeed = 3.0f
    }

    @Composable
    private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
        this.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )

    interface CallBack
}
