package io.legado.app.audio.hear

import android.media.AudioManager

/**
 * 发声路由探测适配器（AUDIO-HEAR-01 服务侧接线面）。
 *
 * 〔职责〕读取系统 [AudioManager] 当前发声路径，转成听力保护内核口径的 [SpeakerRoute]：
 * 有线耳机 / 蓝牙音频在连归耳机路径，其余归外放路径。探测失败按外放兜底（最保守口径，
 * 不擅自走耳机放行）。
 *
 * 〔边界〕本类只做路由只读探测，不插监听、不弹框、不读偏好；插拔变化由服务侧广播接收器
 * 回调后重新取一次 [currentRoute]。`isWiredHeadsetOn / isBluetoothA2dpOn / isBluetoothScoOn`
 * 为框架遗留 API，文件级收口弃用告警，行为与 minSdk 26 兼容。
 */
class HeadsetRouteProbe(
    private val audioManager: AudioManager,
) {

    /**
     * 取当前发声路径；系统读数异常时回落外放路径。
     * @return [SpeakerRoute.HEADPHONE] 耳机 / [SpeakerRoute.SPEAKER] 外放。
     */
    @Suppress("DEPRECATION")
    fun currentRoute(): SpeakerRoute = runCatching {
        val wired = audioManager.isWiredHeadsetOn
        val bluetooth = audioManager.isBluetoothA2dpOn || audioManager.isBluetoothScoOn
        if (wired || bluetooth) SpeakerRoute.HEADPHONE else SpeakerRoute.SPEAKER
    }.getOrDefault(SpeakerRoute.SPEAKER)
}
