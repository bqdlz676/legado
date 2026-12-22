package io.legado.app.audio.tts

import io.legado.app.audio.TtsSegment

/**
 * 句级朗读跟踪器（AUDIO-TTS-01，纯 JVM 状态机，不持 Context、不读偏好、可离线单测）。
 *
 * 〔职责〕把断句器产出的 [TtsSegment] 列表收口成一个句索引状态机：当前句下标、句级
 * 播放/暂停/完成状态、上一句/下一句/跳转，以及 utteranceId 编解码。锁屏通知、MediaSession、
 * 耳机拔停、阅读页高亮四处都从同一状态源取当前句，不再各自缓存下标造成状态分叉。
 *
 * 〔边界〕空句段列表不崩：[current] 恒为 null，一切跳转返回 false；越界下标一律拒绝，
 * 不回退到 -1 或越界元素；状态机只接受合法迁移，非法迁移被忽略并返回 false。
 *
 * 〔utteranceId〕编码为 `aloud:<chapter>:<index>`，与既有朗读服务的 utterance 回执口径
 * 同族；解析失败返回 null，调用面按未识别回执兜底。
 */
class TtsSentenceTracker(
    private val segments: List<TtsSegment>,
) {

    /** 跟踪器状态：空闲 → 朗读中 / 暂停 → 完成。 */
    enum class TrackState { IDLE, SPEAKING, PAUSED, FINISHED }

    /** 当前状态，供通知 / 会话 / 高亮三处快照读取。 */
    var state: TrackState = TrackState.IDLE
        private set

    /** 当前句下标；-1 表示尚未开始。 */
    var currentIndex: Int = -1
        private set

    /** 句段总数。 */
    val size: Int get() = segments.size

    /** 当前句段；未开始 / 越界时返回 null。 */
    fun current(): TtsSegment? = segments.getOrNull(currentIndex)

    /** 跳到指定句并进入朗读中；下标越界返回 false，不改状态。 */
    fun begin(index: Int): Boolean {
        if (index < 0 || index >= segments.size) return false
        currentIndex = index
        state = TrackState.SPEAKING
        return true
    }

    /** 暂停朗读；仅朗读中 / 暂停态可进入暂停。 */
    fun pause(): Boolean {
        if (state != TrackState.SPEAKING && state != TrackState.PAUSED) return false
        state = TrackState.PAUSED
        return true
    }

    /** 从暂停恢复朗读；仅暂停态可恢复。 */
    fun resume(): Boolean {
        if (state != TrackState.PAUSED) return false
        state = TrackState.SPEAKING
        return true
    }

    /** 下一句；已到末句返回 false，不越界。 */
    fun next(): Boolean {
        if (currentIndex + 1 >= segments.size) return false
        return begin(currentIndex + 1)
    }

    /** 上一句；已到首句返回 false，不下溢。 */
    fun previous(): Boolean {
        if (currentIndex <= 0) return false
        return begin(currentIndex - 1)
    }

    /** 完成本次朗读；空列表也允许收尾。 */
    fun finish() {
        state = TrackState.FINISHED
    }

    /** 复位到未开始，清空句下标。 */
    fun reset() {
        state = TrackState.IDLE
        currentIndex = -1
    }

    companion object {
        private const val SCHEME = "aloud"

        /** 编码 utteranceId：`aloud:<chapter>:<index>`。 */
        fun utteranceId(chapter: String, index: Int): String =
            "$SCHEME:$chapter:$index"

        /**
         * 解析 utteranceId；非法形态 / 下标非负整数返回 null。
         * @return Pair(chapterId, sentenceIndex)
         */
        fun parseUtteranceId(id: String): Pair<String, Int>? {
            if (!id.startsWith("$SCHEME:")) return null
            val body = id.removePrefix("$SCHEME:")
            val colon = body.lastIndexOf(':')
            if (colon <= 0) return null
            val chapter = body.substring(0, colon)
            val index = body.substring(colon + 1).toIntOrNull() ?: return null
            if (index < 0) return null
            return chapter to index
        }
    }
}
