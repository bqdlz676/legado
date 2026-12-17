package io.legado.app.audio

import android.speech.tts.TextToSpeech
import kotlin.math.roundToInt

/**
 * 朗读进度控制器（X74 桥件三）：当前句回调 + 剩余时长估算 + 句子跳转。
 *
 * 〔职责〕持有断句结果与当前句游标，把引擎桥的 utterance 进度翻译成「当前句」级别的回执：
 *  - [onCurrentSegment] 回传当前句 [TtsSegment]，壳层直接用 `charStart / charEnd` 高亮；
 *  - [onRemainingEstimate] 回传剩余时长估算（毫秒，估算值非精确计时）；
 *  - [onPlaybackStateChange] 回传播放 / 暂停状态。
 *
 * 〔跳转〕[next] / [prev] / [jumpTo] 在句段区间内钳制；播放中跳转先停当前 utterance 再
 * 提交目标句。代数闸 `activeGeneration`：旧 utterance 的迟到回调不覆盖跳转后的新游标。
 *
 * 〔生命周期〕控制器不持有引擎；[release] 解绑进度监听并 stop 队列，引擎句柄的
 * `shutdown` 由宿主在页面销毁时调 [TtsEngineBridge.shutdown] 收口。
 */
class TtsPlaybackController(private val bridge: TtsEngineBridge) {

    /** 每字基准合成毫秒数 @1.0x 语速；估算用，不代表引擎实测耗时。 */
    // const 只允许顶层/对象/伴生对象；普通类内用普通 val 承载常量值。
    private val MS_PER_CHAR = 220L

    private var segments: List<TtsSegment> = emptyList()
    private var currentIndex = 0
    private var playing = false
    private var speed = 1.0f
    /** 播放代数闸：每次播放 / 暂停 / 跳转 / 重灌正文 / 释放递增，迟到旧回调一律丢弃。 */
    private var activeGeneration = 0L

    /** 当前句回调：参数为句段，含起止字符下标，供高亮。 */
    var onCurrentSegment: ((TtsSegment) -> Unit)? = null

    /** 剩余时长估算回调：毫秒。 */
    var onRemainingEstimate: ((Long) -> Unit)? = null

    /** 播放状态变化回调：true 播放中 / false 暂停或停止。 */
    var onPlaybackStateChange: ((Boolean) -> Unit)? = null

    /** 合成侧错误 / 边界回执。 */
    var onIssue: ((TtsIssue, String) -> Unit)? = null

    init {
        bridge.setProgressListener(object : TtsEngineBridge.ProgressListener {
            override fun onUtteranceStart(utteranceId: String) {
                val (index, gen) = utteranceTag(utteranceId) ?: return
                synchronized(this@TtsPlaybackController) {
                    if (gen != activeGeneration) return
                    if (index != currentIndex) return
                    notifyCurrentSegment()
                }
            }

            override fun onUtteranceDone(utteranceId: String) {
                val (index, gen) = utteranceTag(utteranceId) ?: return
                synchronized(this@TtsPlaybackController) {
                    if (gen != activeGeneration) return
                    if (index != currentIndex || !playing) return
                    advanceToNext()
                }
            }

            override fun onUtteranceError(utteranceId: String, errorCode: Int) {
                // 静音留隙 utterance 失败不影响正文朗读：部分引擎不支持 playSilentUtterance，
                // 按无停顿兜底，不置停播放、不上抛错误。
                if (utteranceId.startsWith("sil:")) return
                val tag = utteranceTag(utteranceId)
                synchronized(this@TtsPlaybackController) {
                    if (tag != null && tag.second != activeGeneration) return
                    if (playing) {
                        playing = false
                        notifyPlaybackState()
                    }
                    onIssue?.invoke(TtsIssue.INIT_FAILED, "utterance=$utteranceId errorCode=$errorCode")
                }
            }

            override fun onRangeStart(utteranceId: String, start: Int, end: Int) {
                // 词级区间随当前句回执上抛：句段下标已含句内偏移口径，壳层需要字级高亮时
                // 可在当前句 [TtsSegment.charStart] 上叠加 start。
                val (index, gen) = utteranceTag(utteranceId) ?: return
                synchronized(this@TtsPlaybackController) {
                    if (gen != activeGeneration) return
                    val segment = currentSegment() ?: return
                    onCurrentSegment?.invoke(segment)
                }
            }
        })
    }

    /**
     * 灌入正文：断句并重置游标；正文为空时句段列表为空，面板显示空态兜底文案。
     * @param dictionary 可选数据词典注入（典故 / 人名 / 地名）；null 回落纯标点分段。
     */
    fun bind(content: String, dictionary: TtsPauseDictionary? = null) {
        synchronized(this) {
            segments = TtsSegmenter.segment(content, dictionary)
            currentIndex = 0
            playing = false
            activeGeneration++
            notifyCurrentSegment()
            notifyRemaining()
            notifyPlaybackState()
        }
    }

    /** 播放 / 继续：从当前句提交合成。 */
    fun play() {
        synchronized(this) {
            val segment = currentSegment() ?: return
            if (bridge.currentState != TtsEngineBridge.BridgeState.READY) {
                onIssue?.invoke(TtsIssue.INIT_FAILED, "引擎未就绪，state=${bridge.currentState}")
                return
            }
            activeGeneration++
            val result = bridge.speak(
                segment.text,
                utteranceId(currentIndex),
                TextToSpeech.QUEUE_FLUSH,
            )
            if (result == TextToSpeech.ERROR) {
                onIssue?.invoke(TtsIssue.INIT_FAILED, "speak 返回 ERROR: ${segment.text.take(20)}")
                return
            }
            playing = true
            notifyPlaybackState()
            notifyCurrentSegment()
            notifyRemaining()
        }
    }

