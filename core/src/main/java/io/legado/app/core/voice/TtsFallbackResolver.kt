package io.legado.app.core.voice

/**
 * 朗读「TTS 引擎降级链与音色补偿裁决」纯 JVM 内核（core 侧只出引擎 / 音色选择与补偿决策，
 * 不起线程、不读时钟 / 网络 / 文件、不引平台与 UI 类型、不调用任何语音合成 SDK；纯函数，
 * 同输入两次结果逐字段一致）。
 *
 * 〔本件定位〕给定请求语种、请求音色 id、已安装引擎能力表、网络状态与用户音高 / 语速偏好，
 * 裁决实际引擎 / 音色、降级级数、语种是否替换、音高 / 语速补偿值、是否需提示、是否不可朗读。
 * 语音合成、播放控制、高亮、设置跳转归后置接线层。
 *
 * 〔相邻域分工〕[SpeechChunkPlanner] 管切块边界；[SpeechResumeResolver] 管断点落点与重试档；
 * `core/rate/SpeechRatePolicy` 管语速倍率与时长估算。本件只回答「用哪个引擎、哪个音色、降了
 * 几级、补偿多少」，不重复上述职责。
 *
 * 〔降级链〕逐级裁决，每级都要有可用性证据（在网络可用池内、语种命中、音色存在），不许跳到
 * 最末：首选引擎 + 首选音色 → 同族其他引擎 → 系统默认引擎默认音色 → 离线包兜底 → 无候选不可
 * 朗读。语种先精确后族回退（如 zh-TW → zh-CN），替换必须显式标记，不得静默。
 *
 * 〔网络口径〕在线：在线 / 离线均可；离线：只选离线可用；未知：从严先取离线池，池空才放开
 * 在线池并留痕提示，不假定此刻有网。
 *
 * 〔边界口径〕能力表空 → [TtsFallbackOutcome.DataInsufficient]；请求语种空串 / 全空白 →
 * [TtsFallbackOutcome.NotAdmissible]；引擎语种集合空或音色列表空视为不可用并记证据；偏好
 * 越界钳到声明范围并留痕。禁 `null`、禁抛异常、禁静默降级、禁空白态。
 */
object TtsFallbackResolver {

    /** 偏好取值下界：音高 / 语速补偿统一落 [-100, 100]；规格未给范围，兜底口径。 */
    const val PREFERENCE_MIN: Int = -100

    /** 偏好取值上界：与 [PREFERENCE_MIN] 同口径，越界钳到此界并留痕。 */
    const val PREFERENCE_MAX: Int = 100

    /** 族回退表：键为请求语种，值为可兜底同族语种；未列入的不做跨族猜测。 */
    private val FAMILY_FALLBACK: Map<String, String> = mapOf(
        "zh-TW" to "zh-CN", "zh-HK" to "zh-CN", "zh-MO" to "zh-CN",
        "ja-JP" to "ja", "ja-KS" to "ja",
        "en-US" to "en", "en-GB" to "en",
        "classical-zh" to "zh-CN", "guwen" to "zh-CN",
    )

