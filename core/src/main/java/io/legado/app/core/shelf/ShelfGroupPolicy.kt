package io.legado.app.core.shelf

/**
 * 书架分组维度（用户分组偏好的内核口径，零平台依赖）。
 *
 * 为什么独立于 [ShelfGroupMode]：既有 [ShelfGroupMode]（NONE / SERIES / TAG）回答「按系列还是标签平铺」，
 * 本件回答「按阅读状态 / 作者 / 标签 / 平铺成组，并叠加折叠可见性」；两套口径消费同一批
 * [ShelfBookEntry]，互不引用私有符号。视觉侧把用户手势翻译成其中一个枚举值，内核只做纯分组。
 */
enum class ShelfGroupBasis {

    /** 按阅读状态分：在读 / 未读 / 已读完 三组。 */
    STATUS,

    /** 按作者分：归一（大小写 / 空白）后同名合并；归一后仍多形的歧义留痕不猜。 */
    AUTHOR,

    /** 按自定义标签分：一书多标签进多个标签组；无标签回落未分组并留痕。 */
    TAG,

    /** 无分组平铺：全部条目进单组。 */
    NONE,
}

/**
 * 分组标签封闭集合：状态组 / 作者组 / 标签组 / 未分组。
 *
 * 为什么用 sealed 而不是裸字符串：组名是分组契约的一部分，裸字符串拼在调用侧容易写出
 * 「未分组」与「未分組」这类同义异写；sealed 让所有分组分支在 when 里可被编译器穷尽检查。
 */
sealed interface ShelfGroupLabel {

    /** 在读组：进度开区间 (0, 1)。 */
    data object Reading : ShelfGroupLabel

    /** 未读组：进度 0f。 */
    data object Unread : ShelfGroupLabel

    /** 已读完组：进度 ≥ 1f。 */
    data object Finished : ShelfGroupLabel

    /**
     * 作者组。
     *
     * @param normalized 归一后的作者键（用于折叠态匹配与确定性排序兜底）
     * @param display 首现原文形态；歧义簇不猜代表名，各自保留原文
     */
    data class Author(val normalized: String, val display: String) : ShelfGroupLabel

    /** 标签组；标签原文先去空白，超长标签在截断后以此处留存截断形态。 */
    data class Tag(val tag: String) : ShelfGroupLabel

    /** 平铺组：无分组偏好下的单组全部条目。 */
    data object Flat : ShelfGroupLabel

    /** 未分组：未知分组键 / 标签缺失 / 作者空白等回落落点，条目不丢。 */
    data object Ungrouped : ShelfGroupLabel
}

/**
 * 一个分组：标签 + 成员原样列表 + 调用方传入的折叠态。
 *
 * 为什么折叠态放在组上而不是策略内部：策略是纯函数、不持有状态；折叠布尔由调用方每轮传入，
 * 本件只负责把它贴到对应组上并算出可见序列，自身不记忆上一轮折叠了哪一组。
 *
 * @param collapsed true = 该组当前折叠，可见序列里不展开其成员
 */
data class ShelfGroup(
    val label: ShelfGroupLabel,
    val entries: List<ShelfBookEntry>,
    val collapsed: Boolean,
)

/**
 * 分组留痕封闭集合：回落、歧义、截断、脏数据等边界全部留一条可回查记录，不许静默发生。
 *
 * 为什么留痕而不是抛异常：A 段内核不依赖平台错误通道；边界信息以结构化 trace 随结果返回，
 * 接入层据此提示用户或登记质量债，内核自身不弹文案。
 */
sealed interface ShelfGroupTrace {

    /** 未知分组偏好键：无法识别的原始键被归入未分组，记原始键与回落组名。 */
    data class UnknownBasis(val rawPreference: String, val fallbackGroup: String) : ShelfGroupTrace

    /** 标签缺失：条目无有效标签，回落未分组。 */
    data class MissingTag(val bookId: String, val rawTag: String) : ShelfGroupTrace

    /** 作者空白：条目作者归一后为空，回落未分组。 */
    data class MissingAuthor(val bookId: String) : ShelfGroupTrace

    /** 作者大小写 / 空白变体安全合并：归一后同键，列出全部原始形态供复核。 */
    data class AuthorVariantMerged(val normalized: String, val variants: List<String>) : ShelfGroupTrace

    /** 作者歧义未决：指纹相同但归一布局仍多形（标点 / 写法不一致），不猜合并，条目各自成组。 */
    data class AuthorAmbiguity(val normalized: String, val variants: List<String>) : ShelfGroupTrace

