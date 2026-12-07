package io.legado.app.core.host.ttssplit

import io.legado.app.core.host.ttssplit.ChunkMark
import io.legado.app.core.host.ttssplit.SplitChunk
import io.legado.app.core.host.ttssplit.SplitEvent
import io.legado.app.core.host.ttssplit.SplitStage
import io.legado.app.core.host.ttssplit.SplitState

/**
 * 朗读分句状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 先按句末标点切段；超长句按逗号 / 顿号二次切；二次切后仍超长则按字符上限硬截。
 */
class TtssplitHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: SplitState = SplitState(
        chunks = emptyList(),
        maxChars = 0,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SplitStage = SplitStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChunkMark = ChunkMark.EMPTY
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtssplitStats = TtssplitStats.Empty
        private set

    /** 句末标点：切第一遍的边界。 */
    private val sentenceEnd = charArrayOf('。', '！', '？', '!', '；', ';')

    /** 从句标点：超长句第二遍的边界。 */
    private val clauseEnd = charArrayOf('，', '、', ',')

    /** 事件入口。 */
    fun dispatch(event: SplitEvent): SplitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SplitEvent.LoadContext -> onLoadContext(event.maxChars)
            is SplitEvent.Split -> onSplit(event.text, event.nowMs)
            SplitEvent.Reset -> onReset()
        }
    }

    private fun onLoadContext(maxChars: Int): SplitState {
        if (maxChars <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ChunkMark.EMPTY
            lastHint = "invalid-limit"
            stage = SplitStage.Failed
            reason = "max chars must be positive"
            return state
        }
        state = state.copy(maxChars = maxChars, loaded = true)
        reason = null
        lastMark = ChunkMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onSplit(text: String, nowMs: Long): SplitState {
        if (!state.loaded) {
            lastMark = ChunkMark.EMPTY
            lastHint = "no-context"
            reason = "split before context loaded"
            state = state.copy(lastEventMs = nowMs)
            return state
        }
        if (text.isEmpty()) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            state = state.copy(chunks = emptyList(), lastEventMs = nowMs)
            lastMark = ChunkMark.EMPTY
            lastHint = "empty-text"
            stage = SplitStage.Empty
            reason = "text is empty"
            return state
        }
        val chunks = mutableListOf<SplitChunk>()
        var splitLong = 0
        var hardCut = 0
        var segStart = 0
        for (i in text.indices) {
            if (text[i] in sentenceEnd) {
                emitSegment(text, segStart, i + 1, chunks) { kind, cuts ->
                    splitLong += kind
                    hardCut += cuts
                }
                segStart = i + 1
            }
        }
        if (segStart < text.length) {
            emitSegment(text, segStart, text.length, chunks) { kind, cuts ->
                splitLong += kind
                hardCut += cuts
            }
        }
        val degraded = splitLong > 0 || hardCut > 0
        stats = stats.copy(
            splitLongCount = stats.splitLongCount + splitLong,
            hardCutCount = stats.hardCutCount + hardCut,
        )
        if (chunks.isNotEmpty()) {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
        }
        state = state.copy(chunks = chunks, lastEventMs = nowMs)
        reason = null
        lastMark = if (degraded) ChunkMark.LONG_SPLIT else ChunkMark.PLAIN
        lastHint = if (degraded) "split-degraded" else null
        refreshStage(degraded)
        return state
    }

    /** 切一个句段；超长则进入从句二次切分。 */
    private fun emitSegment(
        text: String,
        lo: Int,
        hi: Int,
        chunks: MutableList<SplitChunk>,
        tally: (splitLong: Int, hardCut: Int) -> Unit,
    ) {
        if (hi <= lo) return
        val limit = state.maxChars
        if (hi - lo <= limit) {
            chunks.add(SplitChunk(text.substring(lo, hi), lo, hi, ChunkMark.PLAIN))
            return
        }
        val pieces = mutableListOf<IntRange>()
        var runStart = lo
        for (k in lo until hi) {
            if (text[k] in clauseEnd) {
                pieces.add(runStart..k)
                runStart = k + 1
            }
        }
        if (runStart < hi) {
            pieces.add(runStart until hi)
        }
        var splitLong = 0
        var hardCut = 0
        for (piece in pieces) {
            val pLo = piece.first
            val pHi = piece.last + 1
            if (pHi - pLo <= limit) {
                chunks.add(SplitChunk(text.substring(pLo, pHi), pLo, pHi, ChunkMark.LONG_SPLIT))
                splitLong += 1
            } else {
                hardCut += hardCutPiece(text, pLo, pHi, chunks)
            }
        }
        tally(splitLong, hardCut)
    }

    /** 仍超长的从句按上限硬截；返回硬截次数。 */
    private fun hardCutPiece(
        text: String,
        pLo: Int,
        pHi: Int,
        chunks: MutableList<SplitChunk>,
    ): Int {
        val limit = state.maxChars
        var cursor = pLo
        var cuts = 0
        while (pHi - cursor > limit) {
            val end = cursor + limit
            chunks.add(SplitChunk(text.substring(cursor, end), cursor, end, ChunkMark.HARD_CUT))
            cursor = end
            cuts += 1
        }
        chunks.add(SplitChunk(text.substring(cursor, pHi), cursor, pHi, ChunkMark.HARD_CUT))
        return cuts
    }

    private fun onReset(): SplitState {
        state = SplitState(emptyList(), maxChars = 0, loaded = false, lastEventMs = 0L)
        stage = SplitStage.Empty
        reason = null
        lastMark = ChunkMark.EMPTY
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(degraded: Boolean = false) {
        if (stage == SplitStage.Failed) return
        stage = when {
            !state.loaded -> SplitStage.Empty
            state.chunks.isEmpty() -> SplitStage.Empty
            degraded -> SplitStage.Degraded
            else -> SplitStage.Ready
        }
    }
}
