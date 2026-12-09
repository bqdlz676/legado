package io.legado.app.ui.video.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 内核面向 Compose 侧的只读快照；字段由 [VideoControllerBridge] 在全局回调与轮询时回写。
 *
 * 为什么用可变状态收口：壳层所有可见性 / 印纹 / 时间轴都派生自本对象，
 * 内核回调只改状态，不直接触碰 Composable，避免状态与视图两套来源漂移。
 */
class VideoPlayState {

    /** 内核已 prepared：首帧解码完成，可开始展示进度与控制条。 */
    var prepared by mutableStateOf(false)

    /** 当前处于播放态；暂停 / 完成 / 出错时为 false。 */
    var playing by mutableStateOf(false)

    /** 内核上报播放失败（起播失败 / 无网络 / 解码失败统一落此态）。 */
    var error by mutableStateOf(false)

    /** 播放自然播完；用于区分暂停与结尾，决定印纹与重试文案。 */
    var completed by mutableStateOf(false)

    /** 当前播放位置（毫秒），轮询回读；拖动期间由壳层本地预览覆盖。 */
    var positionMs by mutableStateOf(0L)

    /** 总时长（毫秒）；未知时长内核返回 0，时间轴按 0 兜底不崩。 */
    var durationMs by mutableStateOf(0L)

    /** 当前倍速；1.0f 为原速。 */
    var speed by mutableStateOf(1.0f)

    /** 是否全屏；由宿主 Activity 在全屏切换后回写。 */
    var fullscreen by mutableStateOf(false)

    /** 错误 / 提示文案；空串表示不展示覆盖提示。 */
    var message by mutableStateOf("")
}