    /** 标签超长截断：原标签超 [ShelfGroupPolicy.MAX_TAG_LENGTH] 字，截断后入组，记原始长度。 */
    data class TagTruncated(val bookId: String, val original: String, val truncated: String, val originalLength: Int) : ShelfGroupTrace

    /** 进度脏值：进度为负，属不可信数据；硬越界分支另行拒收，本条留痕备查。 */
    data class DirtyProgress(val bookId: String, val progress: Float) : ShelfGroupTrace
}

/**
 * 分组结果四态封闭集合：成功分组 / 空书目 / 硬越界拒收 / 歧义未决。
 *
 * 为什么四态而不是单一 data class + nullable 字段：空表、越界、歧义与常态是互斥的边界，
 * 用 sealed 让调用侧必须分支处理；不许返回 null、不许用空 list 冒充空态、不许静默降级。
 */
sealed interface ShelfGroupResult {

    /**
     * 常态成功：分组列表 + 应用折叠后的可见条目序列 + 折叠组数 + 留痕。
     *
     * @param groups 按「在读优先、其余按名称稳定序」排好的分组；空组壳不留
     * @param visibleSequence 展开组的成员按组序铺平；折叠组成员不出现在此序列
     * @param collapsedCount 当前折叠的组数
     * @param traces 本轮全部留痕（含安全合并、截断、缺失回落）
     */
    data class Grouped(
        val groups: List<ShelfGroup>,
        val visibleSequence: List<ShelfBookEntry>,
        val collapsedCount: Int,
        val traces: List<ShelfGroupTrace>,
    ) : ShelfGroupResult

    /**
     * 空书目：带明确原因，不是空 list 了事。
     *
     * @param reason 空态原因（如「书目表为空，无分组可产出」），接入层据此挂空态引导
     */
    data class Empty(val reason: String) : ShelfGroupResult

    /**
     * 硬越界拒收：单组条目超上限 / 进度脏值等不可信输入被拒，带原因与被拒条目。
     *
     * @param reason 拒收原因，点名越界维度与数值
     * @param rejected 被拒收的条目原样列表，不被改写
     * @param traces 拒收前已收集的留痕
     */
    data class Rejected(
        val reason: String,
        val rejected: List<ShelfBookEntry>,
        val traces: List<ShelfGroupTrace>,
    ) : ShelfGroupResult

    /**
     * 歧义未决：作者归一后仍多形、严格键不一致，策略不猜合并；条目按原文各自成组，
     * 留痕交接入层 / 后续别名批次复核。
     *
     * @param groups 安全合并簇 + 歧义各自分组的完整列表
     * @param visibleSequence 同 [Grouped.visibleSequence] 的折叠铺平口径
     * @param traces 歧义记录与其余边界留痕
     */
    data class Ambiguous(
        val groups: List<ShelfGroup>,
        val visibleSequence: List<ShelfBookEntry>,
        val traces: List<ShelfGroupTrace>,
    ) : ShelfGroupResult
}

/**
 * 书架分组与折叠纯函数策略（功能内核，零 android / 零 ui import，纯 JVM 可测）。
 *
 * 〔职责边界〕
 * - 本件只做：条目 → 分组、折叠态贴附、可见序列铺平、边界留痕；不持有折叠状态、不做排序外的
 *   视图决策、不读平台类型。排序仍由 [ShelfOrderPolicy.sort] 在接入层先完成，组内次序沿用输入。
 * - 折叠态由调用方按组键传入；两轮调用之间本件不记忆任何折叠选择。
 * - 确定性：同一输入（书目、维度、折叠集合）两次调用，分组、序列、留痕逐位一致。
 */
object ShelfGroupPolicy {

    /** 单组条目上限：超过即硬拒收；阈值集中此处，不在分支里散落魔法数。 */
    const val MAX_GROUP_SIZE: Int = 500

    /** 标签最大字数：超过即截断到本长度并留痕；截断而非拒收，保证条目不丢。 */
    const val MAX_TAG_LENGTH: Int = 32

    /** 在读组展示名。 */
    const val GROUP_READING: String = "在读"

    /** 未读组展示名。 */
    const val GROUP_UNREAD: String = "未读"

    /** 已读完组展示名。 */
    const val GROUP_FINISHED: String = "已读完"

    /** 未分组展示名。 */
    const val GROUP_UNGROUPED: String = "未分组"

    /** 平铺单组展示名。 */
    const val GROUP_NONE: String = "全部"

