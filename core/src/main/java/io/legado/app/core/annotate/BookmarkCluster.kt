package io.legado.app.core.annotate

import kotlin.math.abs

/**
 * 书签语义分组与聚类（纯规则内核，零平台依赖，纯 JVM 可测）。
 *
 * 〔与 W49 书签重定位的分工〕
 * - [io.legado.app.core.compute.BookmarkRelocator]（W49，`core.compute`）管「书签落在哪」：
 *   目录重排 / 章节切分之后，靠锚文本、百分比、旧标题把书签重新钉回新拓扑；它回答位置问题。
 * - 本件管「书签归成哪一组」：一本书内全部书签按章节邻近、时间邻近、名字相似三个维度做
 *   连通聚类，为每簇出代表名、成员列表、簇中心章序与时间；它不碰正文锚文本、不做拓扑重定位、
 *   不修改书签原始位置。两件同属 core，互相不引用：重定位层产出落点身份，聚类层消费书签纯数据。
 *
 * 〔与 W74 批注线程的分工〕
 * - [AnnotationThread]（W74）管「回复线程结构」：一条批注之下谁挂谁之下、谁先谁后、连发折叠，
 *   产出父子树；它区分作者、引用父标识。
 * - 本件产出扁平簇列表，不挂父子线程、不区分作者；时间口径沿用 W74：时间戳非负，同时间戳
 *   无法按时间邻近定序时落封闭边界分支，禁静默并列。
 *
 * 〔口径冻结〕
 * - 章节序号为 0 起始；同章或章差不超过 [CHAPTER_NEIGHBOR_DISTANCE] 视为章节邻近。
 * - 时间戳为毫秒级非负时间；两书签时间差不超过 [TIME_WINDOW_MILLIS] 视为同类时段。
 * - 名字相似取两书名之间长度 ≥ [KEYWORD_MIN_LENGTH] 的公共子串；纯空白名不参与相似匹配。
 * - 三维度任一成立即并入同簇（并查集连通分量）；簇数超出上限时合并最小簇，不丢任何条目。
 * - 同名书签落在不同章节时分开成簇，不按名字硬合并；在结果里标记歧义并出冲突清单。
 * - 空数据 / 章序为负 / 时间为负 / 时间戳重复 / 簇上限非正 / 名称全空均为显式封闭分支，
 *   禁 `null` 兜底、禁默认值降级、禁静默丢条目。
 */
object BookmarkCluster {

    /**
     * 章节邻近距离阈值（章）：同章或相邻两章即视为章节邻近。
     *
     * 依据：阅读场景下相邻章节常因同一事件 / 同一人物被连续标记；跨两章以上邻近性不足，
     * 另走时间 / 名字维度判断。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val CHAPTER_NEIGHBOR_DISTANCE: Int = 1

    /**
     * 时间邻近窗口（毫秒）：两书签时间差不超过此值才视为同类时段。
     *
     * 依据：一次连续阅读内的标记通常集中在半小时内；跨窗视为不同阅读批次，另走章节 / 名字
     * 维度。阈值取日常短阅读段的量级，集中此处定义。
     */
    const val TIME_WINDOW_MILLIS: Long = 30L * 60_000L

    /**
     * 关键词最短长度（字符）：短于此长度的公共子串噪声过大，不参与名字相似匹配。
     *
     * 依据：单字 / 单标点在书名里重复率极高，当相似线索的误并代价大于分组价值；两字成词
     * 才具备可辨识性。阈值与 W49 锚文本最短长度同口径。
     */
    const val KEYWORD_MIN_LENGTH: Int = 2

    /**
     * 默认簇数上限：结果簇数超出此值时，反复把最小簇并入最近簇，直到不超上限。
     *
     * 依据：列表回显时一簇一行预览，簇数过多会退化成平铺；超限走合并而非丢条目，成员始终
     * 不重不漏。阈值集中此处定义，调用方也可在入口显式传非正整数以外的上限。
     */
    const val DEFAULT_MAX_CLUSTERS: Int = 12

    /**
     * 待聚类书签（不可变纯数据；聚类函数只读它，不就地改任何字段）。
     *
     * @param id 书签唯一标识；簇内成员次序兜底键，不参与相似判定
     * @param chapterIndex 0 起始章节序号；负值为脏数据，由入口判拒
     * @param timestamp 标记时刻（毫秒时间戳，非负）；重复时间戳无法按时间邻近定序，落边界分支
     * @param name 书签名称 / 备注原文；空白为脏数据，全批皆空时落边界分支
     */
    data class BookmarkEntry(
        val id: String,
        val chapterIndex: Int,
        val timestamp: Long,
        val name: String,
    )

