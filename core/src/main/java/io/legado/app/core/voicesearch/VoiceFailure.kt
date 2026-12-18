package io.legado.app.core.voicesearch

/**
 * 语音搜索失败原因分类（纯 JVM 内核）。
 *
 * 为什么把原因枚举成固定分支：降级到文本搜索时，界面要给出「具体失败原因 + 可行动下一步」，
 * 而不是一句笼统的「语音不可用」。每类原因对应固定文案口径，上层只取 [VoiceFailure.userMessage]
 * 与 [VoiceFailure.nextAction]，不在 UI 层拼原因。
 */
enum class VoiceFailureReason {
    /** 设备无语音识别服务。 */
    NO_SERVICE,

    /** 断网 / 网络不可用，识别需要联网。 */
    NO_NETWORK,

    /** 识别服务返回错误，未能转写。 */
    RECOGNITION_ERROR,

    /** 录音等待超时。 */
    TIMEOUT,

    /** 采集到的音频为空（没录到声音）。 */
    EMPTY_AUDIO,

    /** 麦克风权限被拒绝。 */
    PERMISSION_DENIED,

    /** 麦克风权限被永久拒绝。 */
    PERMISSION_PERMANENTLY_DENIED,

    /** 其他未知失败，按受限兜底。 */
    UNKNOWN,
}

/**
 * 一次语音失败的不可变记录。
 *
 * @param reason 失败分类，决定文案口径。
 * @param detail 平台 / 底层带回的补充细节（可为空），仅作留痕，不直接充当面向用户的主文案。
 */
data class VoiceFailure(
    val reason: VoiceFailureReason,
    val detail: String = "",
) {
    /** 面向用户的具体失败原因文案。 */
    val userMessage: String
        get() = COPY[reason]?.first ?: COPY[VoiceFailureReason.UNKNOWN]!!.first

    /** 可行动下一步：每类失败都保留「手动输入」这条不依赖权限 / 网络的退路。 */
    val nextAction: String
        get() = COPY[reason]?.second ?: COPY[VoiceFailureReason.UNKNOWN]!!.second

    private companion object {
        /** 原因 → (失败原因文案, 下一步)。下一步恒含手动输入，保证降级后功能不中断。 */
        val COPY: Map<VoiceFailureReason, Pair<String, String>> = mapOf(
            VoiceFailureReason.NO_SERVICE to Pair(
                "本机没有可用的语音识别服务",
                "请在下方文本框手动输入书名或关键词",
            ),
            VoiceFailureReason.NO_NETWORK to Pair(
                "网络不可用，语音识别需要联网",
                "检查网络后重试，或直接在文本框手动输入",
            ),
            VoiceFailureReason.RECOGNITION_ERROR to Pair(
                "语音识别出错，没能听清你说的内容",
                "可以重试一次，或直接在文本框手动输入",
            ),
            VoiceFailureReason.TIMEOUT to Pair(
                "录音超时，没有接收到有效语音",
                "按住麦克风后再说一次，或直接手动输入",
            ),
            VoiceFailureReason.EMPTY_AUDIO to Pair(
                "录音内容为空，没有采集到声音",
                "靠近麦克风再说一次，或直接手动输入",
            ),
            VoiceFailureReason.PERMISSION_DENIED to Pair(
                "麦克风权限未授予，无法录音",
                "在授权弹窗中允许麦克风权限，或直接手动输入",
            ),
            VoiceFailureReason.PERMISSION_PERMANENTLY_DENIED to Pair(
                "麦克风权限已被永久拒绝",
                "可到系统设置开启麦克风权限，也可以直接在文本框手动输入",
            ),
            VoiceFailureReason.UNKNOWN to Pair(
                "语音搜索暂时不可用",
                "请直接在文本框手动输入搜索",
            ),
        )
    }
}
