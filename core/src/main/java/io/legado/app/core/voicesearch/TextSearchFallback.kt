package io.legado.app.core.voicesearch

/**
 * 文本搜索降级模型（纯 JVM 内核）。
 *
 * 为什么需要它：语音不可用（权限拒绝 / 无服务 / 断网 / 识别失败 / 超时 / 空音频）时，kill switch
 * 自动切到文本搜索，上层凭本模型渲染文本框：带什么初始词、占位提示、是否自动聚焦、降级说明文案。
 * 降级不丢功能——文本框可编辑，用户手动输入即走正常搜索。
 *
 * 〔不变量〕placeholder 与 explanation 必须非空（降级态不能给空白说明）；query 可空（尚无 partial 词）；
 * focusTextInput 恒为 true（降级进来直接落键盘，省去再点一次输入框）。
 */
data class TextSearchFallback(
    /** 文本框初始词，可为 null（无带到文本框的部分识别结果）。 */
    val query: String?,
    /** 输入框占位提示，非空。 */
    val placeholder: String,
    /** 是否自动聚焦文本框并弹出键盘，默认 true。 */
    val focusTextInput: Boolean = true,
    /** 降级说明（为什么降级 + 可行动下一步），非空。 */
    val explanation: String,
    /** 降级来源分类，便于上层埋点 / 分流。 */
    val source: FallbackSource,
) {

    /** 降级来源：与 [VoiceFailureReason] 对齐，另列权限拒绝两类。 */
    enum class FallbackSource {
        PERMISSION_DENIED,
        PERMISSION_PERMANENTLY_DENIED,
        NO_SERVICE,
        NO_NETWORK,
        RECOGNITION_FAILURE,
        TIMEOUT,
        EMPTY_AUDIO,
    }

    init {
        require(placeholder.isNotBlank()) { "文本搜索降级占位提示不能为空" }
        require(explanation.isNotBlank()) { "文本搜索降级说明不能为空" }
    }

    companion object {
        /** 通用占位提示。 */
        const val DEFAULT_PLACEHOLDER: String = "输入书名、作者或关键词"

        /**
         * 规整查询词：去首尾空白；空串 / 全空白回落 null。
         * 成功识别结果交给搜索前统一过这里，保证入框查询非空且不带首尾空格。
         */
        fun sanitizeQuery(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.ifBlank { null }
        }

        /** 权限拒绝降级：入口不消失，点击进文本搜索并说明。 */
        fun forPermissionDenied(permanently: Boolean, partialQuery: String? = null): TextSearchFallback {
            val source = if (permanently) FallbackSource.PERMISSION_PERMANENTLY_DENIED else FallbackSource.PERMISSION_DENIED
            val explanation = if (permanently) {
                "麦克风权限已被永久拒绝，系统不再弹出授权框；已为你打开文本搜索，可手动输入，或到系统设置中开启麦克风权限。"
            } else {
                "语音搜索需要麦克风权限，当前未授权；已为你打开文本搜索，可直接手动输入，也可返回授权后再用语音。"
            }
            return TextSearchFallback(
                query = sanitizeQuery(partialQuery),
                placeholder = DEFAULT_PLACEHOLDER,
                explanation = explanation,
                source = source,
            )
        }

        /** 识别 / 采集失败降级：失败原因 + 下一步拼进说明文案。 */
        fun fromFailure(failure: VoiceFailure, partialQuery: String? = null): TextSearchFallback = TextSearchFallback(
            query = sanitizeQuery(partialQuery),
            placeholder = DEFAULT_PLACEHOLDER,
            explanation = "${failure.userMessage}。${failure.nextAction}",
            source = failure.toSource(),
        )
    }
}

/** 失败原因 → 降级来源分类。 */
private fun VoiceFailureReason.toSource(): TextSearchFallback.FallbackSource = when (this) {
    VoiceFailureReason.NO_SERVICE -> TextSearchFallback.FallbackSource.NO_SERVICE
    VoiceFailureReason.NO_NETWORK -> TextSearchFallback.FallbackSource.NO_NETWORK
    VoiceFailureReason.RECOGNITION_ERROR -> TextSearchFallback.FallbackSource.RECOGNITION_FAILURE
    VoiceFailureReason.TIMEOUT -> TextSearchFallback.FallbackSource.TIMEOUT
    VoiceFailureReason.EMPTY_AUDIO -> TextSearchFallback.FallbackSource.EMPTY_AUDIO
    VoiceFailureReason.PERMISSION_DENIED -> TextSearchFallback.FallbackSource.PERMISSION_DENIED
    VoiceFailureReason.PERMISSION_PERMANENTLY_DENIED -> TextSearchFallback.FallbackSource.PERMISSION_PERMANENTLY_DENIED
    VoiceFailureReason.UNKNOWN -> TextSearchFallback.FallbackSource.RECOGNITION_FAILURE
}

private fun VoiceFailure.toSource(): TextSearchFallback.FallbackSource = reason.toSource()