    /**
     * 语义簇：代表名 + 簇中心 + 成员原样列表；成员不被改写、不被丢弃。
     *
     * @param representative 簇代表名：簇内全部成员名字的最长公共子串；无公共子串时取首条名字
     * @param centerChapter 簇中心章序：成员章序的中位值（偶数取较低中位）
     * @param centerTimestamp 簇中心时间：成员时间戳的中位值（偶数取较低中位）
     * @param members 簇内原始书签，按时间 → 章序 → 标识升序排定，保证结果确定性
     * @param ambiguous true = 本簇含「同名书签落在不同章节」的歧义成员，回显时须标注待核对
     */
    data class Cluster(
        val representative: String,
        val centerChapter: Int,
        val centerTimestamp: Long,
        val members: List<BookmarkEntry>,
        val ambiguous: Boolean,
    ) {
        /** 簇内成员条数；供合并最小簇与不重不漏核对使用。 */
        val memberCount: Int get() = members.size
    }

    /**
     * 同名歧义冲突记录：同一个名字出现在两个及以上不同章节，分列不同簇并留待人工核对。
     *
     * @param name 冲突名字（trim 后原文）
     * @param chapters 该名字出现过的不同章序，升序去重
     * @param clusterRepresentatives 承载该名字的各簇代表名，按代表名字典序排定
     */
    data class NameConflict(
        val name: String,
        val chapters: List<Int>,
        val clusterRepresentatives: List<String>,
    )

    /**
     * 超限合并记录：哪一个最小簇被并入哪一个最近簇；成员原样保留在目标簇内，不丢条目。
     *
     * @param absorbed 被并入的最小簇代表名
     * @param target 承接合并的最近簇代表名
     * @param absorbedMembers 被并入簇的成员条数
     */
    data class MergeRecord(
        val absorbed: String,
        val target: String,
        val absorbedMembers: Int,
    )

    /**
     * 聚类封闭结果：已成簇 / 超限合并 / 同名歧义 / 数据不足 四态互斥，禁 `null`。
     */
    sealed interface ClusterOutcome {

        /** 本结果持有的全部簇；不足态为空表。 */
        val clusters: List<Cluster>

        /**
         * 已成簇：三维度连通分量全部归组完成，未超簇上限、无同名跨章冲突。
         */
        data class Clustered(
            override val clusters: List<Cluster>,
        ) : ClusterOutcome

        /**
         * 超限合并：连通簇数超过上限，已反复把最小簇并入最近簇；条目未丢弃，合并过程见 [merged]。
         *
         * @param merged 每次合并一条记录，按合并发生顺序排定
         * @param reason 超限与合并次数的总体说明（可直接展示给上层回显）
         */
        data class Merged(
            override val clusters: List<Cluster>,
            val merged: List<MergeRecord>,
            val reason: String,
        ) : ClusterOutcome

        /**
         * 同名歧义：相同名字落在不同章节，已分列不同簇（未按名字硬并），冲突清单见 [conflicts]。
         */
        data class Ambiguous(
            override val clusters: List<Cluster>,
            val conflicts: List<NameConflict>,
        ) : ClusterOutcome

        /**
         * 数据不足：空列表 / 章序为负 / 时间为负 / 时间戳重复 / 簇上限非正 / 名称全空；
         * 待数据补齐后可重试，不解释为「已分组」。
         */
        data class InsufficientData(
            val reason: String,
        ) : ClusterOutcome {
            override val clusters: List<Cluster> get() = emptyList()
        }
    }

    /**
     * 聚类入口：校验口径 → 三维度并查集连通 → 出代表名与簇中心 → 歧义核对 → 超限合并。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果次序一致。
     *
     * @param bookmarks 待聚类书签列表；顺序任意，入口内按确定性键重排
     * @param maxClusters 簇数上限；非正数落 [ClusterOutcome.InsufficientData]
     */
    fun cluster(
        bookmarks: List<BookmarkEntry>,
        maxClusters: Int = DEFAULT_MAX_CLUSTERS,
    ): ClusterOutcome {
        validate(bookmarks, maxClusters)?.let { return it }

        val components = buildComponents(bookmarks)
        var clusters = components.map { buildCluster(it, ambiguous = false) }

        val conflicts = detectConflicts(clusters)
        if (conflicts.isNotEmpty()) {
            // 歧义优先于超限合并：同名跨章必须分列，先把歧义标记落到簇上，合并与否留上层决策。
            val flagged = clusters.map { cluster ->
                val hit = cluster.members.any { member ->
                    conflicts.any { it.name == member.name.trim() }
                }
                cluster.copy(ambiguous = hit)
            }
            return ClusterOutcome.Ambiguous(flagged, conflicts)
        }

        if (clusters.size > maxClusters) {
            val (mergedClusters, records) = mergeToCap(clusters, maxClusters)
            return ClusterOutcome.Merged(
                clusters = mergedClusters,
                merged = records,
                reason = "簇数 ${clusters.size} 超出上限 $maxClusters，已合并最小簇 ${records.size} 次，成员条目未丢弃",
            )
        }

        return ClusterOutcome.Clustered(clusters)
    }

