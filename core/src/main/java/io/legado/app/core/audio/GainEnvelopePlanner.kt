package io.legado.app.core.audio

/**
 * 增益包络与朗读闪避（ducking）裁决内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：[SfxPriorityPolicy] 只裁决「谁先响、谁打断谁、谁排队谁丢弃」，不算
 * 「朗读 / 音效响起时背景轨压到多少 dB、多快压下去、读完多久回到原值」。本件补齐
 * 后半段：吃一条带毫秒时间戳的事件流，按事件顺序推出各声轨增益曲线关键点（时间 +
 * dB + 段类型）、是否交叉淡变、被抢占中断的轨道与原因、sealed 结论与总时长。
 *
 * 〔分工划界〕纯计算层：不发声、不读音频设备、不读系统时钟（时间戳全为入参）、不读
 * 网络 / 文件、不碰播放器实现、不引 UI 类型；同输入两次结果逐字段一致。优先级 /
 * 打断 / 排队的名次裁决归 [SfxPriorityPolicy]，实际播放与设备接入归后置接线层。
 *
 * 〔规格回源〕闪避幅度与时间窗见 `docs/落文-规格切片/切片-22-推演BGM.md:27`「配乐在
 * 那个瞬间自动降音量到 30%」、`:77`「ducking：音效帧 BGM 音量 ≤0.3，音效结束恢复到
 * 原设定（0.3 倍时间窗 ≤500ms，恢复 ≤800ms）」；0.3 振幅折算 dB = 20·log10(0.3) ≈
 * -10.46dB。轨首淡入时长规格未给，`DEFAULT_FADE_IN_MS` 兜底待 B 段对齐。页面切换
 * 规格只写翻页音效（切片-23:16），未写翻页压低背景，本件遇页面切换不改增益档位。
 *
 * 〔边界口径〕空事件 → [EnvelopeVerdict.InsufficientEvents]；时间戳回退 / 初始增益
 * 越界 / 参数非有限值 → [EnvelopeVerdict.Rejected]；参数为 0 表示瞬时切档；目标 dB
 * 越界夹到边界并留痕；淡变单调不许锯齿；关键点时间不回退；禁 null、禁抛异常、禁空白态。
 */
object GainEnvelopePlanner {

    /** 增益地板（dB）；规格未给地板，按纯静音经验值兜底。 */
    const val GAIN_FLOOR_DB: Float = -60f

    /** 增益天花板（dB）；0dB 为原设定满档。 */
    const val GAIN_CEIL_DB: Float = 0f

    /** 兜底闪避目标 dB：振幅 0.3 折算 20·log10(0.3) ≈ -10.46dB（切片-22:27/:77）。 */
    const val DEFAULT_DUCK_TARGET_DB: Float = -10.46f

    /** 兜底压下去时间窗（ms）：切片-22:77「0.3 倍时间窗 ≤500ms」。 */
    const val DEFAULT_DUCK_DOWN_MS: Long = 500L

    /** 兜底恢复时长（ms）：切片-22:77「恢复 ≤800ms」。 */
    const val DEFAULT_RECOVERY_MS: Long = 800L

    /** 兜底轨首淡入时长（ms）：规格未给音频淡入档，短档兜底，待 B 段对齐。 */
    const val DEFAULT_FADE_IN_MS: Long = 150L

    /** 受增益管控的声轨：背景轨被闪避压低，朗读轨 / 音效轨轨首淡入、结束淡出到地板。 */
    enum class Track(val displayName: String) {
        BACKGROUND("背景轨"),
        SPEECH("朗读轨"),
        SFX("音效轨");
    }

    /** 事件类型；顺序由调用方给定，内核不重排，同刻事件按入参先后处理。 */
    enum class Type(val displayName: String) {
        SPEECH_START("朗读开始"),
        SPEECH_END("朗读结束"),
        SFX_START("音效开始"),
        SFX_END("音效结束"),
        PAGE_SWITCH("页面切换"),
        GO_BACKGROUND("应用退到后台"),
    }

    /** 一条待裁决事件；[label] 为留痕 / 回源标识，可空串。 */
    data class AudioEvent(
        val type: Type,
        /** 毫秒时间戳；全序列必须非递减，回退即 [EnvelopeVerdict.Rejected]。 */
        val timestampMs: Long,
        val label: String = "",
    )

