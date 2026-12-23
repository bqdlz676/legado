package io.legado.app.audio.tts

/**
 * 「听文字 → 转文字」状态链（AUDIO-TTS-01，纯 JVM 状态机）。
 *
 * 〔规格口径〕听书会话内可展示文字高亮；需要时把朗读切换为纯文字阅读；系统 TTS 不可用时
 * 直接落到不可用态，只显示文字高亮。状态机只接受合法迁移，非法迁移被忽略并返回 false，
 * 壳层按当前态渲染文案与入口。
 *
 * 〔链路〕IDLE → LISTENING（开始听书）⇄ READING_TEXT（会话内看文字高亮）；
 * LISTENING / READING_TEXT → SWITCHING（转文字）→ READING_TEXT；
 * 任一态 → UNAVAILABLE（引擎不可用兜底）；UNAVAILABLE 经复位回到 IDLE。
 */
enum class ListenChainState {
    /** 未进入听书会话。 */
    IDLE,

    /** 朗读中。 */
    LISTENING,

    /** 会话内展示文字高亮阅读。 */
    READING_TEXT,

    /** 正在由朗读切到纯文字。 */
    SWITCHING,

    /** 引擎不可用，只显示文字高亮。 */
    UNAVAILABLE,
}

class ListenModeStateMachine {

    /** 当前链路状态。 */
    var state: ListenChainState = ListenChainState.IDLE
        private set

    /** 开始听书；仅 IDLE 可进入。 */
    fun startListen(): Boolean {
        if (state != ListenChainState.IDLE) return false
        state = ListenChainState.LISTENING
        return true
    }

    /** 会话内切到看文字高亮；朗读中可进入。 */
    fun showText(): Boolean {
        if (state != ListenChainState.LISTENING) return false
        state = ListenChainState.READING_TEXT
        return true
    }

    /** 从文字高亮回到朗读。 */
    fun backToListen(): Boolean {
        if (state != ListenChainState.READING_TEXT) return false
        state = ListenChainState.LISTENING
        return true
    }

    /** 转文字：朗读 / 看文字 → 切换中 → 纯文字阅读。 */
    fun switchToText(): Boolean {
        if (state != ListenChainState.LISTENING && state != ListenChainState.READING_TEXT) return false
        state = ListenChainState.SWITCHING
        return true
    }

    /** 切换完成回执；仅切换中可回到 READING_TEXT。 */
    fun finishSwitch(): Boolean {
        if (state != ListenChainState.SWITCHING) return false
        state = ListenChainState.READING_TEXT
        return true
    }

    /** 引擎不可用兜底；非不可用态均可落入。 */
    fun markUnavailable(): Boolean {
        if (state == ListenChainState.UNAVAILABLE) return false
        state = ListenChainState.UNAVAILABLE
        return true
    }

    /** 复位到 IDLE。 */
    fun reset() {
        state = ListenChainState.IDLE
    }

    /** 是否允许离开朗读进入纯文字（转文字链路在途或已在文字态）。 */
    fun canLeaveToText(): Boolean =
        state == ListenChainState.READING_TEXT || state == ListenChainState.SWITCHING

    /** 当前态展示文案；供面板横幅 / 通知读取。 */
    val label: String
        get() = when (state) {
            ListenChainState.IDLE -> "未开始听书"
            ListenChainState.LISTENING -> "朗读中"
            ListenChainState.READING_TEXT -> "文字阅读"
            ListenChainState.SWITCHING -> "正在切换为文字"
            ListenChainState.UNAVAILABLE -> "朗读不可用，仅显示文字"
        }
}
