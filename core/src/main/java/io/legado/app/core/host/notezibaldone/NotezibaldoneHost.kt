package io.legado.app.core.host.notezibaldone

/**
 * 杂记本归档状态机（纯 JVM，可单测；不读系统钟）。
 * 计分：关键字在正文大小写不敏感包含匹配，同关键字只计一次；平分按最近使用时刻，
 * 均未使用按源序；全零命中退化兜底（Degraded）；正文空白判 Failed；无源落 Empty。
 */
class NotezibaldoneHost {

    private var piles: List<PileSpec> = emptyList()
    private val lastUsed: MutableMap<String, Long> = LinkedHashMap()
    private var assignment: PileAssignment = PileAssignment("", 0, false)
    private var stage: BaldoneStage = BaldoneStage.Empty
    private val recorder = NotezibaldoneStatsRecorder()

    /** 投递归档事件，返回迁移回执；非法 / 无源时内部表保持原样。 */
    fun accept(event: BaldoneEvent): BaldoneResult {
        recorder.recordEvent()
        return when (event) {
            is BaldoneEvent.DataReady -> onDataReady(event.piles)
            is BaldoneEvent.Classify -> onClassify(event.note)
            is BaldoneEvent.Touch -> onTouch(event.pileId, event.atMs)
            is BaldoneEvent.Reset -> onReset()
        }
    }

    /** 当前归档只读快照。 */
    fun state(): BaldoneState = BaldoneState(piles, assignment, stage)
    /** 当前累计统计只读快照。 */
    fun stats(): NotezibaldoneStats = recorder.snapshot()

    private fun onDataReady(specs: List<PileSpec>): BaldoneResult {
        piles = specs
        lastUsed.clear()
        assignment = PileAssignment("", 0, false)
        stage = if (specs.isEmpty()) BaldoneStage.Empty else BaldoneStage.Ready
        return BaldoneResult(state(), BaldoneMark.Ok, null)
    }
    private fun onClassify(note: BaldoneNote): BaldoneResult {
        if (piles.isEmpty()) {
            stage = BaldoneStage.Empty
            assignment = PileAssignment("", 0, false)
            return BaldoneResult(state(), BaldoneMark.EmptySource, "无源叠册")
        }
        if (note.text.isBlank()) {
            stage = BaldoneStage.Failed
            recorder.recordInvalid()
            assignment = PileAssignment("", 0, false)
            return BaldoneResult(state(), BaldoneMark.Invalid, "摘注正文空白")
        }
        val scores = piles.associate { it.id to score(it, note.text) }
        val top = piles.maxOf { scores[it.id] ?: 0 }
        val candidates = piles.filter { (scores[it.id] ?: 0) == top }
        val chosen = candidates.minWith(
            compareBy<PileSpec>(
                { -(lastUsed[it.id] ?: NEVER_USED_MS) },
                { piles.indexOf(it) },
            ),
        )
        val tieResolved = candidates.size > 1
        assignment = PileAssignment(chosen.id, top, tieResolved)
        recorder.recordClassified()
        if (tieResolved) {
            recorder.recordTie()
        }
        if (top == 0) {
            stage = BaldoneStage.Degraded
            recorder.recordZeroHit()
            return BaldoneResult(state(), BaldoneMark.ZeroHit, "关键字零命中，兜底落叠")
        }
        stage = BaldoneStage.Ready
        val mark = if (tieResolved) BaldoneMark.Tie else BaldoneMark.Ok
        return BaldoneResult(state(), mark, null)
    }

    private fun onTouch(pileId: String, atMs: Long): BaldoneResult {
        if (piles.any { it.id == pileId }) {
            lastUsed[pileId] = atMs
        }
        return BaldoneResult(state(), BaldoneMark.Ok, null)
    }

    private fun onReset(): BaldoneResult {
        piles = emptyList()
        lastUsed.clear()
        assignment = PileAssignment("", 0, false)
        stage = BaldoneStage.Empty
        return BaldoneResult(state(), BaldoneMark.Ok, null)
    }

    /** 单叠命中计分：去空白关键字，小写包含即命中，重复关键字只计一次。 */
    private fun score(pile: PileSpec, text: String): Int {
        val lower = text.lowercase()
        return pile.keywords.distinct().count { kw ->
            val needle = kw.trim().lowercase()
            needle.isNotEmpty() && lower.contains(needle)
        }
    }

    companion object {
        /** 从未使用叠册的兜底时刻，早于任何真实时刻。 */
        const val NEVER_USED_MS: Long = -1L
    }
}

/** 状态机回执：下一态快照 + 判定标记 + 可读原因。 */
data class BaldoneResult(
    val state: BaldoneState,
    val mark: BaldoneMark,
    val reason: String?,
)
