package io.legado.app.core.host.sourcesort

/**
 * 书源加权排序宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 排序口径：
 * - 三因子各折算为 0..100 整数分，按权重加权得总分，总分降序。
 * - 等值依次按可用性分降序、耗时升序、标识码点升序兜底，保证稳定可复现。
 * - 耗时负数记缺失，排末尾；可用性越界钳到 [0,100]；标识空白剔除计 invalid。
 * - Failed 为终端语义：除 DataMissing / Reset 外事件驳回不动。
 */
class SourcesortHost {

    private val recorder = SourcesortStatsRecorder()

    private var weights: SortWeights = SortWeights.Default
    private var sources: List<SortableSource> = emptyList()
    private var state: SortHostState = SortHostState.Empty(emptyList(), 0, 0, 0)
    private var mark: SortMark = SortMark.OK

    /** 投递一个排序事件，返回迁移回执。 */
    fun accept(event: SortEvent): SortResult {
        recorder.recordEvent()
        return when (event) {
            is SortEvent.DataReady -> onDataReady(event.sources)
            is SortEvent.DataMissing -> onDataMissing(event.reason)
            is SortEvent.SetWeights -> onSetWeights(event.weights)
            is SortEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SourcesortStats = recorder.snapshot()

    private fun onDataReady(sources: List<SortableSource>): SortResult {
        failedGuard()?.let { return it }
        this.sources = sources
        rebuild()
        return result()
    }

    private fun onDataMissing(reason: String): SortResult {
        state = SortHostState.Failed(reason)
        mark = SortMark.INVALID
        return SortResult(state, mark, reason)
    }

    private fun onSetWeights(weights: SortWeights): SortResult {
        failedGuard()?.let { return it }
        this.weights = weights
        rebuild()
        return result()
    }

    private fun onReset(): SortResult {
        weights = SortWeights.Default
        sources = emptyList()
        state = SortHostState.Empty(emptyList(), 0, 0, 0)
        mark = SortMark.OK
        return SortResult(state, mark, null)
    }

    private fun failedGuard(): SortResult? {
        if (state !is SortHostState.Failed) return null
        recorder.recordRejected()
        recorder.recordInvalid()
        return SortResult(state, SortMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun result(): SortResult = SortResult(state, mark, null)

    private fun rebuild() {
        var missing = 0
        var clamped = 0
        var invalid = 0
        val ranked = ArrayList<Scored>()
        for (source in sources) {
            if (source.id.isEmpty()) {
                invalid++
                recorder.recordInvalid()
                continue
            }
            if (source.available < 0 || source.available > 100) {
                clamped++
                recorder.recordClamped()
            }
            if (source.latencyMs < 0) {
                missing++
                recorder.recordMissing()
            }
            val breakdown = score(source)
            ranked.add(Scored(source.id, source.latencyMs, breakdown))
        }
        ranked.sortWith(comparator())
        val ordered = ranked.mapIndexed { index, item ->
            RankedSource(index + 1, item.id, item.breakdown)
        }
        val next: SortHostState = when {
            ordered.isEmpty() -> SortHostState.Empty(ordered, missing, clamped, invalid)
            missing > 0 || clamped > 0 || invalid > 0 -> {
                recorder.recordDegraded()
                SortHostState.Degraded(ordered, missing, clamped, invalid)
            }
            else -> SortHostState.Ready(ordered, missing, clamped, invalid)
        }
        state = next
        mark = when {
            next is SortHostState.Failed -> SortMark.INVALID
            clamped > 0 || invalid > 0 -> SortMark.CLAMPED
            else -> SortMark.OK
        }
    }

    private fun score(source: SortableSource): FactorBreakdown {
        val avail = source.available.coerceIn(0, 100)
        val lat = latencyScore(source.latencyMs)
        val en = if (source.enabled) 100 else 0
        val denom = weights.total
        val total = if (denom <= 0) 0 else (avail * weights.availability + lat * weights.latency + en * weights.enabled) / denom
        return FactorBreakdown(avail, lat, en, total)
    }

    private fun latencyScore(latencyMs: Long): Int {
        if (latencyMs < 0) return 0
        val capped = minOf(latencyMs, 1000L)
        return 100 - (capped / 10L).toInt()
    }

    private fun comparator(): Comparator<Scored> = Comparator { a, b ->
        val byTotal = b.breakdown.total.compareTo(a.breakdown.total)
        if (byTotal != 0) return@Comparator byTotal
        val byAvail = b.breakdown.availabilityScore.compareTo(a.breakdown.availabilityScore)
        if (byAvail != 0) return@Comparator byAvail
        val latA = if (a.latencyMs < 0) Long.MAX_VALUE else a.latencyMs
        val latB = if (b.latencyMs < 0) Long.MAX_VALUE else b.latencyMs
        val byLat = latA.compareTo(latB)
        if (byLat != 0) return@Comparator byLat
        compareCodePoints(a.id, b.id)
    }

    private fun compareCodePoints(x: String, y: String): Int {
        val xp = codePoints(x)
        val yp = codePoints(y)
        val common = minOf(xp.size, yp.size)
        for (i in 0 until common) {
            if (xp[i] != yp[i]) return xp[i] - yp[i]
        }
        return xp.size - yp.size
    }

    private fun codePoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += if (Character.isSupplementaryCodePoint(cp)) 2 else 1
        }
        return out
    }

    private data class Scored(
        val id: String,
        val latencyMs: Long,
        val breakdown: FactorBreakdown,
    )
}

/**
 * 排序回执。
 *
 * @property state 迁移后的显式四态
 * @property mark 判定标记
 * @property reason 拦截原因；正常通过为 null
 */
data class SortResult(
    val state: SortHostState,
    val mark: SortMark,
    val reason: String?,
)