    /**
     * 裁决入口：空语种闸 → 空能力表闸 → 偏好钳位 → 网络缩池 → 逐级降级 → 无候选不可朗读。
     * @return sealed 五分支：[TtsFallbackOutcome.Normal] / [TtsFallbackOutcome.Degraded] /
     *   [TtsFallbackOutcome.Unreadable] / [TtsFallbackOutcome.DataInsufficient] /
     *   [TtsFallbackOutcome.NotAdmissible]。
     */
    fun resolve(request: TtsFallbackRequest): TtsFallbackOutcome {
        if (request.requestedLanguage.isEmpty() || request.requestedLanguage.isBlank()) {
            return TtsFallbackOutcome.NotAdmissible("请求语种为空串或全空白：须上层回传有效语种标识")
        }
        if (request.engines.isEmpty()) {
            return TtsFallbackOutcome.DataInsufficient("已安装引擎能力表为空：无引擎可裁决，须上层回传能力表")
        }

        val preference = clampPreference(request.preference)
        val evidence = mutableListOf<String>()
        val pool = networkPool(request.engines, request.network, evidence)

        val steps: List<Pair<FallbackLevel, (TtsFallbackRequest, List<TtsEngineCapability>, MutableList<String>) -> Candidate?>> = listOf(
            FallbackLevel.PREFERRED to ::pickPreferred,
            FallbackLevel.SAME_ENGINE_FAMILY to ::pickFamilyEngine,
            FallbackLevel.SYSTEM_DEFAULT to ::pickSystemDefault,
            FallbackLevel.OFFLINE_PACKAGE to ::pickOfflinePackage,
        )
        for ((level, pick) in steps) {
            val candidate = pick(request, pool.engines, evidence)
            if (candidate != null) {
                return buildResolved(request, candidate, level, preference.clamped, preference.changed, pool.relaxed, evidence)
            }
        }

        evidence += "链末：四级候选均无可用引擎 / 音色，判不可朗读"
        return TtsFallbackOutcome.Unreadable(
            reason = "无满足语种与网络条件的可用引擎：首选 / 同族 / 系统默认 / 离线包四级均无候选",
            trace = evidence.toList(),
        )
    }

    // ---- 内部实现 ----

    /** 偏好钳位结果：[clamped] 钳后值，[changed] 原值是否越界被改。 */
    private data class ClampedPreference(val clamped: TtsPreference, val changed: Boolean)

    /** 偏好钳到 [PREFERENCE_MIN]..[PREFERENCE_MAX]；越界留痕，不抛异常。 */
    private fun clampPreference(preference: TtsPreference): ClampedPreference {
        val pitch = preference.pitch.coerceIn(PREFERENCE_MIN, PREFERENCE_MAX)
        val speed = preference.speed.coerceIn(PREFERENCE_MIN, PREFERENCE_MAX)
        return ClampedPreference(TtsPreference(pitch, speed), pitch != preference.pitch || speed != preference.speed)
    }

    /** 网络缩池结果：[engines] 可用引擎；[relaxed] 未知网络下是否放开了在线池。 */
    private data class NetworkPool(val engines: List<TtsEngineCapability>, val relaxed: Boolean)

    /** 按网络缩池；语种集合空或音色列表空视为不可用，剔除并记证据。 */
    private fun networkPool(
        engines: List<TtsEngineCapability>,
        network: NetworkState,
        evidence: MutableList<String>,
    ): NetworkPool {
        val usable = engines.filter { engine ->
            when {
                engine.languages.isEmpty() -> {
                    evidence += "引擎 ${engine.engineId} 语种集合为空：按不可用剔除"; false
                }
                engine.voices.isEmpty() -> {
                    evidence += "引擎 ${engine.engineId} 音色列表为空：按不可用剔除"; false
                }
                else -> true
            }
        }
        return when (network) {
            NetworkState.Online -> NetworkPool(usable, relaxed = false)
            NetworkState.Offline -> {
                val offline = usable.filter { it.offlineCapable }
                evidence += "离线状态：仅保留离线可用引擎 ${offline.size} / ${usable.size}"
                NetworkPool(offline, relaxed = false)
            }
            NetworkState.Unknown -> {
                val offline = usable.filter { it.offlineCapable }
                if (offline.isNotEmpty()) {
                    evidence += "网络未知：从严取离线池 ${offline.size} 个引擎"
                    NetworkPool(offline, relaxed = false)
                } else {
                    evidence += "网络未知且离线池为空：放开在线池兜底，须提示用户核对网络"
                    NetworkPool(usable, relaxed = true)
                }
            }
        }
    }

    /** 语种命中：[exact] 精确命中；[language] 实际命中语种（替换时为兜底语种）。 */
    private data class LanguageMatch(val exact: Boolean, val language: String)

    /** 语种匹配：先精确，再族回退；都不中返回 null，不跨族猜测。 */
    private fun matchLanguage(engine: TtsEngineCapability, requested: String): LanguageMatch? {
        if (requested in engine.languages) return LanguageMatch(exact = true, language = requested)
        val fallback = FAMILY_FALLBACK[requested]
        if (fallback != null && fallback in engine.languages) return LanguageMatch(exact = false, language = fallback)
        return null
    }