    /** 暂停：停当前队列，保留游标。 */
    fun pause() {
        synchronized(this) {
            if (!playing) return
            activeGeneration++
            bridge.stop()
            playing = false
            notifyPlaybackState()
        }
    }

    /** 上一句；播放中则立即改播上一句。回到首句后再按上一句保持首句。 */
    fun prev() {
        jumpTo((currentIndex - 1).coerceAtLeast(0))
    }

    /** 下一句；播放中则立即改播下一句。到末句后再按下一句保持末句。 */
    fun next() {
        jumpTo((currentIndex + 1).coerceAtMost(segments.lastIndex))
    }

    /** 跳转到指定句序号；越界忽略。 */
    fun jumpTo(index: Int) {
        synchronized(this) {
            if (index !in segments.indices || index == currentIndex) return
            activeGeneration++
            bridge.stop()
            currentIndex = index
            if (playing) {
                val segment = currentSegment() ?: return
                val result = bridge.speak(
                    segment.text,
                    utteranceId(currentIndex),
                    TextToSpeech.QUEUE_FLUSH,
                )
                if (result == TextToSpeech.ERROR) {
                    onIssue?.invoke(TtsIssue.INIT_FAILED, "跳转后 speak 返回 ERROR")
                    playing = false
                    notifyPlaybackState()
                    return
                }
            }
            notifyCurrentSegment()
            notifyRemaining()
        }
    }

    /** 设置语速倍速（0.5–2.0），同步到引擎。 */
    fun setSpeed(rate: Float) {
        synchronized(this) {
            speed = rate.coerceIn(0.5f, 2.0f)
            bridge.setSpeechRate(speed)
            notifyRemaining()
        }
    }

    /** 当前语速倍速快照。 */
    val currentSpeed: Float get() = speed

    /** 当前句段；无句段返回 null。 */
    fun currentSegment(): TtsSegment? = segments.getOrNull(currentIndex)

    /** 句段总数。 */
    val segmentCount: Int get() = segments.size

    /** 当前句序号（从 0 起）；无句段返回 -1。 */
    val currentIndexSnapshot: Int get() = if (segments.isEmpty()) -1 else currentIndex

    /** 是否播放中。 */
    val isPlaying: Boolean get() = playing

    /**
     * 剩余时长估算（毫秒）：未朗读句段（含当前句整句，保守口径）字数 × 每字基准毫秒 ÷ 语速。
     * 估算值，供面板展示「约 N 分 N 秒」，不作为进度精确计时。
     */
    fun estimateRemainingMs(): Long {
        synchronized(this) {
            val restChars = segments.drop(currentIndex).sumOf { it.charCount }
            if (restChars == 0) return 0L
            return (restChars * MS_PER_CHAR / speed.coerceAtLeast(0.5f)).roundToInt().toLong()
        }
    }

    /** 解绑监听并停止队列；不关闭引擎（引擎释放归宿主）。 */
    fun release() {
        synchronized(this) {
            activeGeneration++
            playing = false
            bridge.stop()
            bridge.setProgressListener(null)
            onCurrentSegment = null
            onRemainingEstimate = null
            onPlaybackStateChange = null
            onIssue = null
        }
    }

    private fun advanceToNext() {
        if (currentIndex >= segments.lastIndex) {
            playing = false
            notifyPlaybackState()
            return
        }
        val previous = currentSegment()
        currentIndex++
        val segment = currentSegment() ?: return
        // 句段间留隙：取上一段后停顿与下一段前停顿的较大值；静音 utterance 排在句段之前。
        // 其回执 id 前缀 sil，进度解析按非 seg 忽略，不串台。
        val gapMs = maxOf(previous?.pauseAfterMs ?: 0, segment.pauseBeforeMs)
        if (gapMs > 0) {
            bridge.speakSilentUtterance(
                gapMs.toLong(),
                "sil:$currentIndex:$activeGeneration",
                TextToSpeech.QUEUE_ADD,
            )
        }
        val result = bridge.speak(
            segment.text,
            utteranceId(currentIndex),
            TextToSpeech.QUEUE_ADD,
        )
        if (result == TextToSpeech.ERROR) {
            playing = false
            notifyPlaybackState()
            onIssue?.invoke(TtsIssue.INIT_FAILED, "连读下一句 speak 返回 ERROR")
            return
        }
        notifyCurrentSegment()
        notifyRemaining()
    }

    private fun utteranceId(index: Int): String = "seg:$index:$activeGeneration"

    /** 解析 utteranceId 为 (句序号, 提交时代数)；格式不符返回 null。 */
    private fun utteranceTag(utteranceId: String): Pair<Int, Long>? {
        val parts = utteranceId.split(':')
        if (parts.size != 3 || parts[0] != "seg") return null
        val index = parts[1].toIntOrNull() ?: return null
        val gen = parts[2].toLongOrNull() ?: return null
        return index to gen
    }

    private fun notifyCurrentSegment() {
        currentSegment()?.let { onCurrentSegment?.invoke(it) }
    }

    private fun notifyRemaining() {
        onRemainingEstimate?.invoke(estimateRemainingMs())
    }

    private fun notifyPlaybackState() {
        onPlaybackStateChange?.invoke(playing)
    }
}