    /**
     * 口径校验：空列表 / 上限非正 / 章序负 / 时间负 / 时间戳重复 / 名称全空，逐条给可展示原因。
     * 返回 null 表示通过校验。
     */
    private fun validate(
        bookmarks: List<BookmarkEntry>,
        maxClusters: Int,
    ): ClusterOutcome.InsufficientData? {
        if (bookmarks.isEmpty()) {
            return ClusterOutcome.InsufficientData("书签列表为空，无对象可聚类")
        }
        if (maxClusters <= 0) {
            return ClusterOutcome.InsufficientData("簇上限 $maxClusters 非正数，无法约束结果簇数")
        }
        bookmarks.firstOrNull { it.chapterIndex < 0 }?.let {
            return ClusterOutcome.InsufficientData(
                "书签「${it.id}」章节序号为负（${it.chapterIndex}），章节口径非法",
            )
        }
        bookmarks.firstOrNull { it.timestamp < 0 }?.let {
            return ClusterOutcome.InsufficientData(
                "书签「${it.id}」时间戳为负（${it.timestamp}），时间口径非法",
            )
        }
        if (bookmarks.all { it.name.isBlank() }) {
            return ClusterOutcome.InsufficientData("全部书签名称为空，名字相似维度无凭据")
        }
        val duplicateTimestamp = bookmarks.groupingBy { it.timestamp }.eachCount()
            .entries.firstOrNull { it.value > 1 }?.key
        if (duplicateTimestamp != null) {
            return ClusterOutcome.InsufficientData(
                "时间戳 $duplicateTimestamp 重复，同刻书签无法按时间邻近定序",
            )
        }
        return null
    }