    /** 候选中间态：命中引擎、音色、语种匹配、是否仍用请求音色。 */
    private data class Candidate(
        val engine: TtsEngineCapability,
        val voice: TtsVoice,
        val match: LanguageMatch,
        val requestedVoiceKept: Boolean,
    )

    /** L0：请求引擎 + 请求音色 + 精确语种；未指定引擎时本级跳过。 */
    private fun pickPreferred(
        request: TtsFallbackRequest,
        pool: List<TtsEngineCapability>,
        evidence: MutableList<String>,
    ): Candidate? {
        if (request.requestedEngineId.isEmpty()) {
            evidence += "L0 首选：未指定请求引擎，本级跳过"; return null
        }
        val engine = pool.firstOrNull { it.engineId == request.requestedEngineId }
            ?: run { evidence += "L0 首选：请求引擎 ${request.requestedEngineId} 不在网络可用池，本级跳过"; return null }
        val match = matchLanguage(engine, request.requestedLanguage)
            ?: run { evidence += "L0 首选：引擎 ${engine.engineId} 不支持语种 ${request.requestedLanguage}，本级跳过"; return null }
        val voice = engine.voices.firstOrNull { it.voiceId == request.requestedVoiceId }
            ?: run { evidence += "L0 首选：引擎 ${engine.engineId} 无音色 ${request.requestedVoiceId}，本级跳过"; return null }
        evidence += "L0 首选：引擎 ${engine.engineId} 命中音色 ${voice.voiceId}（语种 ${match.language}）"
        return Candidate(engine, voice, match, requestedVoiceKept = true)
    }

    /** L1：同族其他在线引擎；离线包引擎归 L3 末级；优先同 id 音色，否则取默认音色。 */
    private fun pickFamilyEngine(
        request: TtsFallbackRequest,
        pool: List<TtsEngineCapability>,
        evidence: MutableList<String>,
    ): Candidate? {
        val matched = pool.filter { it.engineId != request.requestedEngineId && !it.offlineCapable }.mapNotNull { engine ->
            val match = matchLanguage(engine, request.requestedLanguage) ?: return@mapNotNull null
            val voice = engine.voices.firstOrNull { it.voiceId == request.requestedVoiceId } ?: engine.voices.first()
            Candidate(engine, voice, match, requestedVoiceKept = voice.voiceId == request.requestedVoiceId)
        }
        val best = rank(matched).firstOrNull() ?: run {
            evidence += "L1 同族引擎：池内无支持语种 ${request.requestedLanguage} 的其他引擎，本级跳过"; return null
        }
        evidence += "L1 同族：选中引擎 ${best.engine.engineId} 音色 ${best.voice.voiceId}"
        return best
    }

    /** L2：在线系统默认引擎（标记优先）默认音色；离线包引擎归 L3；语种可族回退。 */
    private fun pickSystemDefault(
        request: TtsFallbackRequest,
        pool: List<TtsEngineCapability>,
        evidence: MutableList<String>,
    ): Candidate? {
        val matched = pool.filter { !it.offlineCapable }.mapNotNull { engine ->
            val match = matchLanguage(engine, request.requestedLanguage) ?: return@mapNotNull null
            Candidate(engine, engine.voices.first(), match, requestedVoiceKept = false)
        }.sortedWith(
            compareByDescending<Candidate> { it.engine.systemDefault }
                .thenByDescending { it.engine.quality.rank }
                .thenBy { it.engine.engineId },
        )
        val best = matched.firstOrNull() ?: run {
            evidence += "L2 系统默认：池内无族回退语种候选，本级跳过"; return null
        }
        evidence += "L2 系统默认：选中引擎 ${best.engine.engineId} 默认音色 ${best.voice.voiceId}"
        return best
    }

