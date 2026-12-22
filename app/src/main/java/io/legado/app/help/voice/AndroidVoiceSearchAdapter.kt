package io.legado.app.help.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import io.legado.app.core.voice.VoiceSearchFallback
import io.legado.app.core.voice.VoiceSearchOutcome
import io.legado.app.core.voice.VoiceSearchPhase
import java.util.Locale

/**
 * NAV-VOICE-01 语音搜索 · 平台识别服务接线适配器（app 侧，core 内核不直调平台 API）。
 *
 * 分工划界：
 *  - 降级裁决 / 人读文案 / 阶段口径归 core [VoiceSearchFallback]，本件只做平台探测、
 *    识别器生命周期、回调落文本框；不另造一套失败分支。
 *  - 麦克风授权由宿主权限通道回传 [permissionGranted]；本件只读权限态 [hasPermission]，
 *    不弹权限框、不循环申请。
 *  - 识别器回调要求在主线程派发；宿主应在主线程构造并在浮层离组合时 [dispose]。
 *
 * 二阶影响：
 *  - 设备不支持 / 权限拒绝 / 识别失败三条路径同口径出「原因 + 文本占位提示」，读屏可直接播报；
 *  - 录音中 / 识别中阶段不降级，避免把进行中的语音流误切回文本；
 *  - 入口恒不隐藏：降级只改输入方式，语音入口仍留在浮层。
 */
class AndroidVoiceSearchAdapter(
    /** 识别出文本后回写文本框；空串结果不落框。 */
    private val onQueryText: (String) -> Unit,
    /** 每一帧裁决结果回传（降级原因 / 阶段 / 占位提示），供读屏播报与按钮态切换。 */
    private val onOutcome: (VoiceSearchOutcome) -> Unit = {},
) {

    private var recognizer: SpeechRecognizer? = null

    /** 当前录音阶段；只作记账口径，裁决仍以内核 [VoiceSearchFallback] 为准。 */
    private var phase: VoiceSearchPhase = VoiceSearchPhase.IDLE

    /** 本机是否已授予麦克风权限；宿主权限回调刷新后重读。 */
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 设备是否存在可响应语音识别的服务。
     *
     * 口径：按识别意图能否解析到 Activity 探测；不调用高版本才有的静态探测 API，
     * 兼容 minSdk 26。无服务 / 解析失败按不可用处置，交内核降级文本。
     */
    fun isRecognizerAvailable(context: Context): Boolean =
        runCatching {
            context.packageManager.resolveActivity(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
                0,
            )
        }.getOrNull() != null

    /**
     * 语音入口点击接线：先按内核裁决权限 / 设备可用性；降级路径直接回文本框并播报原因，
     * 不拉起识别器；通过后创建识别器并开始监听。
     *
     * @param context 宿主上下文；不持有长引用，识别器在 [dispose] 销毁。
     * @param permissionGranted 麦克风权限是否已授予（宿主权限通道回传）。
     */
    fun start(context: Context, permissionGranted: Boolean) {
        dispose()
        val available = isRecognizerAvailable(context)
        val initial = VoiceSearchFallback.resolve(
            recognizerAvailable = available,
            permissionGranted = permissionGranted,
            phase = VoiceSearchPhase.IDLE,
        )
        onOutcome(initial)
        if (initial.degradedToText) return

        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }
            .getOrNull()
        if (recognizer == null) {
            // 识别器创建失败按设备不支持口径回落通用失败语，不把异常栈泄给读屏。
            phase = VoiceSearchPhase.FAILED
            onOutcome(VoiceSearchFallback.onRecognizeError(null))
            return
        }
        this.recognizer = recognizer
        recognizer.setRecognitionListener(listener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer.startListening(intent)
    }

    /** 停止采音但保留识别器实例；浮层仍在场时可再次 [start]。 */
    fun stop() {
        runCatching { recognizer?.stopListening() }
        phase = VoiceSearchPhase.IDLE
    }

    /** 销毁识别器并释放回调；浮层离组合必须调用，避免识别器悬空持有宿主。 */
    fun dispose() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
        phase = VoiceSearchPhase.IDLE
    }

    /** 麦克风权限三段式说明（场景 / 用途 / 拒绝后仍可用能力 / 替代方案），复用内核目录。 */
    fun permissionRationale() = VoiceSearchFallback.permissionRationale()

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            phase = VoiceSearchPhase.RECORDING
            onOutcome(
                VoiceSearchFallback.resolve(
                    recognizerAvailable = true,
                    permissionGranted = true,
                    phase = phase,
                ),
            )
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onEndOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
            if (text == null) {
                phase = VoiceSearchPhase.FAILED
                onOutcome(VoiceSearchFallback.onRecognizeError(null))
                return
            }
            phase = VoiceSearchPhase.COMPLETED
            onQueryText(text)
            onOutcome(
                VoiceSearchFallback.resolve(
                    recognizerAvailable = true,
                    permissionGranted = true,
                    phase = phase,
                ),
            )
        }

        override fun onError(error: Int) {
            // 错误码到人读文案的映射归内核；描述为空时内核回落通用失败语，不在本层造文案。
            phase = VoiceSearchPhase.FAILED
            onOutcome(VoiceSearchFallback.onRecognizeError(null))
        }
    }
}
