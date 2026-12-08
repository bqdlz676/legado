package io.legado.app.core.host.shelfsearchfilter

import io.legado.app.core.host.shelfsearchfilter.FilterEvent
import io.legado.app.core.host.shelfsearchfilter.FilterKind
import io.legado.app.core.host.shelfsearchfilter.FilterMark
import io.legado.app.core.host.shelfsearchfilter.FilterRow
import io.legado.app.core.host.shelfsearchfilter.FilterStage
import io.legado.app.core.host.shelfsearchfilter.FilterState
import io.legado.app.core.host.shelfsearchfilter.ShelfSearchFilterStats

/**
 * 书架搜索过滤迁移器（纯 JVM，可单测）。
 *
 * 为什么这样做：档位粗筛、关键字归一与匹配计数收口在本类，接线侧只能发事件、不就地
 * 改结果列表，避免壳层各算一套；适用条件不读系统时钟、不碰数据库与控件类型。
 *
 * 迁移要点（对应派单判据）：
 * - 先按进度档位粗筛：UNREAD 0 / READING 1..99 / FINISHED ≥100（判据①）；
 * - 关键字首尾 trim、连续空格折叠，与原文不同记 normalized（判据②）；
 * - matched 恒等于过滤结果条数（判据③）；
 * - AUTHOR 档位关键字只匹配作者，记 authorOnly（判据④）；
 * - 过滤为空仍是 Ready，界面读 matched=0 显示「无匹配」（判据⑤）；
 * - Ready / Degraded(有 normalized) / Empty(源数据为空) / Failed（判据⑥）。
 *
 * 边界兜底：作者为 null 时不参与作者匹配；空关键字不过滤；本迁移器不读数据库与控件。
 */
class ShelfSearchFilterHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: FilterState = FilterState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FilterStage = FilterStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FilterMark = FilterMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfSearchFilterStats = ShelfSearchFilterStats.Empty
        private set

    private var sourceRows: List<FilterRow> = emptyList()
    private var kind: FilterKind = FilterKind.ALL
    private var rawKeyword: String = ""
    private var normalizedKeyword: String = ""
    private var normalizedSeen: Boolean = false
    private var sourceEmpty: Boolean = true

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FilterEvent): FilterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = FilterMark.PLAIN
        return when (event) {
            is FilterEvent.DataReady -> onDataReady(event.rows)
            is FilterEvent.SetKind -> onSetKind(event.kind)
            is FilterEvent.SetKeyword -> onSetKeyword(event.kw)
            FilterEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rows: List<FilterRow>): FilterState {
        sourceRows = rows.toList()
        sourceEmpty = rows.isEmpty()
        stats = stats.copy(successCount = stats.successCount + 1)
        return rebuild()
    }

    private fun onSetKind(newKind: FilterKind): FilterState {
        kind = newKind
        if (newKind == FilterKind.AUTHOR) {
            stats = stats.copy(authorOnlyCount = stats.authorOnlyCount + 1)
            lastMark = FilterMark.AUTHOR_ONLY
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return rebuild()
    }

    private fun onSetKeyword(kw: String): FilterState {
        rawKeyword = kw
        val normalized = normalize(kw)
        if (normalized != kw) {
            normalizedSeen = true
            stats = stats.copy(normalizedCount = stats.normalizedCount + 1)
            lastMark = FilterMark.NORMALIZED
        }
        normalizedKeyword = normalized
        stats = stats.copy(successCount = stats.successCount + 1)
        return rebuild()
    }

    private fun onReset(): FilterState {
        sourceRows = emptyList()
        kind = FilterKind.ALL
        rawKeyword = ""
        normalizedKeyword = ""
        normalizedSeen = false
        // 作者命中是即时计数（authorOnlyCount），不设持久 seen 标记；
        // 原先这行引用了未声明字段，已实测打死编译，删之。
        sourceEmpty = true
        return rebuild()
    }

    /** 先档位粗筛，再关键字包含匹配；结果序列即 matched 口径。 */
    private fun rebuild(): FilterState {
        val matched = mutableListOf<FilterRow>()
        for (row in sourceRows) {
            if (!kindMatches(row)) {
                continue
            }
            if (!keywordMatches(row)) {
                continue
            }
            matched.add(row)
        }
        state = FilterState(kind = kind, keyword = normalizedKeyword, rows = matched, matched = matched.size)
        stage = deriveStage()
        return state
    }

    private fun kindMatches(row: FilterRow): Boolean = when (kind) {
        FilterKind.ALL -> true
        FilterKind.UNREAD -> row.progress == 0
        FilterKind.READING -> row.progress in 1..99
        FilterKind.FINISHED -> row.progress >= FilterState.PROGRESS_FINISHED
        FilterKind.AUTHOR -> true
    }

    private fun keywordMatches(row: FilterRow): Boolean {
        val keyword = normalizedKeyword
        if (keyword.isEmpty()) {
            return true
        }
        if (kind == FilterKind.AUTHOR) {
            val author = row.author
            return author != null && author.contains(keyword, ignoreCase = true)
        }
        val titleHit = row.title.contains(keyword, ignoreCase = true)
        val authorHit = row.author != null && row.author.contains(keyword, ignoreCase = true)
        return titleHit || authorHit
    }

    /** 首尾去空白，连续空白折叠为单个空格。 */
    private fun normalize(kw: String): String {
        val trimmed = kw.trim()
        if (trimmed.isEmpty()) {
            return ""
        }
        return trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun deriveStage(): FilterStage = when {
        sourceEmpty -> FilterStage.Empty
        normalizedSeen -> FilterStage.Degraded
        else -> FilterStage.Ready
    }
}