    /** 空书目原因：固定文案，供单测逐字断言。 */
    const val EMPTY_REASON: String = "书目表为空，无分组可产出"

    /**
     * 主入口：书目 + 分组维度 + 折叠集合 → 四态结果。
     *
     * @param books 待分组条目；调用方应先经 [ShelfOrderPolicy.sort] 排好序
     * @param basis 用户分组偏好维度
     * @param collapsed 折叠组键集合（组键见 [groupKey]）；集合外的组视为展开
     */
    fun group(
        books: List<ShelfBookEntry>,
        basis: ShelfGroupBasis,
        collapsed: Set<String> = emptySet(),
    ): ShelfGroupResult {
        if (books.isEmpty()) return ShelfGroupResult.Empty(EMPTY_REASON)

        val dirty = books.filter { it.progress < 0f }
        if (dirty.isNotEmpty()) {
            return ShelfGroupResult.Rejected(
                reason = "进度脏值：${dirty.size} 条进度为负，不可信输入被拒收",
                rejected = dirty,
                traces = dirty.map { ShelfGroupTrace.DirtyProgress(it.id, it.progress) },
            )
        }

        return when (basis) {
            ShelfGroupBasis.STATUS -> groupByStatus(books, collapsed)
            ShelfGroupBasis.AUTHOR -> groupByAuthor(books, collapsed)
            ShelfGroupBasis.TAG -> groupByTag(books, collapsed)
            ShelfGroupBasis.NONE -> groupAsNone(books, collapsed)
        }
    }

    /**
     * 字符串偏好入口：原始分组键映射到维度；无法识别时不归零降级，落入未分组并留痕。
     *
     * 为什么保留字符串入口：接入层（旧书架配置 / 本地持久化）存的是键名而非枚举；映射收口在
     * 内核一处，视觉侧不必各自写「在读 / 作者 / 标签 / 平铺」的别名表。
     */
    fun group(
        books: List<ShelfBookEntry>,
        preferenceKey: String,
        collapsed: Set<String> = emptySet(),
    ): ShelfGroupResult {
        val basis = mapPreference(preferenceKey)
        if (basis == null) {
            if (books.isEmpty()) return ShelfGroupResult.Empty(EMPTY_REASON)
            val group = ShelfGroup(
                label = ShelfGroupLabel.Ungrouped,
                entries = books,
                collapsed = groupKey(ShelfGroupLabel.Ungrouped) in collapsed,
            )
            val traces = listOf(
                ShelfGroupTrace.UnknownBasis(preferenceKey.trim(), GROUP_UNGROUPED),
            )
            return ShelfGroupResult.Grouped(
                groups = listOf(group),
                visibleSequence = flatten(group),
                collapsedCount = if (group.collapsed) 1 else 0,
                traces = traces,
            )
        }
        return group(books, basis, collapsed)
    }

    /** 组键：折叠集合与结果组对齐用的稳定字符串，确定性生成，不含随机序。 */
    fun groupKey(label: ShelfGroupLabel): String = when (label) {
        ShelfGroupLabel.Reading -> "status:reading"
        ShelfGroupLabel.Unread -> "status:unread"
        ShelfGroupLabel.Finished -> "status:finished"
        is ShelfGroupLabel.Author -> "author:${label.normalized}"
        is ShelfGroupLabel.Tag -> "tag:${label.tag}"
        ShelfGroupLabel.Flat -> "flat"
        ShelfGroupLabel.Ungrouped -> "ungrouped"
    }

    /** 组展示名：状态组 / 未分组 / 平铺组取常量；作者组取首现原文；标签组取标签原文。 */
    fun displayName(label: ShelfGroupLabel): String = when (label) {
        ShelfGroupLabel.Reading -> GROUP_READING
        ShelfGroupLabel.Unread -> GROUP_UNREAD
        ShelfGroupLabel.Finished -> GROUP_FINISHED
        is ShelfGroupLabel.Author -> label.display
        is ShelfGroupLabel.Tag -> label.tag
        ShelfGroupLabel.Flat -> GROUP_NONE
        ShelfGroupLabel.Ungrouped -> GROUP_UNGROUPED
    }

    /** 原始偏好键 → 维度；识别不了返回 null，由调用侧回落未分组并留痕。 */
    private fun mapPreference(raw: String): ShelfGroupBasis? = when (raw.trim().lowercase()) {
        "status", "状态", "在读", "未读", "已读完" -> ShelfGroupBasis.STATUS
        "author", "作者" -> ShelfGroupBasis.AUTHOR
        "tag", "标签", "自定义标签" -> ShelfGroupBasis.TAG
        "none", "无分组", "平铺", "全部" -> ShelfGroupBasis.NONE
        else -> null
    }

