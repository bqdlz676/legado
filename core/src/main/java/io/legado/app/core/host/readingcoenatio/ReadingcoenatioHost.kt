package io.legado.app.core.host.readingcoenatio

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的共读快照
 * @param mark 判定标记；FAILED 预留，纯 Int 输入路径不会发出
 * @param reason 拦截原因；正常通过为 null
 */
data class CoenatioResult(
    val state: CoenatioState,
    val mark: CoenatioMark,
    val reason: String?,
)

/**
 * 共读厅状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - readers 钳到 [2, 24]，beatInterval 钳到 [1, 30]，越界计 clamped；
 * - smoothness = min(1, readers/24*0.35 + beatInterval/30*0.65)，再钳到 [0,1]；
 * - beatInterval < 3 判定抢读，计 jostling；同 readers+beat 重复提交计 idempotent；
 * - Reset 回到未设席数初始态，累计统计不清零。
 */
class ReadingcoenatioHost {

    private companion object {
        const val READERS_MIN = 2
        const val READERS_MAX = 24
        const val BEAT_MIN = 1
        const val BEAT_MAX = 30
        const val JOSTLE_LIMIT = 3
    }

    private var readers: Int? = null
    private var beat: Int? = null
    private var everClamped = false
    private var everJostling = false
    private var failedReason: String? = null
    private val recorder = ReadingcoenatioStatsRecorder()

    /** 投递一个共读事件，返回迁移回执。 */
    fun accept(event: CoenatioEvent): CoenatioResult {
        recorder.recordEvent()
        return when (event) {
            is CoenatioEvent.SetReaders -> onSetReaders(event.n)
            is CoenatioEvent.SetBeat -> onSetBeat(event.k)
            is CoenatioEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReadingcoenatioStats = recorder.snapshot()

    /** 当前共读只读快照。 */
    fun state(): CoenatioState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): CoenatioStage = refreshStage()

    private fun onSetReaders(raw: Int): CoenatioResult {
        val clampedValue = raw.coerceIn(READERS_MIN, READERS_MAX)
        val wasClamped = raw < READERS_MIN || raw > READERS_MAX
        val repeat = readers != null && beat != null && readers == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        readers = clampedValue
        // 抢读归属节拍维度：席数事件只回读快照标记，不重复累计抢读计数，避免同态双计。
        val jostling = effectiveBeat() < JOSTLE_LIMIT
        if (jostling) {
            everJostling = true
        }
        return publish(mark(repeat, jostling, wasClamped), null)
    }

    private fun onSetBeat(raw: Int): CoenatioResult {
        val clampedValue = raw.coerceIn(BEAT_MIN, BEAT_MAX)
        val wasClamped = raw < BEAT_MIN || raw > BEAT_MAX
        val repeat = beat != null && readers != null && beat == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        beat = clampedValue
        val jostling = clampedValue < JOSTLE_LIMIT
        if (jostling) {
            recorder.recordJostling()
            everJostling = true
        }
        return publish(mark(repeat, jostling, wasClamped), null)
    }

    private fun onReset(): CoenatioResult {
        readers = null
        beat = null
        everClamped = false
        everJostling = false
        failedReason = null
        return publish(CoenatioMark.OK, null)
    }

    private fun effectiveBeat(): Int = beat ?: BEAT_MIN

    private fun buildState(): CoenatioState {
        val r = readers ?: READERS_MIN
        val b = effectiveBeat()
        return CoenatioState(CoenatioSpec(r, b), smoothness(r, b), b < JOSTLE_LIMIT)
    }

    private fun smoothness(r: Int, b: Int): Float {
        val raw = r / 24f * 0.35f + b / 30f * 0.65f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): CoenatioStage = when {
        failedReason != null -> CoenatioStage.Failed
        readers == null -> CoenatioStage.Empty
        everClamped || everJostling -> CoenatioStage.Degraded
        else -> CoenatioStage.Ready
    }

    private fun mark(idempotent: Boolean, jostling: Boolean, clamped: Boolean): CoenatioMark = when {
        idempotent -> CoenatioMark.IDEMPOTENT
        jostling -> CoenatioMark.JOSTLING
        clamped -> CoenatioMark.CLAMPED
        else -> CoenatioMark.OK
    }

    private fun publish(mark: CoenatioMark, reason: String?): CoenatioResult =
        CoenatioResult(buildState(), mark, reason)
}
