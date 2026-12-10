package io.legado.app.ui.book.read.ink

/**
 * 全书搜索命中模型 / 分组 / 命中区间纯逻辑（对账 S02）。
 *
 * 闭环口径：检索本身复用外部 `SearchContentActivity`（D 类范围外模块，经启动器回传），
 * 本件只承接回传命中清单的壳内分组、选中下标与面板段内高亮区间；不复制外部检索算法。
 *
 * 段内高亮只产出 `IntRange` 区间供面板文字着色；正文页内命中底色仍依赖引擎排版层，
 * 列入阻塞清单（S03），本件不挂 span。
 */

/** 一条全书命中（跨章）；字段与外部 `SearchResult` 对齐，去掉 Android Spanned 依赖。 */
data class BookSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val snippet: String,
    val query: String,
)

/** 按章聚合的命中分组；章序保留首次出现顺序。 */
data class BookSearchGroup(
    val chapterIndex: Int,
    val chapterTitle: String,
    val hits: List<BookSearchHit>,
)

/** 全书搜索壳内状态：查询词、命中清单、当前选中下标（-1 = 未选中）。 */
data class BookSearchState(
    val query: String = "",
    val hits: List<BookSearchHit> = emptyList(),
    val selected: Int = -1,
) {
    /** 命中条数。 */
    val count: Int get() = hits.size

    /** 当前选中命中；无命中或下标越界返回 null。 */
    val current: BookSearchHit? get() = hits.getOrNull(selected)

    /** 是否为空结果。 */
    val isEmpty: Boolean get() = hits.isEmpty()
}

object InkBookSearchCore {

    /** 空结果状态；查询词保留便于面板回填输入框。 */
    fun empty(query: String = ""): BookSearchState = BookSearchState(query = query)

    /** 用回传命中清单替换状态；非空清单默认选中第一条。 */
    fun applyHits(query: String, hits: List<BookSearchHit>): BookSearchState =
        BookSearchState(
            query = query,
            hits = hits,
            selected = if (hits.isEmpty()) -1 else 0,
        )

    /** 选中指定下标；越界 / 空清单原样返回。 */
    fun select(state: BookSearchState, index: Int): BookSearchState {
        if (state.hits.isEmpty()) return state
        val clamped = index.coerceIn(0, state.hits.lastIndex)
        return state.copy(selected = clamped)
    }

    /** 按章分组：章序保留命中清单中的首次出现顺序；组内命中保持原序。 */
    fun groupByChapter(hits: List<BookSearchHit>): List<BookSearchGroup> {
        val groups = LinkedHashMap<Int, MutableList<BookSearchHit>>()
        val titles = LinkedHashMap<Int, String>()
        hits.forEach { hit ->
            groups.getOrPut(hit.chapterIndex) { mutableListOf() }.add(hit)
            titles.putIfAbsent(hit.chapterIndex, hit.chapterTitle)
        }
        return groups.map { (chapterIndex, list) ->
            BookSearchGroup(
                chapterIndex = chapterIndex,
                chapterTitle = titles[chapterIndex].orEmpty(),
                hits = list,
            )
        }
    }

    /**
     * 摘要段内查询词命中区间（大小写不敏感、不重叠）；空查询 / 无命中返回空表。
     * 半开区间：`IntRange.first` 为含端起点，`IntRange.last` 为开区间右端（不含该字符），
     * 与面板 `addStyle(start, end)` 的开右端口径一致，供面板文字着色。
     */
    fun highlightRanges(snippet: String, query: String): List<IntRange> {
        val needle = query.trim()
        if (needle.isEmpty() || snippet.isEmpty()) return emptyList()
        val result = mutableListOf<IntRange>()
        var from = 0
        while (from <= snippet.length) {
            val found = snippet.indexOf(needle, from, ignoreCase = true)
            if (found < 0) break
            result.add(IntRange(found, found + needle.length))
            from = found + needle.length
        }
        return result
    }
}