    /** 状态分组：在读 / 未读 / 已读完，组序固定在读优先。 */
    private fun groupByStatus(
        books: List<ShelfBookEntry>,
        collapsed: Set<String>,
    ): ShelfGroupResult {
        val buckets = LinkedHashMap<ShelfGroupLabel, MutableList<ShelfBookEntry>>()
        for (book in books) {
            val label = when {
                book.progress <= 0f -> ShelfGroupLabel.Unread
                book.progress >= 1f -> ShelfGroupLabel.Finished
                else -> ShelfGroupLabel.Reading
            }
            buckets.getOrPut(label) { mutableListOf() }.add(book)
        }
        val orderedLabels = listOf(
            ShelfGroupLabel.Reading,
            ShelfGroupLabel.Unread,
            ShelfGroupLabel.Finished,
        )
        val groups = orderedLabels.mapNotNull { label ->
            buckets[label]?.takeIf { it.isNotEmpty() }?.let { entries ->
                ShelfGroup(label, entries, groupKey(label) in collapsed)
            }
        }
        return assemble(groups, traces = emptyList(), ambiguous = false)
    }

    /** 作者分组：指纹归一后，仅大小写 / 空白差异安全合并；布局仍多形的簇判歧义，各自成组。 */
    private fun groupByAuthor(
        books: List<ShelfBookEntry>,
        collapsed: Set<String>,
    ): ShelfGroupResult {
        val traces = mutableListOf<ShelfGroupTrace>()
        val clusters = LinkedHashMap<String, MutableList<AuthorVariant>>()
        val ungrouped = mutableListOf<ShelfBookEntry>()

        for (book in books) {
            val loose = normalizeAuthor(book.author)
            if (loose.isEmpty()) {
                ungrouped.add(book)
                traces.add(ShelfGroupTrace.MissingAuthor(book.id))
                continue
            }
            val fingerprint = loose.filter { it.isLetterOrDigit() }
            clusters.getOrPut(fingerprint) { mutableListOf() }
                .add(AuthorVariant(book, loose, book.author.trim()))
        }

        val groups = mutableListOf<ShelfGroupGroup>()
        var ambiguous = false

        for ((fingerprint, variants) in clusters) {
            val looseSet = variants.map { it.loose }.toSet()
            val rawVariants = variants.map { it.raw }.distinct()
            if (looseSet.size == 1) {
                // 归一后仅大小写 / 空白差异：安全合并；多形态留痕供复核。
                val label = ShelfGroupLabel.Author(variants.first().loose, variants.first().raw)
                groups.add(ShelfGroupGroup(label, variants.map { it.book }))
                if (rawVariants.size > 1) {
                    traces.add(ShelfGroupTrace.AuthorVariantMerged(fingerprint, rawVariants))
                }
            } else {
                // 归一后布局仍多形（标点 / 写法不一致）：不猜合并；每个原始形态各自成组。
                ambiguous = true
                traces.add(ShelfGroupTrace.AuthorAmbiguity(fingerprint, rawVariants))
                variants.groupBy { it.raw }.forEach { (raw, sameRaw) ->
                    val label = ShelfGroupLabel.Author(normalizeAuthor(raw), raw)
                    groups.add(ShelfGroupGroup(label, sameRaw.map { it.book }))
                }
            }
        }

        if (ungrouped.isNotEmpty()) {
            groups.add(ShelfGroupGroup(ShelfGroupLabel.Ungrouped, ungrouped))
        }

        val sorted = orderAuthorTagGroups(groups, collapsed)
        return assemble(sorted, traces, ambiguous)
    }

    /** 标签分组：一书多标签进多组；空白标签回落未分组；超长标签截断留痕。 */
    private fun groupByTag(
        books: List<ShelfBookEntry>,
        collapsed: Set<String>,
    ): ShelfGroupResult {
        val traces = mutableListOf<ShelfGroupTrace>()
        val buckets = LinkedHashMap<String, MutableList<ShelfBookEntry>>()
        val ungrouped = mutableListOf<ShelfBookEntry>()

        for (book in books) {
            val rawTags = book.tags.map { it.trim() }.filter { it.isNotEmpty() }
            if (rawTags.isEmpty()) {
                ungrouped.add(book)
                traces.add(ShelfGroupTrace.MissingTag(book.id, book.tags.joinToString("|")))
                continue
            }
            for (raw in rawTags) {
                val (tag, trace) = normalizeTag(book.id, raw)
                trace?.let { traces.add(it) }
                buckets.getOrPut(tag) { mutableListOf() }.add(book)
            }
        }

        val groups = buckets.map { (tag, entries) ->
            ShelfGroupGroup(ShelfGroupLabel.Tag(tag), entries)
        }.toMutableList()

        if (ungrouped.isNotEmpty()) {
            groups.add(ShelfGroupGroup(ShelfGroupLabel.Ungrouped, ungrouped))
        }

        val sorted = orderAuthorTagGroups(groups, collapsed)
        return assemble(sorted, traces, ambiguous = false)
    }

