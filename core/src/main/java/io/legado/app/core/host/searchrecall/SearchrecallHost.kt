package io.legado.app.core.host.searchrecall

/** 多源召回排序状态机（纯 JVM，可单测；不读系统钟）。同书取最高档位得分，得分并列再按来源数、id 排序。 */
class SearchrecallHost {

    private var hits: List<RecallHit> = emptyList()
    private var ranking: RecallRanking = RecallRanking(emptyList(), emptyMap(), emptyMap())
    private var stage: RecallStage = RecallStage.Empty
    private val recorder = SearchrecallStatsRecorder()

    /** 投递事件，返回排序回执。 */
    fun accept(event: RecallEvent): RecallResult {
        recorder.recordEvent()
        return when (event) {
            is RecallEvent.DataReady -> onDataReady(event.hits)
            is RecallEvent.Compile -> onCompile()
            is RecallEvent.Reset -> onReset()
        }
    }

    /** 当前榜单只读快照。 */
    fun ranking(): RecallRanking = ranking

    /** 当前宿主四态。 */
    fun stage(): RecallStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): SearchrecallStats = recorder.snapshot()

    private fun onDataReady(hits: List<RecallHit>): RecallResult {
        this.hits = hits
        stage = if (hits.isEmpty()) RecallStage.Empty else RecallStage.Ready
        return RecallResult(ranking, RecallMark.Ok, null)
    }

    private fun onCompile(): RecallResult {
        if (hits.isEmpty()) {
            stage = RecallStage.Empty
            return RecallResult(ranking, RecallMark.EmptySource, "无源召回命中")
        }
        val valid = hits.filter { isValid(it) }
        val skipped = hits.size - valid.size
        ranking = rank(valid)
        recorder.recordHits(valid.size)
        recorder.recordInvalid(skipped)
        recorder.recordSources(ranking.sources.size)
        return when {
            valid.isEmpty() -> {
                stage = RecallStage.Failed
                RecallResult(ranking, RecallMark.Invalid, "命中全为非法条目")
            }
            skipped > 0 -> {
                stage = RecallStage.Degraded
                RecallResult(ranking, RecallMark.Degraded, "含被剔除的非法命中")
            }
            else -> {
                stage = RecallStage.Ready
                RecallResult(ranking, RecallMark.Ok, null)
            }
        }
    }

    private fun onReset(): RecallResult {
        hits = emptyList()
        ranking = RecallRanking(emptyList(), emptyMap(), emptyMap())
        stage = RecallStage.Empty
        return RecallResult(ranking, RecallMark.Ok, null)
    }

    fun rank(hits: List<RecallHit>): RecallRanking {
        val bestScore = LinkedHashMap<String, Int>()
        val sourceSet = LinkedHashMap<String, MutableSet<String>>()
        for (hit in hits) {
            val id = hit.bookId
            val prev = bestScore[id] ?: 0
            if (hit.field.weight > prev) {
                bestScore[id] = hit.field.weight
            }
            val set = sourceSet.getOrPut(id) { mutableSetOf() }
            set.add(hit.source)
        }
        val sources = sourceSet.mapValues { it.value.size }
        val ids = bestScore.keys.sortedWith(
            compareByDescending<String> { bestScore[it] ?: 0 }
                .thenByDescending { sources[it] ?: 0 }
                .thenBy { it },
        )
        return RecallRanking(ids, bestScore, sources)
    }

    /** 合法判定：id 与来源均不得为空白。 */
    private fun isValid(hit: RecallHit): Boolean =
        hit.bookId.isNotBlank() && hit.source.isNotBlank()
}

/** 状态机回执：当前榜单 + 判定标记 + 可读原因。 */
data class RecallResult(
    val ranking: RecallRanking,
    val mark: RecallMark,
    val reason: String?,
)