    /** L3：离线包兜底；只取离线可用引擎，语种族回退，默认音色。 */
    private fun pickOfflinePackage(
        request: TtsFallbackRequest,
        pool: List<TtsEngineCapability>,
        evidence: MutableList<String>,
    ): Candidate? {
        val matched = pool.filter { it.offlineCapable }.mapNotNull { engine ->
            val match = matchLanguage(engine, request.requestedLanguage) ?: return@mapNotNull null
            Candidate(engine, engine.voices.first(), match, requestedVoiceKept = false)
        }
        val best = rank(matched).firstOrNull() ?: run {
            evidence += "L3 离线包：无离线可用且支持族回退语种的引擎，本级跳过"; return null
        }
        evidence += "L3 离线包：选中离线引擎 ${best.engine.engineId} 音色 ${best.voice.voiceId}"
        return best
    }

    /** 决胜：保留请求音色 → 质量档降序 → 引擎 id 字典序 → 音色 id 字典序（稳定决胜）。 */
    private fun rank(candidates: List<Candidate>): List<Candidate> =
        candidates.sortedWith(
            compareByDescending<Candidate> { it.requestedVoiceKept }
                .thenByDescending { it.engine.quality.rank }
                .thenBy { it.engine.engineId }
                .thenBy { it.voice.voiceId },
        )

    /** 组装结论；补偿 = 偏好钳位值 + 级别偏移，再钳回声明范围。 */
    private fun buildResolved(
        request: TtsFallbackRequest,
        candidate: Candidate,
        level: FallbackLevel,
        preference: TtsPreference,
        preferenceClamped: Boolean,
        relaxedOffline: Boolean,
        evidence: MutableList<String>,
    ): TtsFallbackOutcome {
        val languageReplaced = candidate.match.language != request.requestedLanguage
        val voiceReplaced = candidate.voice.voiceId != request.requestedVoiceId
        val pitch = (preference.pitch + level.pitchBias).coerceIn(PREFERENCE_MIN, PREFERENCE_MAX)
        val speed = (preference.speed + level.speedBias).coerceIn(PREFERENCE_MIN, PREFERENCE_MAX)
        val promptUser = level != FallbackLevel.PREFERRED ||
            languageReplaced || voiceReplaced || preferenceClamped || relaxedOffline
        val trace = evidence.toList()
        val base = Triple(candidate.engine.engineId, candidate.voice.voiceId, candidate.match.language)

        return if (level == FallbackLevel.PREFERRED && !languageReplaced && !voiceReplaced) {
            TtsFallbackOutcome.Normal(
                engineId = base.first, voiceId = base.second, level = level,
                requestedLanguage = request.requestedLanguage, resolvedLanguage = base.third,
                languageReplaced = false, voiceReplaced = false,
                pitchCompensation = pitch, speedCompensation = speed,
                promptUser = promptUser, preferenceClamped = preferenceClamped, trace = trace,
            )
        } else {
            TtsFallbackOutcome.Degraded(
                engineId = base.first, voiceId = base.second, level = level,
                requestedLanguage = request.requestedLanguage, resolvedLanguage = base.third,
                languageReplaced = languageReplaced, voiceReplaced = voiceReplaced,
                pitchCompensation = pitch, speedCompensation = speed,
                promptUser = promptUser, preferenceClamped = preferenceClamped, trace = trace,
            )
        }
    }
}

/** 网络状态封闭枚举：在线 / 离线 / 未知；未知按从严口径先取离线池。 */
enum class NetworkState {
    Online, Offline, Unknown,
}

/** 引擎质量档封闭枚举：决胜按 [rank] 降序；档序规格未给，兜底三档待 B 段对齐。 */
enum class VoiceQuality(val rank: Int) {
    LOW(0), STANDARD(1), HIGH(2),
}

/**
 * 降级级数封闭四档；[pitchBias] / [speedBias] 为该级在用户偏好之上叠加的补偿偏移。
 * 偏移规格未给：默认 / 离线包音色音域自然度通常弱于优选，略降音高语速换取可辨度；
 * 兜底经验档（-2 / -3 / -5），待 B 段对齐规格曲线表，禁散落他处自拟。
 */