    /** 平铺：全部条目进单组。 */
    private fun groupAsNone(
        books: List<ShelfBookEntry>,
        collapsed: Set<String>,
    ): ShelfGroupResult {
        val group = ShelfGroupGroup(ShelfGroupLabel.Flat, books)
        val sorted = orderAuthorTagGroups(listOf(group), collapsed)
        return assemble(sorted, traces = emptyList(), ambiguous = false)
    }

    /** 标签归一：超长截断到 [MAX_TAG_LENGTH]，返回截断后的标签与可选截断留痕。 */
    private fun normalizeTag(bookId: String, raw: String): Pair<String, ShelfGroupTrace?> {
        if (raw.length <= MAX_TAG_LENGTH) return raw to null
        val truncated = raw.take(MAX_TAG_LENGTH)
        return truncated to ShelfGroupTrace.TagTruncated(
            bookId = bookId,
            original = raw,
            truncated = truncated,
            originalLength = raw.length,
        )
    }

    /** 作者归一：去首尾空白、压缩内部空白、转小写；大小写与空白差异在此层抹平。 */
    private fun normalizeAuthor(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    /** 作者 / 标签组排序：展示名 UTF-16 代码单元序，并列按组键兜底，保证同输入两次不抖动。 */
    private fun orderAuthorTagGroups(
        groups: List<ShelfGroupGroup>,
        collapsed: Set<String>,
    ): List<ShelfGroup> = groups.sortedWith(Comparator { a, b ->
        val nameA = displayName(a.label)
        val nameB = displayName(b.label)
        val byName = compareText(nameA, nameB)
        if (byName != 0) byName else groupKey(a.label).compareTo(groupKey(b.label))
    }).map { it.toShelfGroup(collapsed) }

    /** 文本比较：先折叠空白再按 UTF-16 代码单元序比较；口径与 [ShelfOrderPolicy] 一致。 */
    private fun compareText(x: String, y: String): Int =
        x.trim().replace(Regex("\\s+"), " ").compareTo(y.trim().replace(Regex("\\s+"), " "))

    /** 组装结果：超上限拒收；否则按歧义标志落 [Ambiguous] / [Grouped]，并铺平可见序列。 */
    private fun assemble(
        groups: List<ShelfGroup>,
        traces: List<ShelfGroupTrace>,
        ambiguous: Boolean,
    ): ShelfGroupResult {
        val over = groups.firstOrNull { it.entries.size > MAX_GROUP_SIZE }
        if (over != null) {
            return ShelfGroupResult.Rejected(
                reason = "单组条目超上限：「${displayName(over.label)}」含 ${over.entries.size} 条，上限 $MAX_GROUP_SIZE",
                rejected = over.entries,
                traces = traces,
            )
        }
        val visible = groups.filterNot { it.collapsed }.flatMap { it.entries }
        val collapsedCount = groups.count { it.collapsed }
        return if (ambiguous) {
            ShelfGroupResult.Ambiguous(groups, visible, traces)
        } else {
            ShelfGroupResult.Grouped(groups, visible, collapsedCount, traces)
        }
    }

    /** 折叠铺平：组折叠时不出成员；展开时原样铺平。 */
    private fun flatten(group: ShelfGroup): List<ShelfBookEntry> =
        if (group.collapsed) emptyList() else group.entries

    /** 内部分组中间态：先攒标签与成员，折叠布尔在排序 / 组装阶段统一贴附。 */
    private data class ShelfGroupGroup(
        val label: ShelfGroupLabel,
        val entries: List<ShelfBookEntry>,
    ) {
        fun toShelfGroup(collapsed: Set<String>): ShelfGroup =
            ShelfGroup(label, entries, groupKey(label) in collapsed)
    }

    /** 作者变体中间记录：条目 + 归一松散形态 + 原始形态。 */
    private data class AuthorVariant(
        val book: ShelfBookEntry,
        val loose: String,
        val raw: String,
    )
}
