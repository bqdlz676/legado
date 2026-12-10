package io.legado.app.core.host.annotationsearch

import io.legado.app.core.host.annotationsearch.AnnoRow
import io.legado.app.core.host.annotationsearch.AnnoSearchState
import io.legado.app.core.host.annotationsearch.AnnotationSearchEvent
import io.legado.app.core.host.annotationsearch.AnnotationSearchMark
import io.legado.app.core.host.annotationsearch.AnnotationSearchStage
import io.legado.app.core.host.annotationsearch.AnnotationSearchStats
import io.legado.app.core.host.annotationsearch.AnnotationSearchStatsRecorder
import io.legado.app.core.host.annotationsearch.SearchField

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的检索快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class AnnotationSearchResult(
    val state: AnnoSearchState,
    val mark: AnnotationSearchMark,
    val reason: String?,
)

/**
 * 批注检索状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径：
 * - 关键词首尾去空白、连续空白折叠为单空格、大小写归一；归一化后为空则不过滤，
 *   全量回显并计 normalized。
 * - TEXT 匹配正文、NOTE 匹配笔记、BOOK 匹配书名；命中结果 TEXT 命中者优先，
 *   其后 NOTE 命中者，书名命中者附末尾；同组内保持源数据顺序。
 * - hits 恒等于结果条数；无结果仍是 Ready，hits = 0。
 * - Reset 回到无源数据初始态；累计统计不清零。
 */
class AnnotationSearchHost {

    private var sourceRows: List<AnnoRow> = emptyList()
    private var results: List<AnnoRow> = emptyList()
    private var field: SearchField = SearchField.TEXT
    private var keyword: String = ""
    private var hasNormalized: Boolean = false
    private val recorder = AnnotationSearchStatsRecorder()

    /**
     * 投递一个检索事件，返回迁移回执。
     * 迁移只经事件入口收口，回执统一带回新态与拦截原因，便于接线侧判读。
     */
    fun accept(event: AnnotationSearchEvent): AnnotationSearchResult {
        recorder.recordEvent()
        return when (event) {
            is AnnotationSearchEvent.DataReady -> onDataReady(event.rows)
            is AnnotationSearchEvent.Search -> onSearch(event.keyword, event.field)
            is AnnotationSearchEvent.Clear -> onClear()
            is AnnotationSearchEvent.Reset -> onReset()
        }
    }

    /**
     * 当前累计统计只读快照。
     * 统计只读外露，避免观测口径被接线侧改写。
     */
    fun stats(): AnnotationSearchStats = recorder.snapshot()

    /**
     * 当前检索只读快照。
     * 快照每次现取不可变，防止内部列表被外部引用后旁路修改。
     */
    fun state(): AnnoSearchState = AnnoSearchState(field, keyword, results, results.size)

    /**
     * 当前宿主显式状态。
     * 四态显式外露供接线侧判定，不在 Host 内部隐式流转。
     */
    fun stage(): AnnotationSearchStage = refreshStage()

    private fun onDataReady(rows: List<AnnoRow>): AnnotationSearchResult {
        sourceRows = rows
        results = rows
        keyword = ""
        field = SearchField.TEXT
        return AnnotationSearchResult(state(), AnnotationSearchMark.OK, null)
    }

    private fun onSearch(keyword: String, field: SearchField): AnnotationSearchResult {
        val normalized = normalize(keyword)
        this.field = field
        this.keyword = normalized
        if (sourceRows.isEmpty()) {
            results = emptyList()
            return AnnotationSearchResult(state(), AnnotationSearchMark.OK, null)
        }
        if (normalized.isEmpty()) {
            recorder.recordNormalized()
            hasNormalized = true
            results = sourceRows
            return AnnotationSearchResult(state(), AnnotationSearchMark.NORMALIZED, null)
        }
        val matched = sourceRows.filter { matches(it, field, normalized) }
        val ordered = matched.sortedWith(compareBy { rank(it, normalized) })
        val mixed = matched.any { rank(it, normalized) == 0 } &&
            matched.any { rank(it, normalized) != 0 }
        if (mixed) {
            recorder.recordOrdered()
        }
        results = ordered
        return AnnotationSearchResult(state(), AnnotationSearchMark.OK, null)
    }

    private fun onClear(): AnnotationSearchResult {
        results = sourceRows
        keyword = ""
        return AnnotationSearchResult(state(), AnnotationSearchMark.OK, null)
    }

    private fun onReset(): AnnotationSearchResult {
        sourceRows = emptyList()
        results = emptyList()
        keyword = ""
        field = SearchField.TEXT
        hasNormalized = false
        return AnnotationSearchResult(state(), AnnotationSearchMark.OK, null)
    }

    private fun refreshStage(): AnnotationSearchStage = when {
        sourceRows.isEmpty() -> AnnotationSearchStage.Empty
        hasNormalized -> AnnotationSearchStage.Degraded
        else -> AnnotationSearchStage.Ready
    }

    private fun normalize(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun matches(row: AnnoRow, field: SearchField, kw: String): Boolean {
        val hay = fieldText(row, field).lowercase().replace(" ", "")
        val needle = kw.lowercase().replace(" ", "")
        return hay.contains(needle)
    }

    private fun fieldText(row: AnnoRow, field: SearchField): String = when (field) {
        SearchField.TEXT -> row.text
        SearchField.NOTE -> row.note
        SearchField.BOOK -> row.bookTitle
    }

    /** 排序优先级：正文命中 0，笔记命中 1，其余 2。 */
    private fun rank(row: AnnoRow, kw: String): Int = when {
        row.text.lowercase().contains(kw) -> 0
        row.note.lowercase().contains(kw) -> 1
        else -> 2
    }
}
