package io.legado.app.core.voice

import io.legado.app.core.permission.PermissionRationaleCatalog

/**
 * NAV-VOICE-01 语音搜索降级状态机内核（纯 JVM，不接平台识别服务）。
 *
 * 规格落点（§6.6 NAV-VOICE-01）：
 *  - 语音搜索不可用时降级文本搜索并说明；录音状态机 未开始 → 录音中 → 识别中 → 完成 / 失败；
 *  - 权限用途与失败原因具体；禁用麦克风权限后入口不消失，点击进文本搜索并说明；
 *  - kill switch：语音识别失败自动切文本搜索。
 *
 * 分工划界：本件只做阶段裁决、降级判定与人读文案；不实例化 SpeechRecognizer、不碰权限系统、
 * 不起线程、不读皮肤。实际录音、识别回调与文本框聚焦由宿主接线层落地。
 *
 * 二阶影响：
 *  - 权限拒绝 / 设备不支持 / 识别失败三条降级路径同口径出「原因 + 文本占位提示」，读屏可直接播报；
 *  - 录音中 / 识别中阶段不降级，避免把进行中的语音流误切回文本；
 *  - 入口恒不隐藏：降级只改输入方式，不删除语音入口，符合「入口不消失」断言。
 */
enum class VoiceSearchPhase {

    /** 未开始：尚未进入录音。 */
    IDLE,

    /** 录音中：正在采音。 */
    RECORDING,

    /** 识别中：音频已送出，等待识别结果。 */
    RECOGNIZING,

    /** 完成：识别出文本。 */
    COMPLETED,

    /** 失败：权限 / 设备 / 识别错误，需降级文本。 */
    FAILED,
}

/**
 * 语音入口一帧裁决结果。
 *
 * @param phase 当前录音阶段。
 * @param degradedToText 是否降级到文本搜索。
 * @param reason 人读失败 / 完成原因；可空，读屏播报口径。
 * @param textHint 降级后文本框占位提示；null 表示不额外提示。
 */
data class VoiceSearchOutcome(
    val phase: VoiceSearchPhase,
    val degradedToText: Boolean,
    val reason: String?,
    val textHint: String?,
)

object VoiceSearchFallback {

    /** 权限未授予：已切换文本搜索。 */
    const val REASON_PERMISSION_DENIED = "未授予麦克风权限，已为你切换到文本搜索"

    /** 设备不支持语音识别：已切换文本搜索。 */
    const val REASON_NO_RECOGNIZER = "当前设备不支持语音识别，已为你切换到文本搜索"

    /** 识别阶段失败：请输入文字搜索。 */
    const val REASON_RECOGNIZE_FAILED = "语音识别失败，请输入文字搜索"

    /** 识别完成播报。 */
    const val REASON_COMPLETED = "识别完成"

    /** 降级后文本框占位提示。 */
    const val TEXT_HINT = "输入书名、作者或关键词搜索"

    /** 规格断言：降级后语音入口仍可见，不隐藏。 */
    const val ENTRY_STAYS_VISIBLE = true

    /**
     * 裁决语音入口当前阶段与降级口径。
     *
     * @param recognizerAvailable 设备是否存在语音识别服务；false 按不支持处置。
     * @param permissionGranted 麦克风权限是否已授予；false 按拒绝处置。
     * @param phase 调用方当前所处录音阶段；[VoiceSearchPhase.IDLE] 表示尚未开始。
     * @param error 识别阶段错误描述；null 表示无错误。
     */
    fun resolve(
        recognizerAvailable: Boolean,
        permissionGranted: Boolean,
        phase: VoiceSearchPhase,
        error: String? = null,
    ): VoiceSearchOutcome {
        if (!permissionGranted) {
            return VoiceSearchOutcome(
                phase = VoiceSearchPhase.FAILED,
                degradedToText = true,
                reason = REASON_PERMISSION_DENIED,
                textHint = TEXT_HINT,
            )
        }
        if (!recognizerAvailable) {
            return VoiceSearchOutcome(
                phase = VoiceSearchPhase.FAILED,
                degradedToText = true,
                reason = REASON_NO_RECOGNIZER,
                textHint = TEXT_HINT,
            )
        }
        return when (phase) {
            VoiceSearchPhase.IDLE -> VoiceSearchOutcome(
                phase = VoiceSearchPhase.IDLE,
                degradedToText = false,
                reason = null,
                textHint = TEXT_HINT,
            )
            VoiceSearchPhase.RECORDING -> VoiceSearchOutcome(
                phase = VoiceSearchPhase.RECORDING,
                degradedToText = false,
                reason = null,
                textHint = null,
            )
            VoiceSearchPhase.RECOGNIZING -> VoiceSearchOutcome(
                phase = VoiceSearchPhase.RECOGNIZING,
                degradedToText = false,
                reason = null,
                textHint = null,
            )
            VoiceSearchPhase.COMPLETED -> VoiceSearchOutcome(
                phase = VoiceSearchPhase.COMPLETED,
                degradedToText = false,
                reason = REASON_COMPLETED,
                textHint = null,
            )
            VoiceSearchPhase.FAILED -> onRecognizeError(error)
        }
    }

    /**
     * 识别阶段出错：kill switch 自动切文本搜索；错误描述为空回落通用失败语。
     */
    fun onRecognizeError(error: String?): VoiceSearchOutcome =
        VoiceSearchOutcome(
            phase = VoiceSearchPhase.FAILED,
            degradedToText = true,
            reason = error?.takeIf { it.isNotBlank() } ?: REASON_RECOGNIZE_FAILED,
            textHint = TEXT_HINT,
        )

    /** 麦克风权限三段式说明（场景 / 用途 / 拒绝后仍可用能力 / 替代方案），复用权限目录。 */
    fun permissionRationale() =
        PermissionRationaleCatalog.rationaleFor(PermissionRationaleCatalog.PERMISSION_MICROPHONE)
}