enum class FallbackLevel(
    val pitchBias: Int,
    val speedBias: Int,
) {
    /** 首选：请求引擎 + 请求音色 + 原语种，补偿沿用偏好，零偏移。 */
    PREFERRED(0, 0),

    /** 同族其他引擎：换引擎不换语族，补偿沿用偏好，零偏移。 */
    SAME_ENGINE_FAMILY(1, 0),

    /** 系统默认：默认音色音域适配，音高 -2、语速 -3 兜底。 */
    SYSTEM_DEFAULT(-2, -3),

    /** 离线包：低配音色优先保可辨，音高 -2、语速 -5 兜底。 */
    OFFLINE_PACKAGE(-2, -5),
}

/** 单个音色能力描述（不可变）。[voiceId] 请求音色按此匹配；[languages] 空集合随引擎判不可用。 */
data class TtsVoice(
    val voiceId: String,
    val label: String,
    val languages: Set<String>,
)

/**
 * 引擎能力表条目（不可变）。
 * [languages] 空集合视为不可用；[voices] 空列表视为不可用；[systemDefault] L2 级标记优先。
 */
data class TtsEngineCapability(
    val engineId: String,
    val languages: Set<String>,
    val voices: List<TtsVoice>,
    val offlineCapable: Boolean,
    val quality: VoiceQuality,
    val systemDefault: Boolean = false,
)

/** 用户音高 / 语速偏好（不可变）；取值 [-100, 100]，越界由裁决件钳位并留痕。 */
data class TtsPreference(val pitch: Int, val speed: Int)

/**
 * 降级裁决请求（不可变；网络探测结果由调用方注入，本件不读时钟 / 网络）。
 * [requestedVoiceId] / [requestedEngineId] 空串表示未指定；[engines] 空表落数据不足。
 */
data class TtsFallbackRequest(
    val requestedLanguage: String,
    val requestedVoiceId: String,
    val requestedEngineId: String,
    val engines: List<TtsEngineCapability>,
    val network: NetworkState,
    val preference: TtsPreference,
)

/**
 * 裁决封闭结论五态：正常 / 已降级 / 不可朗读 / 数据不足 / 不可受理，互斥禁 `null`。
 * 选中引擎、音色、补偿只在 [Normal] / [Degraded] 内给出；其余态带原因与证据链留痕。
 */
sealed class TtsFallbackOutcome {

    /** 逐级裁决证据链：每级命中或跳过的可用性记录，交验收回溯。 */
    abstract val trace: List<String>

    /** 正常裁决：首选引擎 + 首选音色 + 原语种，未发生替换。 */
    data class Normal(
        val engineId: String,
        val voiceId: String,
        val level: FallbackLevel,
        val requestedLanguage: String,
        val resolvedLanguage: String,
        val languageReplaced: Boolean,
        val voiceReplaced: Boolean,
        val pitchCompensation: Int,
        val speedCompensation: Int,
        val promptUser: Boolean,
        val preferenceClamped: Boolean,
        override val trace: List<String>,
    ) : TtsFallbackOutcome()

    /** 已降级：走过至少一条降级链；[level] 为实际落点级数，替换与提示标记齐备。 */
    data class Degraded(
        val engineId: String,
        val voiceId: String,
        val level: FallbackLevel,
        val requestedLanguage: String,
        val resolvedLanguage: String,
        val languageReplaced: Boolean,
        val voiceReplaced: Boolean,
        val pitchCompensation: Int,
        val speedCompensation: Int,
        val promptUser: Boolean,
        val preferenceClamped: Boolean,
        override val trace: List<String>,
    ) : TtsFallbackOutcome()

    /** 不可朗读：四级候选均无可用引擎；[reason] 带处置方向，trace 留各级证据。 */
    data class Unreadable(
        val reason: String,
        override val trace: List<String>,
    ) : TtsFallbackOutcome()

    /** 数据不足：能力表为空；须上层回传有效能力表。 */
    data class DataInsufficient(val reason: String) : TtsFallbackOutcome() {
        override val trace: List<String> = emptyList()
    }

    /** 不可受理：请求语种空串等非法维度；不钳位照算，交上层修正入参。 */
    data class NotAdmissible(val reason: String) : TtsFallbackOutcome() {
        override val trace: List<String> = emptyList()
    }
}
