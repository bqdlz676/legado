package io.legado.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.os.Handler
import io.legado.app.utils.buildMainHandler
import java.util.Locale

/**
 * 系统 TextToSpeech 引擎桥（X74 桥件一）：初始化 / 就绪回调 / 语速 / 音色枚举 / 释放。
 *
 * 〔生命周期〕
 *  - [init] 构造系统引擎并等待就绪；[shutdown] 必须在持有页面 / 组件销毁时调用，幂等释放
 *    底层引擎句柄（stop + shutdown），重复调用不二次释放；
 *  - 用 `generation` 代数闸：异步初始化回调、超时任务只认当前代数，销毁 / 重建后的旧回调
 *    一律丢弃，不串台；
 *  - 所有回调经主线程 Handler 派发；公开方法可在主线程调用。
 *
 * 〔真实返回口径〕引擎列表取 [TextToSpeech.getEngines]，音色列表取 `engine.voices`，均为
 * 系统真实返回；桥件不内置、不编造任何引擎名或音色名。列表为空时如实给空列表。
 *
 * 〔离线口径〕本地引擎合成走本机音频管线，不触网；本桥不做联网探测，也不把断网环境误报
 * 成语音失败。语言包是否缺失以 `isLanguageAvailable` 的系统返回为准。
 *
 * 〔边界〕任一异常都 runCatching 收口，不向调用方抛平台异常；失败经 [Listener.onIssue]
 * 带 [TtsIssue] 与诊断串回传。
 */
class TtsEngineBridge(context: Context) {

    /** 引擎生命周期状态。 */
    enum class BridgeState { IDLE, INITIALIZING, READY, FAILED, RELEASED }

    /** 引擎层回执。 */
    interface Listener {
        /** 引擎就绪（语言层是否可用另见 [onIssue] 的 [TtsIssue.VOICE_PACK_MISSING]）。 */
        fun onReady()

        /** 边界情形：无引擎 / 语音包缺失 / 超时 / 初始化失败。 */
        fun onIssue(issue: TtsIssue, detail: String)
    }

    /** 合成进度回执， utteranceId 由调用方编码（控制器按句序号编解码）。 */
    interface ProgressListener {
        fun onUtteranceStart(utteranceId: String)
        fun onUtteranceDone(utteranceId: String)
        fun onUtteranceError(utteranceId: String, errorCode: Int)
        fun onRangeStart(utteranceId: String, start: Int, end: Int)
    }

    /** 音色快照：字段全部来自系统 [Voice]，locale 转 BCP-47 标签；无对应音色时列表为空。 */
    data class TtsVoiceInfo(
        val name: String,
        val localeTag: String,
        val quality: Int,
        val latency: Int,
    )

    private val appContext: Context = context.applicationContext
    private val mainHandler: Handler = buildMainHandler()

    private var engine: TextToSpeech? = null
    private var state: BridgeState = BridgeState.IDLE
    private var generation: Long = 0L
    private var listener: Listener? = null
    private var progressListener: ProgressListener? = null

    /** 当前状态快照，供面板与控制器裁决可用性。 */
    val currentState: BridgeState get() = state

    /** 系统已安装引擎的真实列表；未初始化 / 释放后返回空列表。 */
    fun availableEngines(): List<EngineInfo> = runCatching {
        if (state == BridgeState.RELEASED) return@runCatching emptyList()
        // 引擎枚举走临时探测实例（与 SpeakEngineViewModel 同族口径）：构造后读 engines，
        // 用完即 shutdown；TextToSpeech 无静态 getEngines(Context) 入口。
        val probe = TextToSpeech(appContext, null)
        val engines = probe.engines.orEmpty().map { EngineInfo(it.name, it.label) }
        probe.shutdown()
        engines
    }.getOrDefault(emptyList())

    /** 引擎已装引擎的展示快照。 */
    data class EngineInfo(val name: String, val label: CharSequence)

    /** 引擎当前音色的真实列表；未就绪返回空列表，不编造选项。 */
    fun availableVoices(): List<TtsVoiceInfo> = runCatching {
        val tts = engine ?: return@runCatching emptyList()
        tts.voices.orEmpty().map { it.toVoiceInfo() }
    }.getOrDefault(emptyList())

    /**
     * 初始化引擎。
     * @param enginePackage 指定引擎包名；null 走系统默认引擎。指定包名不在真实引擎列表时按
     *   [TtsIssue.NO_ENGINE] 回执。
     * @param locale 需要探测可用性的语言；null 不做语言包探测。
     * @param timeoutMs 初始化超时阈值，默认 [TtsBoundary.DEFAULT_TIMEOUT_MS]。
     */
    @Synchronized
    fun init(
        enginePackage: String? = null,
        locale: Locale? = null,
        timeoutMs: Long = TtsBoundary.DEFAULT_TIMEOUT_MS,
        listener: Listener,
    ) {
        if (state == BridgeState.RELEASED) return
        this.listener = listener
        val engines = availableEngines()
        if (engines.isEmpty()) {
            state = BridgeState.FAILED
            listener.onIssue(TtsIssue.NO_ENGINE, "系统引擎列表为空")
            return
        }
        if (!enginePackage.isNullOrBlank() && engines.none { it.name == enginePackage }) {
            state = BridgeState.FAILED
            listener.onIssue(
                TtsIssue.NO_ENGINE,
                "指定引擎 $enginePackage 不在系统引擎列表: ${engines.joinToString { it.name }}",
            )
            return
        }

        val gen = ++generation
        state = BridgeState.INITIALIZING
        mainHandler.postDelayed({ onInitTimeout(gen) }, timeoutMs)

        val tts = runCatching {
            if (enginePackage.isNullOrBlank()) {
                TextToSpeech(appContext) { status -> onInitResult(gen, status, locale) }
            } else {
                TextToSpeech(appContext, { status -> onInitResult(gen, status, locale) }, enginePackage)
            }
        }.getOrElse {
            state = BridgeState.FAILED
            listener.onIssue(TtsIssue.INIT_FAILED, it.message ?: "引擎构造异常")
            return
        }
        engine = tts
    }