    /**
     * 三维度连通：并查集把「章节邻近 / 时间邻近 / 名字相似」任一成立的书签并入同一分量。
     * 分量按首成员的时间 → 章序 → 标识排定，保证输入乱序不改变输出簇次序。
     */
    private fun buildComponents(items: List<BookmarkEntry>): List<List<BookmarkEntry>> {
        val parent = IntArray(items.size) { it }

        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) {
                parent[root] = parent[parent[root]]
                root = parent[root]
            }
            return root
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }

        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (related(items[i], items[j])) union(i, j)
            }
        }

        val groups = items.indices.groupBy { find(it) }
        val memberOrder = compareBy<BookmarkEntry>({ it.timestamp }, { it.chapterIndex }, { it.id })
        return groups.values
            .map { indices -> indices.map { items[it] } }
            .map { members ->
                val rep = members.minWith(
                    compareBy<BookmarkEntry>({ it.timestamp }, { it.chapterIndex }, { it.id }),
                ) ?: members.first()
                rep to members
            }
            .sortedWith(
                compareBy(
                    { it.first.timestamp },
                    { it.first.chapterIndex },
                    { it.first.id },
                ),
            )
            .map { it.second }
    }

    /**
     * 两书签是否任一维度邻近：章节差 ≤ 阈值，或时间差 ≤ 窗口，或名字共享达标公共子串。
     * 例外：名字完全相同但落在不同章节，不按名字维度硬并——这是同名歧义，必须分列交
     * [detectConflicts] 标歧义，避免把两处不同位置的书签误并成一簇。
     */
    private fun related(a: BookmarkEntry, b: BookmarkEntry): Boolean {
        if (abs(a.chapterIndex - b.chapterIndex) <= CHAPTER_NEIGHBOR_DISTANCE) return true
        if (abs(a.timestamp - b.timestamp) <= TIME_WINDOW_MILLIS) return true
        val sameNameDiffChapter = a.chapterIndex != b.chapterIndex &&
            a.name.trim() == b.name.trim() && a.name.trim().isNotEmpty()
        if (sameNameDiffChapter) return false
        return shareKeyword(a.name, b.name)
    }

    /** 名字相似：两书名之间存在长度 ≥ [KEYWORD_MIN_LENGTH] 的公共子串；空白名不参与匹配。 */
    private fun shareKeyword(a: String, b: String): Boolean {
        val left = a.trim()
        val right = b.trim()
        if (left.isBlank() || right.isBlank()) return false
        return longestCommonSubstring(left, right).length >= KEYWORD_MIN_LENGTH
    }

    /** 最长公共子串（朴素 DP 思路的字符比对；书签数量级下 O(n²·m) 可接受，无平台依赖）。 */
    private fun longestCommonSubstring(a: String, b: String): String {
        if (a.isEmpty() || b.isEmpty()) return ""
        var best = ""
        for (i in a.indices) {
            for (j in b.indices) {
                var k = 0
                while (i + k < a.length && j + k < b.length && a[i + k] == b[j + k]) k++
                if (k > best.length) best = a.substring(i, i + k)
            }
        }
        return best
    }

    /** 组装一个簇：成员确定性排序，代表名 / 中心章序 / 中心时间按成员推导，不改写原文。 */
    private fun buildCluster(members: List<BookmarkEntry>, ambiguous: Boolean): Cluster {
        val sorted = members.sortedWith(
            compareBy({ it.timestamp }, { it.chapterIndex }, { it.id }),
        )
        return Cluster(
            representative = representativeOf(sorted),
            centerChapter = medianChapter(sorted),
            centerTimestamp = medianTimestamp(sorted),
            members = sorted,
            ambiguous = ambiguous,
        )
    }

    /**
     * 簇代表名：取首条名字中「在全部成员名字里都出现」的最长子串；无公共子串时回首条名字。
     * 为什么不用分词：core 内不引分词库，子串是零依赖的最稳公共词口径；首条名字兜底保证代表名
     * 永不空白。
     */
    private fun representativeOf(members: List<BookmarkEntry>): String {
        val first = members.first().name
        val firstTrimmed = first.trim()
        if (members.size == 1 || firstTrimmed.isEmpty()) return first
        val others = members.drop(1).map { it.name.trim() }
        val common = allSubstrings(firstTrimmed, KEYWORD_MIN_LENGTH)
            .filter { candidate -> others.all { it.contains(candidate) } }
        return common.maxByOrNull { it.length } ?: first
    }

    /** 枚举手串所有长度 ≥ [minLength] 的连续子串；用于公共词候选枚举。 */
    private fun allSubstrings(source: String, minLength: Int): List<String> =
        (minLength..source.length).flatMap { len -> source.windowed(len) }

    /** 簇中心章序：成员章序中位值；偶数条取较低中位，保证同输入同结果。 */
    private fun medianChapter(members: List<BookmarkEntry>): Int {
        val sorted = members.map { it.chapterIndex }.sorted()
        return sorted[(sorted.size - 1) / 2]
    }

    /** 簇中心时间：成员时间戳中位值；偶数条取较低中位。 */
    private fun medianTimestamp(members: List<BookmarkEntry>): Long {
        val sorted = members.map { it.timestamp }.sorted()
        return sorted[(sorted.size - 1) / 2]
    }

    /**
     * 同名跨章冲突核对：trim 后同名的书签落在 ≥2 个不同章序，记一条冲突；簇归属按成员反查。
     */
    private fun detectConflicts(clusters: List<Cluster>): List<NameConflict> {
        val byName = clusters.flatMap { it.members }
            .groupBy { it.name.trim() }
            .filterKeys { it.isNotEmpty() }
        return byName
            .filter { (_, members) -> members.map { it.chapterIndex }.distinct().size > 1 }
            .map { (name, members) ->
                val reps = clusters
                    .filter { cluster -> cluster.members.any { it.name.trim() == name } }
                    .map { it.representative }
                    .distinct()
                    .sorted()
                NameConflict(
                    name = name,
                    chapters = members.map { it.chapterIndex }.distinct().sorted(),
                    clusterRepresentatives = reps,
                )
            }
            .sortedBy { it.name }
    }

    /**
     * 超限合并：循环把最小簇（成员条数最少；并列按代表名字典序）并入距离最近的簇，直到簇数
     * 不超上限。距离先比章序中心差、再比时间中心差；成员原样并入目标簇，全程不丢条目。
     */
    private fun mergeToCap(
        clusters: List<Cluster>,
        cap: Int,
    ): Pair<List<Cluster>, List<MergeRecord>> {
        var current = clusters
        val records = mutableListOf<MergeRecord>()

        while (current.size > cap) {
            val absorbed = current.minWith(
                compareBy({ it.memberCount }, { it.representative }),
            )
            val target = current
                .filter { it !== absorbed }
                .minWith(
                    compareBy({ clusterDistance(it, absorbed) }, { it.representative }),
                )
            val mergedMembers = absorbed.members + target.members
            val mergedCluster = buildCluster(mergedMembers, ambiguous = false)
            records += MergeRecord(
                absorbed = absorbed.representative,
                target = target.representative,
                absorbedMembers = absorbed.memberCount,
            )
            current = current.filter { it !== absorbed && it !== target } + mergedCluster
        }

        val settled = current.sortedBy { it.representative }
        return settled to records
    }

    /** 两簇距离：章序中心差优先（放大成时间窗量级），时间中心差次之；并列由代表名兜底定序。 */
    private fun clusterDistance(a: Cluster, b: Cluster): Long {
        val chapterGap = abs(a.centerChapter - b.centerChapter).toLong()
        val timeGap = abs(a.centerTimestamp - b.centerTimestamp)
        return chapterGap * (TIME_WINDOW_MILLIS + 1L) + timeGap
    }
}