    /** 闪避参数；任一项缺省（null）走兜底默认值；时长为 0 表示瞬时切档。 */
    data class DuckingParams(
        val duckTargetDb: Float? = null,
        val fadeInMs: Long? = null,
        val fadeOutMs: Long? = null,
        val recoveryMs: Long? = null,
    )

    /** 关键点段类型：平台 / 淡入（升起）/ 淡出（压下）/ 恢复（由闪避值回原值）。 */
    enum class Segment { PLATEAU, FADE_IN, FADE_OUT, RECOVERY }

    /** 一条增益曲线关键点；段类型描述从该时刻到下一关键点之间的走向。 */
    data class Keyframe(
        val timestampMs: Long,
        val gainDb: Float,
        val segment: Segment,
    )

    /** 被抢占中断的轨道留痕；[reason] 说明抢占来源，名次裁决不在本件。 */
    data class InterruptedItem(val track: Track, val label: String, val reason: String)

    /** 未改变增益档位的事件留痕；[reason] 说明为何忽略。 */
    data class IgnoredEvent(val timestampMs: Long, val type: Type, val reason: String)

    /** 裁决结论封闭族：正常 / 事件不足 / 不可受理；各边界态各带原因，禁 null 兜底。 */
    sealed interface EnvelopeVerdict {

        /** 正常出包络：各轨曲线、交叉淡变标记、中断留痕、总时长、夹取留痕、忽略事件。 */
        data class Normal(
            val curves: Map<Track, List<Keyframe>>,
            val hasCrossfade: Boolean,
            val interrupted: List<InterruptedItem>,
            val totalDurationMs: Long,
            val notes: List<String>,
            val ignored: List<IgnoredEvent>,
        ) : EnvelopeVerdict

        /** 事件不足：事件序列为空，构不成包络。 */
        data class InsufficientEvents(val reason: String) : EnvelopeVerdict

        /** 不可受理：时间戳回退 / 初始增益越界 / 参数非有限值等，原样拒绝不兜底。 */
        data class Rejected(val reason: String) : EnvelopeVerdict
    }

    /** 单轨运行态：当前增益、是否在播、进行中的斜坡（供中途续坡不跳变）。 */
    private class TrackState(
        val nominalDb: Float,
        var gainDb: Float,
        var active: Boolean = false,
        var ramping: Boolean = false,
        var rampFrom: Float = gainDb,
        var rampTo: Float = gainDb,
        var rampStartMs: Long = 0L,
        var rampEndMs: Long = 0L,
        var duckMarked: Boolean = false,
    ) {
        /** 取时刻 t 的插值增益；未在斜坡上直接取当前增益。 */
        fun gainAt(t: Long): Float {
            if (!ramping || rampEndMs <= rampStartMs) return gainDb
            val span = (rampEndMs - rampStartMs).toFloat()
            val p = ((t - rampStartMs).toFloat() / span).coerceIn(0f, 1f)
            return rampFrom + (rampTo - rampFrom) * p
        }
    }

    /** 交叉淡变记录：一条斜坡的时间区间与升降方向。 */
    private data class FadeRecord(val track: Track, val startMs: Long, val endMs: Long, val rising: Boolean)

