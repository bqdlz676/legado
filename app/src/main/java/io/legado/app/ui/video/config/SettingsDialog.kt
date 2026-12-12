package io.legado.app.ui.video.config

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.model.VideoPlay
import io.legado.app.ui.components.dialog.VideoSettingsDialog
import io.legado.app.ui.components.dialog.VideoSettingsState
import io.legado.app.ui.widget.number.NumberPickerDialog

/**
 * 视频播放设置弹窗（旧 `dialog_video_settings.xml` / `DialogVideoSettingsBinding`
 * 链已替换为 Compose [VideoSettingsDialog]）。
 *
 * 对外口径保留：`Context, CallBack?` 构造签名不变；四个勾选直写 [VideoPlay] 静态配置；
 * 「开局全屏」行仅在自动播放开启时可见（与旧 `ctStartFull` 显隐一致）；长按倍速仍拉起
 * 旧 [NumberPickerDialog]（5..60，默认 30），步进盘逻辑未在 Compose 内重造。
 */
class SettingsDialog(private val context: Context, private val callBack: CallBack? = null) :
    DialogFragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                var autoPlay by remember { mutableStateOf(VideoPlay.autoPlay) }
                var defaultFloatWindow by remember { mutableStateOf(VideoPlay.defaultFloatWindow) }
                var startFull by remember { mutableStateOf(VideoPlay.startFull) }
                var fullBottomProgress by remember { mutableStateOf(VideoPlay.fullBottomProgressBar) }
                var pressSpeedLabel by remember {
                    mutableStateOf((VideoPlay.longPressSpeed / 10.0f).toPressSpeedStr())
                }

                VideoSettingsDialog(
                    state = VideoSettingsState(
                        autoPlay = autoPlay,
                        defaultFloatWindow = defaultFloatWindow,
                        startFull = startFull,
                        fullBottomProgress = fullBottomProgress,
                        pressSpeedLabel = pressSpeedLabel,
                    ),
                    onAutoPlayChange = {
                        VideoPlay.autoPlay = it
                        autoPlay = it
                    },
                    onFloatWindowChange = {
                        VideoPlay.defaultFloatWindow = it
                        defaultFloatWindow = it
                    },
                    onStartFullChange = {
                        VideoPlay.startFull = it
                        startFull = it
                    },
                    onProgressChange = {
                        VideoPlay.fullBottomProgressBar = it
                        fullBottomProgress = it
                    },
                    onOpenSpeedPicker = {
                        NumberPickerDialog(requireContext(), true)
                            .setTitle(getString(R.string.press_speed))
                            .setMaxValue(60)
                            .setMinValue(5)
                            .setValue(VideoPlay.longPressSpeed)
                            .setCustomButton(R.string.btn_default_s) {
                                VideoPlay.longPressSpeed = 30
                                pressSpeedLabel = 3.0f.toPressSpeedStr()
                            }
                            .show {
                                VideoPlay.longPressSpeed = it
                                pressSpeedLabel = (it / 10.0f).toPressSpeedStr()
                            }
                    },
                    onDismiss = { dismiss() },
                )
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun Float.toPressSpeedStr(): String {
        return context.getString(R.string.press_speed_summary, this)
    }

    interface CallBack {
        //        fun upUi()
    }

}
