package io.legado.app.core.tagboard.column

/**
 * 看板分栏纯 JVM 内核：按标签分栏，栏内按时刻倒序；上游要求保留的空栏给占位不消失；
 * 栏数受上限钳制，超上限栏名留痕；不编造条目、不落库。
 *
 * 〔分栏口径〕
 * 1. 标签归一：`null` 按空串；全角空白折半角，连续空白压成单个空格，首尾裁掉；
 *    归一后为空的条目剔入留痕、不占位；
 * 2. 分组：同一标签的条目并入一栏；栏序按标签首见序，不依赖哈希遍历次序；
 * 3. 栏内排序：时刻毫秒戳倒序为主键；时刻并列时按原始下标升序兜底，保证确定性；
 * 4. 占位空栏：[requiredTags] 中未被真实条目覆盖的标签，补成空条目占位栏，
 *    排在真实栏之后，栏位不消失；
 * 5. 栏数上限：出栏总数超过 [columnLimit] 时截断保留前 N 栏，被裁栏名记入留痕；
 *    上限 ≤0 回落默认值，超硬上限钳到硬上限。
 *
 * 〔边界〕空序列、全空白且无占位要求均有显式分支，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次分栏结论逐字段一致；不联网、不读时钟、不就地修改入参。
 */
object BoardColumner {

    /** 栏数默认上限；[columnLimit] ≤0 时回落到本值。集中一处，改口径只改这里。 */
    const val DEFAULT_COLUMN_LIMIT: Int = 8

    /** 栏数硬上限；[columnLimit] 超本值钳到本值，防止栏位过长挤占看板。 */
    const val MAX_COLUMN_LIMIT: Int = 12

    /**
     * 分栏入口：条目序列 + 要求保留的标签序列 → sealed 结论。
     *
     * @param items 待上栏条目；顺序即首见序
     * @param requiredTags 要求保留的标签序列；未被条目覆盖者出占位空栏
     * @param columnLimit 栏数上限；≤0 取 [DEFAULT_COLUMN_LIMIT]，超 [MAX_COLUMN_LIMIT] 钳上限
     */
    fun board(
        items: List<BoardItem>,
        requiredTags: List<String> = emptyList(),
        columnLimit: Int = DEFAULT_COLUMN_LIMIT,
    ): BoardOutcome {
        if (items.isEmpty()) {
            return BoardOutcome.Empty("看板条目为空，无可上栏条目", emptyList())
        }

        // 空白剔除：逐条折叠，归一后为空的进留痕清单，存活条目保留归一后标签。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<BoardItem>()
        for (item in items) {
            val folded = foldBlank(item.tag)
            if (folded.isEmpty()) {
                blanks += BlankDropped(item.originalIndex, item.tag)
            } else {
                alive += item.copy(tag = folded)
            }
        }

        // 分组：LinkedHashMap 保标签首见序；组内条目先收集，出栏前统一排序。
        val groups = LinkedHashMap<String, MutableList<BoardItem>>()
        for (item in alive) {
            groups.getOrPut(item.tag ?: "") { mutableListOf() } += item
        }

        // 占位要求归一去重：要求序列自身重复只留首见，避免补出重复占位栏。
        val requiredSeen = mutableSetOf<String>()
        val requiredOrdered = mutableListOf<String>()
        for (raw in requiredTags) {
            val folded = foldBlank(raw)
            if (folded.isNotEmpty() && requiredSeen.add(folded)) requiredOrdered += folded
        }

        if (alive.isEmpty() && requiredOrdered.isEmpty()) {
            return BoardOutcome.Empty("剔除空白后无任何存活条目", blanks.toList())
        }

        val columns = mutableListOf<BoardColumn>()

        // 真实栏：栏内时刻倒序，并列按下标升序；排序键固定，不引入随机 / 哈希次序。
        for ((tag, group) in groups) {
            val entries = group
                .sortedWith(compareByDescending<BoardItem> { it.atMs }.thenBy { it.originalIndex })
                .map { ColumnEntry(it.originalIndex, it.tag ?: "", it.atMs) }
            columns += BoardColumn(tag = tag, entries = entries, placeholder = false)
        }

        // 占位空栏：要求保留但无条目的标签补空栏，排在真实栏之后，栏位不消失。
        val placeholderTags = requiredOrdered.filter { it !in groups }
        for (tag in placeholderTags) {
            columns += BoardColumn(tag = tag, entries = emptyList(), placeholder = true)
        }

        // 栏数上限：超上限截断前 N 栏，被裁栏名回传留痕，便于上层核对丢了哪些栏。
        val limit = clampLimit(columnLimit)
        val cappedTags = if (columns.size > limit) {
            columns.drop(limit).map { it.tag }
        } else {
            emptyList()
        }
        val kept = if (columns.size > limit) columns.take(limit) else columns

        return BoardOutcome.Boarded(
            columns = kept.toList(),
            trace = Trace(
                droppedBlanks = blanks.toList(),
                placeholderTags = placeholderTags.toList(),
                cappedTags = cappedTags,
            ),
        )
    }

    /** 栏数上限钳制：≤0 回落默认值，超硬上限钳上限；保证出栏栏数永远在确定区间内。 */
    private fun clampLimit(limit: Int): Int = when {
        limit <= 0 -> DEFAULT_COLUMN_LIMIT
        limit > MAX_COLUMN_LIMIT -> MAX_COLUMN_LIMIT
        else -> limit
    }

    /** 标签折叠：`null` 按空串；全角空格折半角，连续空白压单空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        val halfWidth = raw.map { if (it == '　') ' ' else it }.joinToString("")
        return halfWidth.replace(Regex("[\\s]+"), " ").trim()
    }
}
