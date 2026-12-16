package io.legado.app.core.text.layout.search

/**
 * 检索链路运行统计：查询数、命中数、各标记位次数与派生均值。
 *
 * 〔记账口径〕计数与实现分离：解析、打分、片段、融合四层各自出结果，集中由本件收口，
 * 避免各模块自报口径漂移；对外只暴露只读快照，回执不得就地改计数。空输入给全零。
 */
data class SearchStatsSnapshot(
    val queryCount: Int,
    val hitCount: Int,
    val emptyQuery: Int,
    val tooManyTerms: Int,
    val scoreMoved: Int,
    val clamped: Int,
    val emptyHit: Int,
    val ellipsisHead: Int,
    val ellipsisTail: Int,
    val assumed: Int,
    val merged: Int,
    val interleaved: Int,
    val noSource: Int,
    val avgHitsPerQuery: Double,
    val highestScore: Double,
    val avgSnippetLength: Double,
) {
    companion object {
        /** 全零基线：无查询、无命中、均值为 0。 */
        val Empty = SearchStatsSnapshot(
            queryCount = 0, hitCount = 0,
            emptyQuery = 0, tooManyTerms = 0, scoreMoved = 0,
            clamped = 0, emptyHit = 0, ellipsisHead = 0, ellipsisTail = 0,
            assumed = 0, merged = 0, interleaved = 0, noSource = 0,
            avgHitsPerQuery = 0.0, highestScore = 0.0, avgSnippetLength = 0.0,
        )
    }
}

class SearchStats {

    private var _queryCount = 0
    private var _hitCount = 0
    private var _emptyQuery = 0
    private var _tooManyTerms = 0
    private var _scoreMoved = 0
    private var _clamped = 0
    private var _emptyHit = 0
    private var _ellipsisHead = 0
    private var _ellipsisTail = 0
    private var _assumed = 0
    private var _merged = 0
    private var _interleaved = 0
    private var _noSource = 0
    private var _snippetCount = 0
    private var _snippetChars = 0
    private var _highestScore = 0.0

    /** 记一次查询解析：闸位标记并入总账。 */
    fun recordQuery(result: QueryResult) {
        _queryCount += 1
        if (result.emptyQuery) _emptyQuery += 1
        if (result.tooManyTerms) _tooManyTerms += 1
    }

    /** 记一次打分排序：命中条数、换位数与最高分并入总账。 */
    fun recordRank(result: RankResult) {
        _hitCount += result.hits.size
        _scoreMoved += result.scoreMoved
        result.hits.maxByOrNull { it.score }?.let {
            if (it.score > _highestScore) _highestScore = it.score
        }
    }

    /** 记一条片段：边界标记并入总账，片段字数累加供平均片段长。 */
    fun recordSnippet(result: SnippetResult) {
        if (result.clamped) _clamped += 1
        if (result.emptyHit) _emptyHit += 1
        if (result.ellipsisHead) _ellipsisHead += 1
        if (result.ellipsisTail) _ellipsisTail += 1
        if (result.assumed) _assumed += 1
        _snippetCount += 1
        _snippetChars += result.text.length
    }

    /** 记一次融合：去重丢弃数、交错与空源标记并入总账。 */
    fun recordFusion(result: FusionResult) {
        _merged += result.mergedCount
        if (result.interleaved) _interleaved += 1
        if (result.noSource) _noSource += 1
    }

    /** 只读快照：均值按计数收口，分母为 0 时归 0，不抛除零。 */
    fun snapshot(): SearchStatsSnapshot {
        val avgHits = if (_queryCount == 0) 0.0 else _hitCount.toDouble() / _queryCount
        val avgSnippet = if (_snippetCount == 0) 0.0 else _snippetChars.toDouble() / _snippetCount
        return SearchStatsSnapshot(
            queryCount = _queryCount,
            hitCount = _hitCount,
            emptyQuery = _emptyQuery,
            tooManyTerms = _tooManyTerms,
            scoreMoved = _scoreMoved,
            clamped = _clamped,
            emptyHit = _emptyHit,
            ellipsisHead = _ellipsisHead,
            ellipsisTail = _ellipsisTail,
            assumed = _assumed,
            merged = _merged,
            interleaved = _interleaved,
            noSource = _noSource,
            avgHitsPerQuery = avgHits,
            highestScore = _highestScore,
            avgSnippetLength = avgSnippet,
        )
    }
}
