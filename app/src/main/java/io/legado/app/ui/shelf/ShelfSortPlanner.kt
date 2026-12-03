package io.legado.app.ui.shelf

/**
 * 书架排序纯函数规划器（ui 层功能内核，零 android / androidx import）。
 *
 * 排序层级（自上而下，上层并列才交下层）：
 * 1. 排序键：按 [ShelfSortMode] 与键内置方向比较；
 * 2. 稳定次序：排序键并列时按原输入下标升序，不依赖排序算法本身的稳定性。
 *
 * 缺值兜底表（集中定义，比较分支内不另立口径）：
 * - 时间键缺失：恒排末位；降序时也排末位，不得跑到最前。
 * - 文本键空白：恒排末位；各方向皆然。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致。
 */
object ShelfSortPlanner {

    /**
     * 条目上限：单批参与排序的条目数硬顶。
     *
     * 锚点：同 UI 层先例 `app/src/main/java/io/legado/app/ui/file/FileSortPlanner.kt:24`
     * `MAX_ENTRIES = 200`；书架单批条目量与文件列表同量级，取同一上限 200。
     */
    const val MAX_ENTRIES: Int = 200

    /**
     * 规划入口：校验 → 稳定排序，出封闭结论。
     *
     * 校验顺序：空列表 → 条目上限 → 模式名解析；任一闸不过即终结，不再进入排序分支。
     */
    fun plan(books: List<ShelfSortBook>, mode: String?): ShelfSortOutcome {
        if (books.isEmpty()) {
            return ShelfSortOutcome.EmptyShelf
        }
        if (books.size > MAX_ENTRIES) {
            return ShelfSortOutcome.OverCapacity(entryCount = books.size, limit = MAX_ENTRIES)
        }
        val key = ShelfSortMode.fromName(mode) ?: return ShelfSortOutcome.InvalidMode(
            modeName = mode.orEmpty(),
            reason = "排序模式「${mode.orEmpty()}」不在四键枚举内（最近阅读/加入时间/书名/作者）",
        )

        val indexed = books.withIndex().map { (index, book) ->
            IndexedBook(index = index, book = book)
        }
        val comparator = Comparator<IndexedBook> { x, y ->
            compareByMode(x.book, y.book, key).ifZero { x.index.compareTo(y.index) }
        }
        val sorted = indexed.sortedWith(comparator).map { it.book }
        val trace = ShelfSortTrace(
            modeName = key.name,
            inputCount = books.size,
            outputCount = sorted.size,
            missingTimeCount = books.count { missingTime(key, it) },
            blankTitleCount = books.count { it.title.isBlank() },
        )
        return ShelfSortOutcome.Sorted(books = sorted, trace = trace)
    }

    /** 单键比较分发：时间键走时间支路，文本键走文本支路。 */
    private fun compareByMode(a: ShelfSortBook, b: ShelfSortBook, key: ShelfSortMode): Int = when (key) {
        ShelfSortMode.LAST_READ -> compareTime(a.lastReadTime, b.lastReadTime, descending = true)
        ShelfSortMode.ADDED_TIME -> compareTime(a.addedTime, b.addedTime, descending = true)
        ShelfSortMode.TITLE -> compareText(a.title, b.title, descending = false)
        ShelfSortMode.AUTHOR -> compareText(a.author, b.author, descending = false)
    }

    /**
     * 时间比较：缺失恒排末位（升降序皆然）；双侧缺失并列交下层。
     * 缺失不参与方向反转：降序时缺值若按「最小时间」处理会跑到最前，违背「缺值落尾」口径。
     */
    private fun compareTime(a: Long?, b: Long?, descending: Boolean): Int {
        if (a == null && b == null) return 0
        if (a == null) return 1
        if (b == null) return -1
        val cmp = a.compareTo(b)
        return if (descending) -cmp else cmp
    }

    /**
     * 文本比较：空白恒排末位；双侧空白并列交下层；非空白先折叠连续空白，再按 UTF-16
     * 代码单元字典序比较（纯 JVM 下确定可复现）。
     */
    private fun compareText(a: String, b: String, descending: Boolean): Int {
        val aBlank = a.isBlank()
        val bBlank = b.isBlank()
        if (aBlank && bBlank) return 0
        if (aBlank) return 1
        if (bBlank) return -1
        val cmp = normalizeText(a).compareTo(normalizeText(b))
        return if (descending) -cmp else cmp
    }

    /** 当前键判定该条目时间戳是否缺失：时间键看对应时间字段，文本键不计入缺失统计。 */
    private fun missingTime(key: ShelfSortMode, book: ShelfSortBook): Boolean = when (key) {
        ShelfSortMode.LAST_READ -> book.lastReadTime == null
        ShelfSortMode.ADDED_TIME -> book.addedTime == null
        ShelfSortMode.TITLE -> false
        ShelfSortMode.AUTHOR -> false
    }

    /** 文本归一：去首尾空白、连续空白折叠为单空格。 */
    private fun normalizeText(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /** 比较链短路：当前层非零即采用，为零才交下层。 */
    private inline fun Int.ifZero(next: () -> Int): Int = if (this == 0) next() else this

    /** 带原输入下标的中间记录：稳定次序兜底以此为准，不依赖排序算法稳定性。 */
    private data class IndexedBook(val index: Int, val book: ShelfSortBook)
}
