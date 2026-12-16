package io.legado.app.core.text.layout.searchhit

/**
 * 检索命中记账：命中总数、涉及章节数、五类边界留痕次数与最长命中长度。
 *
 * 为什么集中记账：命中、窗口、分页三个动作散在 [HitScan] / [Context] / [HitPage]，
 * 若各模块自报口径容易漂移（一页 clamped 算不算一次、跨章命中记在哪一层）；统一由
 * 本件收口，对外只暴露只读快照，回执 / 调试导出不得就地改计数。
 *
 * 〔计数口径〕`totalHits` 只计合法命中；非法命中进 [invalid] 桶，不计总数、不入章节集、
 * 不参与最长长度比较。`clamped` 桶合并窗口回落与页大小回落两类情况；`crossChapter`
 * 只记跨章命中次数；空样本各桶全零。
 */
class HitStats {

    private var _totalHits = 0
    private val _chapters = mutableSetOf<Int>()
    private var _invalid = 0
    private var _emptyKeyword = 0
    private var _clamped = 0
    private var _outOfRange = 0
    private var _crossChapter = 0
    private var _maxHitLength = 0

    /** 记录一处扫描命中；非法命中只进 [invalid] 桶，不抬总数与章节集。 */
    fun recordHit(hit: Hit) {
        if (hit.invalid) {
            _invalid += 1
            return
        }
        _totalHits += 1
        _chapters += hit.chapterIndex
        if (hit.length > _maxHitLength) _maxHitLength = hit.length
    }

    /** 直接记一次非法命中（上游回填脏区间时用）。 */
    fun recordInvalid() {
        _invalid += 1
    }

    /** 记一次空关键词扫描。 */
    fun recordEmptyKeyword() {
        _emptyKeyword += 1
    }

    /** 记一次窗口 / 页大小回落默认值。 */
    fun recordClamped() {
        _clamped += 1
    }

    /** 记一次分页越界。 */
    fun recordOutOfRange() {
        _outOfRange += 1
    }

    /** 记一次跨章命中。 */
    fun recordCrossChapter() {
        _crossChapter += 1
    }

    /** 批量回放一次扫描结果：空关键词留痕，命中逐条入账。 */
    fun recordScan(outcome: HitScan.ScanOutcome) {
        if (outcome.emptyKeyword) _emptyKeyword += 1
        outcome.hits.forEach { recordHit(it) }
    }

    /** 回放一次窗口切片：合并 clamped 与 crossChapter 留痕。 */
    fun recordWindow(window: Context.ContextWindow) {
        if (window.clamped) _clamped += 1
        if (window.crossChapter) _crossChapter += 1
    }

    /** 回放一次分页结果：合并 clamped 与 outOfRange 留痕。 */
    fun recordPage(page: HitPage.PageOutcome) {
        if (page.clamped) _clamped += 1
        if (page.outOfRange) _outOfRange += 1
    }

    /** 只读快照：八个口径与本类计数一一对应。 */
    fun snapshot(): HitStatsSnapshot =
        HitStatsSnapshot(
            totalHits = _totalHits,
            chapterCount = _chapters.size,
            invalid = _invalid,
            emptyKeyword = _emptyKeyword,
            clamped = _clamped,
            outOfRange = _outOfRange,
            crossChapter = _crossChapter,
            maxHitLength = _maxHitLength,
        )
}

/** 只读统计快照：字段名与 [HitStats] 各桶对齐。 */
data class HitStatsSnapshot(
    val totalHits: Int,
    val chapterCount: Int,
    val invalid: Int,
    val emptyKeyword: Int,
    val clamped: Int,
    val outOfRange: Int,
    val crossChapter: Int,
    val maxHitLength: Int,
)