    /**
     * 按事件流裁决各轨增益包络。纯函数：不读时钟、不读设备、不抛异常。
     * 校验顺序固定：空事件 → 初始增益越界 → 参数非有限 → 时间戳回退 → 逐事件推进，
     * 顺序写死是为了同输入两次走同一分支，保证确定性。
     */
    fun plan(
        events: List<AudioEvent>,
        initialGains: Map<Track, Float> = emptyMap(),
        params: DuckingParams = DuckingParams(),
    ): EnvelopeVerdict {
        if (events.isEmpty()) {
            return EnvelopeVerdict.InsufficientEvents("事件序列为空：构不成增益包络")
        }

        val state = mutableMapOf<Track, TrackState>()
        for (track in Track.entries) {
            val init = initialGains[track] ?: GAIN_CEIL_DB
            if (!init.isFinite() || init < GAIN_FLOOR_DB || init > GAIN_CEIL_DB) {
                return EnvelopeVerdict.Rejected(
                    "初始增益越界：${track.displayName} = $init dB（须落在 [$GAIN_FLOOR_DB, $GAIN_CEIL_DB] 闭区间且为有限值）",
                )
            }
            state[track] = TrackState(nominalDb = init, gainDb = init)
        }

        val duckTarget = clampDb(params.duckTargetDb ?: DEFAULT_DUCK_TARGET_DB)
        val fadeInMs = params.fadeInMs ?: DEFAULT_FADE_IN_MS
        val fadeOutMs = params.fadeOutMs ?: DEFAULT_DUCK_DOWN_MS
        val recoveryMs = params.recoveryMs ?: DEFAULT_RECOVERY_MS
        val notes = mutableListOf<String>()

        if (!duckTarget.isFinite()) {
            return EnvelopeVerdict.Rejected("闪避目标 dB 非有限值：${params.duckTargetDb}")
        }
        for ((name, dur) in listOf("淡入" to fadeInMs, "淡出" to fadeOutMs, "恢复" to recoveryMs)) {
            if (dur < 0L) return EnvelopeVerdict.Rejected("${name}时长为负：${dur}ms")
        }
        val rawTarget = params.duckTargetDb
        if (rawTarget != null && (rawTarget < GAIN_FLOOR_DB || rawTarget > GAIN_CEIL_DB)) {
            notes.add("闪避目标 dB $rawTarget 越界，已夹到 $duckTarget dB")
        }

        var prevTs = Long.MIN_VALUE
        for (ev in events) {
            if (ev.timestampMs < prevTs) {
                return EnvelopeVerdict.Rejected(
                    "时间戳回退：${ev.timestampMs}ms 早于前一事件 ${prevTs}ms（事件：${ev.type.displayName}）",
                )
            }
            prevTs = ev.timestampMs
        }

        val curves = mutableMapOf<Track, MutableList<Keyframe>>()
        Track.entries.forEach { curves[it] = mutableListOf() }
        val fades = mutableListOf<FadeRecord>()
        val interrupted = mutableListOf<InterruptedItem>()
        val ignored = mutableListOf<IgnoredEvent>()
        var duckDepth = 0
        var muted = false

        for (ev in events) {
            when (ev.type) {
                Type.SPEECH_START -> handleSpeechStart(ev, state, curves, fades, interrupted, ignored, duckTarget, fadeInMs, fadeOutMs, muted).also { duckDepth += it }
                Type.SPEECH_END -> handleSpeechEnd(ev, state, curves, fades, ignored, fadeOutMs, recoveryMs, duckDepth).also { duckDepth = it }
                Type.SFX_START -> handleSfxStart(ev, state, curves, fades, interrupted, ignored, duckTarget, fadeInMs, fadeOutMs, muted).also { duckDepth += it }
                Type.SFX_END -> handleSfxEnd(ev, state, curves, fades, ignored, fadeOutMs, recoveryMs, duckDepth).also { duckDepth = it }
                Type.PAGE_SWITCH -> ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "页面切换只留锚点，不改增益档位"))
                Type.GO_BACKGROUND -> {
                    muted = true
                    Track.entries.forEach { track ->
                        val st = state.getValue(track)
                        if (st.active) {
                            interrupted.add(InterruptedItem(track, ev.label, "应用退到后台，轨道立即静音到地板"))
                        }
                        muteInstant(track, ev.timestampMs, st, curves)
                    }
                }
            }
        }

        // 总时长取最后一条事件时刻；斜坡端点超出末事件时刻部分不延展总时长。
        val totalDuration = events.last().timestampMs
        return EnvelopeVerdict.Normal(
            curves = curves.mapValues { it.value.toList() },
            hasCrossfade = detectCrossfade(fades),
            interrupted = interrupted.toList(),
            totalDurationMs = totalDuration,
            notes = notes.toList(),
            ignored = ignored.toList(),
        )
    }

    /** 夹取 dB 到 [-60, 0] 闭区间；非有限值原样返回交上层拒绝分支。 */
    private fun clampDb(db: Float): Float =
        if (!db.isFinite()) db else db.coerceIn(GAIN_FLOOR_DB, GAIN_CEIL_DB)

    /** 朗读开始：朗读轨淡入；背景轨闪避压下。返回本次新增的闪避源计数。 */
    private fun handleSpeechStart(
        ev: AudioEvent,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
        interrupted: MutableList<InterruptedItem>,
        ignored: MutableList<IgnoredEvent>,
        duckTarget: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
        muted: Boolean,
    ): Int {
        val speech = state.getValue(Track.SPEECH)
        if (muted) {
            ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "已在后台静音态，朗读开始不恢复增益"))
            return 0
        }
        if (speech.active) {
            ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "朗读已在播，重复开始不重复出关键点"))
            return 1
        }
        speech.active = true
        ramp(Track.SPEECH, ev.timestampMs, speech.nominalDb, fadeInMs, Segment.FADE_IN, state, curves, fades, forceFrom = GAIN_FLOOR_DB)
        duckBackground(ev.timestampMs, duckTarget, fadeOutMs, state, curves, fades)
        return 1
    }

    /** 朗读结束：朗读轨淡出到地板；背景轨在闪避源清零后恢复。返回更新后的闪避源计数。 */
    private fun handleSpeechEnd(
        ev: AudioEvent,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
        ignored: MutableList<IgnoredEvent>,
        fadeOutMs: Long,
        recoveryMs: Long,
        duckDepth: Int,
    ): Int {
        val speech = state.getValue(Track.SPEECH)
        if (!speech.active) {
            ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "无在播朗读，结束事件不改档位"))
            return duckDepth
        }
        speech.active = false
        ramp(Track.SPEECH, ev.timestampMs, GAIN_FLOOR_DB, fadeOutMs, Segment.FADE_OUT, state, curves, fades)
        val remaining = duckDepth - 1
        if (remaining == 0) recoverBackground(ev.timestampMs, recoveryMs, state, curves, fades)
        return remaining
    }

    /** 音效开始：音效轨淡入；背景轨闪避压下；朗读在播时音效让位留痕。返回新增闪避源计数。 */
    private fun handleSfxStart(
        ev: AudioEvent,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
        interrupted: MutableList<InterruptedItem>,
        ignored: MutableList<IgnoredEvent>,
        duckTarget: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
        muted: Boolean,
    ): Int {
        val sfx = state.getValue(Track.SFX)
        if (muted) {
            ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "已在后台静音态，音效开始不恢复增益"))
            return 0
        }
        if (state.getValue(Track.SPEECH).active) {
            interrupted.add(InterruptedItem(Track.SFX, ev.label, "朗读切入，音效轨让位（名次裁决归 SfxPriorityPolicy）"))
        }
        if (sfx.active) {
            interrupted.add(InterruptedItem(Track.SFX, ev.label, "同轨重复触发，上一声效被新请求顶替"))
        } else {
            sfx.active = true
            ramp(Track.SFX, ev.timestampMs, sfx.nominalDb, fadeInMs, Segment.FADE_IN, state, curves, fades, forceFrom = GAIN_FLOOR_DB)
        }
        duckBackground(ev.timestampMs, duckTarget, fadeOutMs, state, curves, fades)
        return 1
    }

    /** 音效结束：音效轨淡出到地板；背景轨在闪避源清零后恢复。返回更新后的闪避源计数。 */
    private fun handleSfxEnd(
        ev: AudioEvent,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
        ignored: MutableList<IgnoredEvent>,
        fadeOutMs: Long,
        recoveryMs: Long,
        duckDepth: Int,
    ): Int {
        val sfx = state.getValue(Track.SFX)
        if (!sfx.active) {
            ignored.add(IgnoredEvent(ev.timestampMs, ev.type, "无在播音效，结束事件不改档位"))
            return duckDepth
        }
        sfx.active = false
        ramp(Track.SFX, ev.timestampMs, GAIN_FLOOR_DB, fadeOutMs, Segment.FADE_OUT, state, curves, fades)
        val remaining = duckDepth - 1
        if (remaining == 0) recoverBackground(ev.timestampMs, recoveryMs, state, curves, fades)
        return remaining
    }

    /** 背景轨压到闪避值；若已在闪避态则不重复出关键点。 */
    private fun duckBackground(
        t: Long,
        duckTarget: Float,
        fadeOutMs: Long,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
    ) {
        val bg = state.getValue(Track.BACKGROUND)
        if (bg.duckMarked || bg.gainAt(t) <= duckTarget + 1e-4f) return
        bg.duckMarked = true
        ramp(Track.BACKGROUND, t, duckTarget, fadeOutMs, Segment.FADE_OUT, state, curves, fades)
    }

    /** 背景轨由当前 dB 平滑恢复到原值；中途续坡，不跳变。 */
    private fun recoverBackground(
        t: Long,
        recoveryMs: Long,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
    ) {
        val bg = state.getValue(Track.BACKGROUND)
        bg.duckMarked = false
        if (bg.gainAt(t) >= bg.nominalDb - 1e-4f) return
        ramp(Track.BACKGROUND, t, bg.nominalDb, recoveryMs, Segment.RECOVERY, state, curves, fades)
    }

    /**
     * 瞬时静音：单关键点落到地板，不出斜坡段。未在播且原本无曲线关键点的轨道只把运行态置地板，
     * 不补写静音关键点（状态地板 ≠ 曲线关键点）；在播或已有曲线的轨道落一条地板关键点留痕。
     */
    private fun muteInstant(
        track: Track,
        t: Long,
        st: TrackState,
        curves: MutableMap<Track, MutableList<Keyframe>>,
    ) {
        val hadKeyframe = curves.getValue(track).isNotEmpty()
        val wasActive = st.active
        st.active = false
        st.ramping = false
        st.duckMarked = false
        st.gainDb = GAIN_FLOOR_DB
        if (wasActive || hadKeyframe) {
            append(curves.getValue(track), t, GAIN_FLOOR_DB, Segment.PLATEAU)
        }
    }

    /**
     * 推一条斜坡：从 t 时刻当前 dB 续到目标 dB；时长 0 为瞬时切档。
     * 同刻关键点合并覆盖；方向由当前 dB 与目标 dB 的实际大小决定。
     */
    private fun ramp(
        track: Track,
        t: Long,
        target: Float,
        durationMs: Long,
        intended: Segment,
        state: Map<Track, TrackState>,
        curves: MutableMap<Track, MutableList<Keyframe>>,
        fades: MutableList<FadeRecord>,
        forceFrom: Float? = null,
    ) {
        val st = state.getValue(track)
        val from = (forceFrom ?: st.gainAt(t)).coerceIn(GAIN_FLOOR_DB, GAIN_CEIL_DB)
        val to = clampDb(target)
        val seg = when {
            to > from -> if (intended == Segment.RECOVERY) Segment.RECOVERY else Segment.FADE_IN
            to < from -> Segment.FADE_OUT
            else -> Segment.PLATEAU
        }
        val list = curves.getValue(track)
        if (durationMs <= 0L) {
            st.gainDb = to
            st.ramping = false
            append(list, t, to, Segment.PLATEAU)
            return
        }
        append(list, t, from, seg)
        val end = t + durationMs
        append(list, end, to, Segment.PLATEAU)
        st.ramping = true
        st.rampFrom = from
        st.rampTo = to
        st.rampStartMs = t
        st.rampEndMs = end
        st.gainDb = to
        fades.add(FadeRecord(track, t, end, rising = to > from))
    }

    /** 追加关键点；同一时刻已有上一关键点则覆盖其增益与段类型，不重复落点。 */
    private fun append(list: MutableList<Keyframe>, t: Long, gainDb: Float, segment: Segment) {
        val last = list.lastOrNull()
        if (last != null && last.timestampMs == t) {
            list[list.size - 1] = last.copy(gainDb = gainDb, segment = segment)
        } else {
            list.add(Keyframe(timestampMs = t, gainDb = gainDb, segment = segment))
        }
    }

    /** 交叉淡变判定：两条不同轨道的斜坡时间区间相交且升降方向相反。 */
    private fun detectCrossfade(fades: List<FadeRecord>): Boolean {
        for (i in fades.indices) {
            for (j in i + 1..<fades.size) {
                val a = fades[i]
                val b = fades[j]
                if (a.track == b.track) continue
                if (a.startMs < b.endMs && b.startMs < a.endMs && a.rising != b.rising) return true
            }
        }
        return false
    }
}
