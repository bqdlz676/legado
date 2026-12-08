package io.legado.app.core.host.hitspan

import io.legado.app.core.host.hitspan.HitSpan
import io.legado.app.core.host.hitspan.HitspanStats
import io.legado.app.core.host.hitspan.HitspanStatsRecorder
import io.legado.app.core.host.hitspan.SpanEvent
import io.legado.app.core.host.hitspan.SpanHostState
import io.legado.app.core.host.hitspan.SpanMark
import io.legado.app.core.host.hitspan.SpanSnapshot
import io.legado.app.core.host.hitspan.SpanStage

/** 命中条数上限：超出部分裁掉，并置截断标记。 */
private const val MAX_HITS: Int = 200

/**
 * 命中区间扫描状态机（纯 JVM，无网络、无渲染、不读系统时钟、不用正则）。
 *
 * 迁移口径（对应派单判据）：
 * - 空正文 / 空关键词落 [SpanHostState.Empty]，计 rejected；
 * - 关键词长于正文落 [SpanHostState.Failed]，计 rejected；
 * - 命中为零落 Empty；命中未超上限落 Ready；超出上限落 Degraded，仅保留前 [MAX_HITS] 条；
 * - 匹配大小写不敏感：仅折叠 ASCII 字母，非 ASCII 逐字比较；重叠位置也登记命中。
 */
class HitspanHost {

    private var snapshot: SpanSnapshot = SpanSnapshot(
        keyword = "",
        spans = emptyList(),
        totalMatches = 0,
        keptCount = 0,
        truncated = false,
        limit = MAX_HITS,
        nowMs = 0L,
    )
    private var state: SpanHostState = SpanHostState.Empty(snapshot)
    private var lastMark: SpanMark = SpanMark.OK
    private var lastReason: String = ""
    private val recorder = HitspanStatsRecorder()

    /**
     * 投递一个扫描事件，返回迁移后的状态。
     * 事件先计入累计统计再分流，匹配规则与上限钳位收口在本层，展示层只按态取命中快照。
     */
    fun dispatch(event: SpanEvent): SpanHostState {
        recorder.recordEvent()
        return when (event) {
            is SpanEvent.Scan -> onScan(event.text, event.keyword, event.nowMs)
            SpanEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): SpanHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): SpanStage = when (state) {
        is SpanHostState.Ready -> SpanStage.Ready
        is SpanHostState.Degraded -> SpanStage.Degraded
        is SpanHostState.Empty -> SpanStage.Empty
        is SpanHostState.Failed -> SpanStage.Failed
    }

    /** 最近一次事件的处置标记。 */
    fun lastMark(): SpanMark = lastMark

    /** 最近一次拦截原因码；正常通过为空串。 */
    fun lastReason(): String = lastReason

    /** 当前累计统计只读快照。 */
    fun stats(): HitspanStats = recorder.snapshot()

    private fun onScan(text: String, keyword: String, nowMs: Long): SpanHostState {
        if (text.isEmpty()) {
            return reject("emptyText", nowMs)
        }
        if (keyword.isEmpty()) {
            return reject("emptyKeyword", nowMs)
        }
        if (keyword.length > text.length) {
            recorder.recordRejected()
            snapshot = SpanSnapshot(keyword, emptyList(), 0, 0, false, MAX_HITS, nowMs)
            state = SpanHostState.Failed("keywordTooLong", snapshot)
            lastMark = SpanMark.INVALID
            lastReason = "keywordTooLong"
            return state
        }
        val all = scan(text, keyword)
        val total = all.size
        val truncated = total > MAX_HITS
        val kept = if (truncated) all.subList(0, MAX_HITS) else all
        recorder.recordScanned()
        recorder.recordMatches(total)
        recorder.recordKept(kept.size)
        if (truncated) {
            recorder.recordTruncated()
        }
        snapshot = SpanSnapshot(keyword, kept, total, kept.size, truncated, MAX_HITS, nowMs)
        state = when {
            total == 0 -> SpanHostState.Empty(snapshot)
            truncated -> SpanHostState.Degraded(snapshot)
            else -> SpanHostState.Ready(snapshot)
        }
        lastMark = SpanMark.OK
        lastReason = ""
        return state
    }

    private fun reject(reason: String, nowMs: Long): SpanHostState {
        recorder.recordRejected()
        snapshot = SpanSnapshot("", emptyList(), 0, 0, false, MAX_HITS, nowMs)
        state = SpanHostState.Empty(snapshot)
        lastMark = SpanMark.INVALID
        lastReason = reason
        return state
    }

    private fun onReset(): SpanHostState {
        snapshot = SpanSnapshot("", emptyList(), 0, 0, false, MAX_HITS, 0L)
        state = SpanHostState.Empty(snapshot)
        lastMark = SpanMark.OK
        lastReason = ""
        return state
    }

    /** 朴素逐字符扫描：位置每次前进一步，重叠命中同样登记；不使用正则。 */
    private fun scan(text: String, keyword: String): List<HitSpan> {
        val n = text.length
        val m = keyword.length
        val out = ArrayList<HitSpan>()
        var i = 0
        while (i <= n - m) {
            var j = 0
            while (j < m && foldEqual(text[i + j], keyword[j])) {
                j++
            }
            if (j == m) {
                out.add(HitSpan(i, i + m))
            }
            i++
        }
        return out
    }

    /** ASCII 字母折叠比较：A-Z 归并到 a-z；其余字符按原码相等比较。 */
    private fun foldEqual(a: Char, b: Char): Boolean = fold(a) == fold(b)

    private fun fold(ch: Char): Char =
        if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch
}
