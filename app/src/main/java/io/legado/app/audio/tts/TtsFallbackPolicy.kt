package io.legado.app.audio.tts

import io.legado.app.audio.TtsIssue

/**
 * 系统 TTS 可用性裁决（AUDIO-TTS-01 kill switch，纯 JVM）。
 *
 * 〔规格口径〕引擎无语音 / 语音包缺失 / 初始化失败时给出对应边界提示；兜底闭环为
 * 「不可用则只显示文字高亮」，不崩、不静默崩溃、不假装在朗读。裁决结果与既有
 * [TtsIssue] 边界文案一一对应，壳层面板用 [TtsBoundary.describe] 渲染。
 */
enum class TtsFallback {
    /** 引擎可用，走正常朗读链路。 */
    AVAILABLE,

    /** 系统无任何文字转语音引擎。 */
    NO_ENGINE,

    /** 引擎在但目标语言语音包缺失。 */
    VOICE_PACK_MISSING,

    /** 初始化超时 / 失败。 */
    INIT_FAILED,

    /** 不可用兜底：只显示文字高亮，不出声。 */
    UNAVAILABLE_TEXT_ONLY,
}

object TtsFallbackPolicy {

    /**
     * 按可用性标志裁决。
     *
     * @param hasEngine 系统引擎列表非空。
     * @param voicePackOk 目标语言语音包可用（false 表示缺失）。
     * @param initOk 初始化回调成功（false 表示超时 / 失败）。
     */
    fun decide(hasEngine: Boolean, voicePackOk: Boolean, initOk: Boolean): TtsFallback {
        if (!hasEngine) return TtsFallback.NO_ENGINE
        if (!voicePackOk) return TtsFallback.VOICE_PACK_MISSING
        if (!initOk) return TtsFallback.INIT_FAILED
        return TtsFallback.AVAILABLE
    }

    /** 裁决是否落入纯文字高亮兜底。 */
    fun textOnly(decision: TtsFallback): Boolean = decision != TtsFallback.AVAILABLE

    /** 裁决对应的边界情形；AVAILABLE 返回 null。 */
    fun issueOf(decision: TtsFallback): TtsIssue? = when (decision) {
        TtsFallback.NO_ENGINE -> TtsIssue.NO_ENGINE
        TtsFallback.VOICE_PACK_MISSING -> TtsIssue.VOICE_PACK_MISSING
        TtsFallback.INIT_FAILED -> TtsIssue.INIT_FAILED
        else -> null
    }
}
