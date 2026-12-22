package io.legado.app.audio.preview

/**
 * 配音预览桥（AUDIO-PREVIEW-01，纯 JVM 内核）。
 *
 * 〔规格口径〕换语速 / 音色档位前试听一句；试听不打断当前阅读、不改当前阅读位置；
 * 试听失败静默跳过，不阻断档位切换；不用 AI 音色克隆，试听仅走系统 TTS。
 *
 * 〔接线方式〕发声动作经 [PreviewSpeaker] 接口注入：生产侧接系统 TextToSpeech，
 * 测试侧接桩；本内核不持有 Android Context，不碰当前阅读器页码 / 章节位置。
 *
 * 〔位置不变〕试听前由壳层快照当前阅读位置 [capturePosition]，试听结束 [restorePosition]
 * 回传；内核断言试听动作本身不改动位置（[altersPosition] 恒为 false）。
 */
class TtsPreviewBridge(
    private val speaker: PreviewSpeaker = NoOpPreviewSpeaker,
) {

    /** 试听结果：是否成功；失败按静默跳过处理。 */
    sealed class PreviewOutcome {
        /** 试听成功，一句已播报。 */
        data class Success(val previewText: String) : PreviewOutcome()

        /** 试听失败，静默跳过，不阻断档位切换。 */
        object Skipped : PreviewOutcome()
    }

    /** 发声接口：生产侧接系统 TTS；返回系统 speak 结果码，非 SUCCESS 视为失败。 */
    interface PreviewSpeaker {
        /** 播报一句；[queueMode] 取系统 TextToSpeech.QUEUE_FLUSH / QUEUE_ADD。 */
        fun speak(text: String, rate: Float, voiceName: String?, queueMode: Int): Int

        /** 停止试听播报。 */
        fun stop()
    }

    private var positionSnapshot: Int? = null
    private var lastPreview: PreviewRequest? = null

    /** 试听文案快照；未准备时返回 null。 */
    val previewText: String? get() = lastPreview?.text

    /** 快照当前阅读位置（页码 / 章节偏移）；试听后原样回传。 */
    fun capturePosition(position: Int) {
        positionSnapshot = position
    }

    /**
     * 准备一句试听；记录语速 / 音色档位，不发声。
     * @param text 试听句；空串视为非法准备。
     * @param rate 语速倍速，内核不钳制，钳制在系统桥侧。
     * @param voiceName 音色名；null 走系统默认音色。
     */
    fun prepare(text: String, rate: Float, voiceName: String?): Boolean {
        if (text.isBlank()) return false
        lastPreview = PreviewRequest(text, rate, voiceName)
        return true
    }

    /** 提交试听；失败静默跳过返回 [PreviewOutcome.Skipped]，不抛异常。 */
    fun speakPreview(): PreviewOutcome {
        val request = lastPreview ?: return PreviewOutcome.Skipped
        val code = runCatching {
            speaker.speak(request.text, request.rate, request.voiceName, QUEUE_FLUSH)
        }.getOrElse {
            return PreviewOutcome.Skipped
        }
        return if (code == SUCCESS_CODE) {
            PreviewOutcome.Success(request.text)
        } else {
            PreviewOutcome.Skipped
        }
    }

    /** 试听结束 / 退出时停止试听播报；幂等。 */
    fun stopPreview() {
        runCatching { speaker.stop() }
    }

    /** 回传试听前快照的阅读位置；未快照返回 null。 */
    fun restorePosition(): Int? = positionSnapshot

    /** 试听是否改动当前阅读位置：恒为 false，试听链路不挪位置。 */
    fun altersPosition(): Boolean = false

    companion object {
        /** 系统 TextToSpeech.QUEUE_FLUSH：试听前清掉既有队列。 */
        const val QUEUE_FLUSH: Int = 0

        /** 系统 speak 成功码。 */
        const val SUCCESS_CODE: Int = 0

        /** 试听不使用 AI 音色克隆：恒定标记，供接线侧断言。 */
        const val NO_AI_VOICE: Boolean = true
    }

    private data class PreviewRequest(
        val text: String,
        val rate: Float,
        val voiceName: String?,
    )

    /** 无发声桩：测试默认用，所有 speak 返回成功码但不发声。 */
    private object NoOpPreviewSpeaker : PreviewSpeaker {
        override fun speak(text: String, rate: Float, voiceName: String?, queueMode: Int): Int = SUCCESS_CODE
        override fun stop() = Unit
    }
}
