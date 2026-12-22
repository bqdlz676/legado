package io.legado.app.audio.preview

import io.legado.app.audio.TtsEngineBridge

/**
 * 试听一句的系统 TTS 发声适配器（AUDIO-PREVIEW-01 生产侧接线）。
 *
 * 〔职责〕把 [TtsPreviewBridge] 的试听发声动作转发到既有 [TtsEngineBridge]：
 * 试听前按档位设语速 / 音色，再提交一句合成；不新建引擎句柄，不触碰当前阅读位置。
 *
 * 〔边界〕音色名为空时保持系统当前音色；合成异常由桥件返回 ERROR，试听内核按
 * 静默跳过处理，不阻断档位切换。试听 utteranceId 前缀 `prev:`，与正文 `seg:`、
 * 留隙 `sil:` 回执口径互不串台。
 *
 * 〔口径〕仅走系统 TTS，不接任何 AI 音色克隆链路（与 [TtsPreviewBridge.NO_AI_VOICE] 同口径）。
 */
class SystemTtsPreviewSpeaker(
    private val bridge: TtsEngineBridge,
) : TtsPreviewBridge.PreviewSpeaker {

    override fun speak(text: String, rate: Float, voiceName: String?, queueMode: Int): Int {
        bridge.setSpeechRate(rate)
        if (!voiceName.isNullOrBlank()) {
            bridge.setVoice(voiceName)
        }
        return bridge.speak(text, "prev:${System.identityHashCode(text)}", queueMode)
    }

    override fun stop() {
        bridge.stop()
    }
}