    private fun onInitResult(gen: Long, status: Int, locale: Locale?) {
        mainHandler.post {
            synchronized(this) {
                if (gen != generation || state == BridgeState.RELEASED) return@synchronized
                if (status != TextToSpeech.SUCCESS) {
                    state = BridgeState.FAILED
                    releaseHandle()
                    listener?.onIssue(TtsIssue.INIT_FAILED, "初始化状态码=$status")
                    return@synchronized
                }
                val tts = engine ?: return@synchronized
                runCatching {
                    tts.setOnUtteranceProgressListener(bridgeProgressListener)
                }
                if (locale != null) {
                    val availability = runCatching { tts.isLanguageAvailable(locale) }.getOrNull()
                    if (availability == null || isLanguageMissing(availability)) {
                        listener?.onIssue(
                            TtsIssue.VOICE_PACK_MISSING,
                            "语言 ${locale.toLanguageTag()} 可用性码=$availability",
                        )
                    }
                }
                state = BridgeState.READY
                listener?.onReady()
            }
        }
    }

    private fun onInitTimeout(gen: Long) {
        synchronized(this) {
            if (gen != generation || state != BridgeState.INITIALIZING) return
            state = BridgeState.FAILED
            releaseHandle()
            listener?.onIssue(TtsIssue.INIT_TIMEOUT, "等待初始化回调超过阈值")
        }
    }

    private fun isLanguageMissing(code: Int): Boolean = when (code) {
        TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> true
        else -> false
    }

    /** 设置语速（倍速），钳制在 0.5x–2.0x；未就绪时忽略，不排队。 */
    @Synchronized
    fun setSpeechRate(rate: Float) {
        if (state != BridgeState.READY) return
        val clamped = rate.coerceIn(0.5f, 2.0f)
        runCatching { engine?.setSpeechRate(clamped) }
    }

    /** 按名选用音色；找不到同名音色时保持当前音色，不报错。 */
    @Synchronized
    fun setVoice(voiceName: String) {
        val tts = engine ?: return
        runCatching {
            tts.voices.orEmpty().firstOrNull { it.name == voiceName }?.let { tts.voice = it }
        }
    }

    /**
     * 提交一段合成。[queueMode] 取 [TextToSpeech.QUEUE_FLUSH] / [TextToSpeech.QUEUE_ADD]；
     * 返回系统 speak 结果，未就绪或异常返回 [TextToSpeech.ERROR]。
     */
    @Synchronized
    fun speak(text: String, utteranceId: String, queueMode: Int): Int {
        val tts = engine ?: return TextToSpeech.ERROR
        if (state != BridgeState.READY) return TextToSpeech.ERROR
        return runCatching { tts.speak(text, queueMode, null, utteranceId) }
            .getOrElse { TextToSpeech.ERROR }
    }

    /**
     * 提交一段静音 utterance，用于句段间按停顿策略留隙；未就绪 / 异常返回 [TextToSpeech.ERROR]。
     * 仅透传系统引擎 `playSilentUtterance` 能力，不引入新依赖；部分引擎不支持时回执 ERROR，
     * 合成侧按无停顿兜底，不崩。
     */
    @Synchronized
    fun speakSilentUtterance(durationMs: Long, utteranceId: String, queueMode: Int): Int {
        val tts = engine ?: return TextToSpeech.ERROR
        if (state != BridgeState.READY) return TextToSpeech.ERROR
        return runCatching { tts.playSilentUtterance(durationMs, queueMode, utteranceId) }
            .getOrElse { TextToSpeech.ERROR }
    }

    /** 停止当前队列合成；不释放引擎句柄。 */
    @Synchronized
    fun stop() {
        runCatching { engine?.stop() }
    }

    /** 释放引擎句柄：页面 / 组件销毁时必须调用；幂等。 */
    @Synchronized
    fun shutdown() {
        if (state == BridgeState.RELEASED) return
        generation++
        releaseHandle()
        state = BridgeState.RELEASED
        listener = null
        progressListener = null
    }

    fun setProgressListener(listener: ProgressListener?) {
        progressListener = listener
    }

    private fun releaseHandle() {
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
        engine = null
    }

    private val bridgeProgressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {
            mainHandler.post { progressListener?.onUtteranceStart(utteranceId) }
        }

        override fun onDone(utteranceId: String) {
            mainHandler.post { progressListener?.onUtteranceDone(utteranceId) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) {
            mainHandler.post { progressListener?.onUtteranceError(utteranceId, TextToSpeech.ERROR) }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            mainHandler.post { progressListener?.onUtteranceError(utteranceId ?: "", errorCode) }
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            mainHandler.post { progressListener?.onRangeStart(utteranceId ?: "", start, end) }
        }
    }

    private fun Voice.toVoiceInfo() = TtsVoiceInfo(
        name = name,
        localeTag = locale.toLanguageTag(),
        quality = quality,
        latency = latency,
    )
}
