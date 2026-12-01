package io.legado.app.help.artifact

/**
 * 名物与正文双向引用索引（纯 JVM，A 段纯新增；不做详情装配、不做检索锚生成）。
 *
 * 职责边界：W104 [ArtifactEntryAssembler] 负责把条目散落信息装成详情区块序列；本层只建
 * 「名物 ↔ 正文位置」双向映射，不装配详情块、不算相关条目、不出空态兜底文案。W66
 * [io.legado.app.core.compute.ChapterAnchorIndex] 负责章节标题 → 稳定锚的检索锚点与跨版本
 * 对齐；本层只记章序 / 段序 / 偏移这类正文内位置，不生成锚键、不做跨版本对齐。
 *
 * 两张表：名物 → 位置（[BackRefIndex.byName]，按章 / 段 / 偏移排序，同章同段首尾相接的相邻
 * 命中合并为区间）；位置 → 名物（[BackRefIndex.byChapter]，按章序取名物集合，另可段序 + 偏移精查）。
 * 增量：正文修订只按章重扫传入章，其余章切片原样保留，不全量重建。跨书隔离：索引在 bookId
 * 盖章，并入书号不一致直接拒绝。重叠：同段最长名物优先，被覆盖短名记入 overlaps，超
 * [MAX_OVERLAPS] 落 Conflicted。纯 JVM：不 import Android / Compose / ui 包；边界全部进
 * sealed 结果，禁 null 兜底、禁静默降级、禁空白态。
 */
object ArtifactBackRefIndex {

    /**
     * 重叠记录硬上限：被覆盖短名记录超出此值视为名物表口径失真，落 Conflicted 由上层先裁剪；
     * 索引层不静默截断重叠清单。阈值集中此处，分支内不散落魔法数。
     */
    const val MAX_OVERLAPS: Int = 8

    /** 单章正文输入（注入快照；本层不读文件、不抓书源、不联网）。章序 0 起始且全书唯一，段序即列表下标。 */
    data class ChapterText(
        val chapterSeq: Int,
        val paragraphs: List<String>,
    )

    /** 一处正文位置（不可变快照；半开区间 [offset, endOffset)，mergedCount 记合并进本区间的命中数）。 */
    data class BackRefLocation(
        val chapterSeq: Int,
        val paragraphSeq: Int,
        val offset: Int,
        val endOffset: Int,
        val mergedCount: Int,
    )

    /** 一条重叠留痕：最长优先裁定后短名被长名覆盖的位置；短名未进两张主表，仅留痕供消歧核对。 */
    data class OverlapRecord(
        val winner: String,
        val covered: String,
        val chapterSeq: Int,
        val paragraphSeq: Int,
        val offset: Int,
    )

    /** 索引统计快照（确定性计数，供装配层与审计层回读，不参与区间裁定）。 */
    data class IndexStats(
        val nameCount: Int,
        val hitCount: Int,
        val chapterCount: Int,
        val overlapCount: Int,
    )

    /**
     * 双向索引快照（建成后不可变，增量更新产出新快照而非就地改表）。
     *
     * @param byName 名物 → 位置表；键为 trim 后名物，值按章 / 段 / 偏移排序
     * @param byChapter 位置 → 名物表；键为章序，值为该章出现过的名物集合
     * @param overlaps 被覆盖短名留痕（按章 / 段 / 偏移排序）
     * @param paragraphLengths 章序 → 各段长度表；供偏移越界精查回读，不保留原文
     */
    data class BackRefIndex(
        val bookId: String,
        val byName: Map<String, List<BackRefLocation>>,
        val byChapter: Map<Int, Set<String>>,
        val overlaps: List<OverlapRecord>,
        val paragraphLengths: Map<Int, List<Int>>,
        val stats: IndexStats,
    )

    /** 反向查询结果：某名物在哪些章出现、总次数、首见章；chapters 去重升序，零命中首见章为 null。 */
    data class NameOccurrence(
        val name: String,
        val chapters: List<Int>,
        val totalCount: Int,
        val firstSeenChapter: Int?,
    )

    /** 索引封闭四态：建成 / 增量更新 / 冲突 / 数据不足，互斥禁 null、禁裸抛、禁静默降级。 */
    sealed interface BackRefResult {

        /** 全量建成：[index] 为完整双向快照，[stats] 与 [BackRefIndex.stats] 同源。 */
        data class Indexed(
            val index: BackRefIndex,
            val stats: IndexStats,
        ) : BackRefResult

        /** 增量更新：只重扫 [changedChapters] 所列章，其余章切片原样保留；[reason] 记更新口径。 */
        data class IncrementallyUpdated(
            val index: BackRefIndex,
            val changedChapters: List<Int>,
            val reason: String,
        ) : BackRefResult

        /** 冲突：重叠留痕超 [MAX_OVERLAPS]；[index] 为裁定到冲突前的快照，[overlaps] 为全部留痕。 */
        data class Conflicted(
            val index: BackRefIndex,
            val overlaps: List<OverlapRecord>,
            val reason: String,
        ) : BackRefResult

        /** 数据 / 参数不足：书号空、名物表空、正文空、章序越界、偏移越界、跨书混入、基底态不可并入等。 */
        data class InsufficientData(
            val reason: String,
        ) : BackRefResult
    }

    /** 名物反向查询封闭结果：命中 / 未命中，禁 null 兜底。 */
    sealed interface BackRefLookup {
        /** 命中：[occurrence] 为章清单、总次数与首见章。 */
        data class Found(val occurrence: NameOccurrence) : BackRefLookup
        /** 未命中：名物未在册或零命中；[reason] 记未命中口径。 */
        data class NotFound(val reason: String) : BackRefLookup
    }

    /** 章级位置查询封闭结果：在章 / 越界，禁 null 兜底。 */
    sealed interface ChapterNamesResult {
        /** 在章：[names] 为该章出现过的名物集合。 */
        data class Found(val chapterSeq: Int, val names: Set<String>) : ChapterNamesResult
        /** 越界：章序 / 段序 / 偏移不在索引覆盖范围内；[reason] 记越界口径。 */
        data class OutOfRange(val reason: String) : ChapterNamesResult
    }

    /**
     * 全量建索引：校验 → 逐段扫名物 → 最长优先裁定 → 相邻合并 → 四态收口。
     * 纯函数：不读时钟、不抛运行时异常、不就地改入参；同输入两次调用结果一致。
     */
    fun build(
        bookId: String,
        names: List<String>,
        chapters: List<ChapterText>,
    ): BackRefResult {
        val inspection = inspectNames(names)
        if (inspection.fatal != null) return inspection.fatal

        if (bookId.isBlank()) {
            return BackRefResult.InsufficientData("书号为空：无法建立跨书隔离的双向索引")
        }
        if (chapters.isEmpty()) {
            return BackRefResult.InsufficientData("正文为空：无章节段落可建双向引用索引")
        }
        val seqFatal = inspectChapters(chapters)
        if (seqFatal != null) return seqFatal

        val scanned = scanChapters(inspection.cleanNames, chapters)
        return assembleResult(bookId, chapters, scanned)
    }

    /**
     * 按章增量更新：只重扫传入章，其余章切片原样折进新快照，不全量重建。基底须为 Indexed 或
     * IncrementallyUpdated；冲突 / 数据不足态不可作基底。并入书号与基底不一致判跨书混入；
     * 传入章序须在基底章序集合内，越界直接拒绝，不在本层新增章位。
     */
    fun reviseChapter(
        existing: BackRefResult?,
        bookId: String,
        names: List<String>,
        revision: ChapterText,
    ): BackRefResult {
        if (existing == null) return build(bookId, names, listOf(revision))

        val base = when (existing) {
            is BackRefResult.Indexed -> existing.index
            is BackRefResult.IncrementallyUpdated -> existing.index
            is BackRefResult.Conflicted ->
                return BackRefResult.InsufficientData("既有索引处于冲突态，须先裁剪名物表重建，不可增量并入")
            is BackRefResult.InsufficientData ->
                return BackRefResult.InsufficientData("既有索引处于数据不足态（${existing.reason}），不可作为并入基底")
        }

        // 跨书混入闸：基底盖章书号与 incoming 比对，不一致拒绝，防两书同名物串表。
        if (base.bookId != bookId) {
            return BackRefResult.InsufficientData(
                "跨书混入：基底书号 ${base.bookId} 与并入书号 $bookId 不一致，同名物不得跨书串表",
            )
        }
        if (bookId.isBlank()) {
            return BackRefResult.InsufficientData("并入书号为空：无法判定跨书隔离口径")
        }
        val inspection = inspectNames(names)
        if (inspection.fatal != null) return inspection.fatal

        // 章序越界闸：按段长表判定，零命中章不在 byChapter 键内但仍是既有章，须允许重扫。
        if (revision.chapterSeq < 0 || revision.chapterSeq !in base.paragraphLengths.keys) {
            return BackRefResult.InsufficientData(
                "章序越界：待更新章序 ${revision.chapterSeq} 不在基底章序集合 ${base.paragraphLengths.keys.sorted()} 内",
            )
        }

        // 折并：先剔除基底该章全部切片，再折入重扫结果；其余章位置表 / 段长表原样保留。
        val retainedChapters = base.paragraphLengths.keys.filter { it != revision.chapterSeq }
        val scanned = scanChapters(inspection.cleanNames, listOf(revision))
        if (scanned.fatal != null) return scanned.fatal

        val mergedLocations = mutableMapOf<String, MutableList<BackRefLocation>>()
        base.byName.forEach { (name, locations) ->
            val kept = locations.filter { it.chapterSeq != revision.chapterSeq }
            if (kept.isNotEmpty()) mergedLocations[name] = kept.toMutableList()
        }
        scanned.accepted.forEach { hit ->
            mergedLocations.getOrPut(hit.name) { mutableListOf() }.add(hit.toLocation())
        }

        val mergedByChapter = mutableMapOf<Int, MutableSet<String>>()
        base.byChapter.forEach { (seq, nameSet) ->
            val kept = nameSet.filter { name ->
                base.byName[name].orEmpty().any { it.chapterSeq == seq }
            }.toMutableSet()
            if (kept.isNotEmpty()) mergedByChapter[seq] = kept
        }
        scanned.accepted.forEach { hit ->
            mergedByChapter.getOrPut(revision.chapterSeq) { mutableSetOf() }.add(hit.name)
        }

        val retainedOverlaps = base.overlaps.filter { it.chapterSeq != revision.chapterSeq }
        val mergedOverlaps = (retainedOverlaps + scanned.overlaps).sortedWith(OVERLAP_COMPARATOR)

        val mergedLengths = base.paragraphLengths.filterKeys { it != revision.chapterSeq } +
            (revision.chapterSeq to revision.paragraphs.map { it.length })

        val tableByName = mergedLocations.mapValues { (_, list) -> list.sortedWith(LOCATION_COMPARATOR) }
        val tableByChapter = mergedByChapter.mapValues { it.value.toSortedSet() }
        val conflict = conflictIfOverLimit(bookId, tableByName, tableByChapter, mergedOverlaps, mergedLengths)
        if (conflict != null) return conflict

        val index = buildIndex(bookId, tableByName, tableByChapter, mergedOverlaps, mergedLengths)
        return BackRefResult.IncrementallyUpdated(
            index = index,
            changedChapters = listOf(revision.chapterSeq),
            reason = "仅重扫第 ${revision.chapterSeq} 章，其余 ${retainedChapters.size} 章切片原样保留，未全量重建",
        )
    }

    /**
     * 反向查询：名物 trim 后与 byName 键逐字全等；不做拼音 / 繁简 / 近似归并（归一归后续消歧片）。
     * 数据不足态无可查表，落 NotFound。
     */
    fun occurrenceOf(result: BackRefResult, name: String): BackRefLookup {
        val query = name.trim()
        if (query.isEmpty()) return BackRefLookup.NotFound("查询名物为空，无法做反向查询")
        val index = indexOf(result) ?: return BackRefLookup.NotFound("索引处于数据不足态，无可查位置表")

        val locations = index.byName[query]
        if (locations.isNullOrEmpty()) {
            return BackRefLookup.NotFound("名物「$query」未在册或零命中正文")
        }
        val chapters = locations.map { it.chapterSeq }.distinct().sorted()
        return BackRefLookup.Found(
            NameOccurrence(
                name = query,
                chapters = chapters,
                totalCount = locations.sumOf { it.mergedCount },
                firstSeenChapter = chapters.firstOrNull(),
            ),
        )
    }

    /** 章级位置查询：给定章序取该章出现过的名物集合；章序越界落 OutOfRange。 */
    fun namesAtChapter(result: BackRefResult, chapterSeq: Int): ChapterNamesResult {
        val index = indexOf(result)
            ?: return ChapterNamesResult.OutOfRange("索引处于数据不足态，无可查位置表")
        if (chapterSeq < 0 || chapterSeq !in index.byChapter.keys) {
            return ChapterNamesResult.OutOfRange("章序越界：$chapterSeq 不在索引章序集合 ${index.byChapter.keys.sorted()} 内")
        }
        return ChapterNamesResult.Found(chapterSeq, index.byChapter.getValue(chapterSeq))
    }

    /** 段级偏移精查：给定章序 / 段序 / 偏移取覆盖该位置的名物集合；段序或偏移越界落 OutOfRange。偏移半开区间 [0, 段长)，等于段长视为越界。 */
    fun namesAtLocation(
        result: BackRefResult,
        chapterSeq: Int,
        paragraphSeq: Int,
        offset: Int,
    ): ChapterNamesResult {
        val index = indexOf(result)
            ?: return ChapterNamesResult.OutOfRange("索引处于数据不足态，无可查位置表")
        if (chapterSeq < 0 || chapterSeq !in index.paragraphLengths.keys) {
            return ChapterNamesResult.OutOfRange("章序越界：$chapterSeq 不在索引章序集合内")
        }
        val lengths = index.paragraphLengths.getValue(chapterSeq)
        if (paragraphSeq < 0 || paragraphSeq >= lengths.size) {
            return ChapterNamesResult.OutOfRange(
                "段序越界：章 $chapterSeq 共 ${lengths.size} 段，请求段序 $paragraphSeq",
            )
        }
        val length = lengths[paragraphSeq]
        if (offset < 0 || offset >= length) {
            return ChapterNamesResult.OutOfRange(
                "偏移越界：章 $chapterSeq 段 $paragraphSeq 长 $length，请求偏移 $offset（半开区间 [0, $length)）",
            )
        }
        // 位置 → 名物反查表：位置对象唯一归属一个名物，预扫一次避免双层遍历反查键。
        val locationToName = index.byName.flatMap { (name, locations) -> locations.map { it to name } }.toMap()
        val names = locationToName.keys.filter { loc ->
            loc.chapterSeq == chapterSeq && loc.paragraphSeq == paragraphSeq &&
                loc.offset <= offset && offset < loc.endOffset
        }.map { locationToName.getValue(it) }.toSet()
        return ChapterNamesResult.Found(chapterSeq, names)
    }

    // ---- 内部实现 ----

    /** 位置排序比较器：章序 → 段序 → 偏移 → 结束偏移，保证两次建表顺序一致。 */
    private val LOCATION_COMPARATOR = compareBy<BackRefLocation>(
        { it.chapterSeq }, { it.paragraphSeq }, { it.offset }, { it.endOffset },
    )

    /** 重叠留痕排序比较器：章序 → 段序 → 偏移 → 胜出名，确定性排序。 */
    private val OVERLAP_COMPARATOR = compareBy<OverlapRecord>(
        { it.chapterSeq }, { it.paragraphSeq }, { it.offset }, { it.winner }, { it.covered },
    )

    /** 原始命中（裁定中间产物；accepted 入表，covered 只留痕）。 */
    private data class RawHit(
        val name: String,
        val chapterSeq: Int,
        val paragraphSeq: Int,
        val offset: Int,
        val endOffset: Int,
    ) {
        /** 转索引位置；未合并命中 mergedCount 记 1。 */
        fun toLocation(mergedCount: Int = 1) =
            BackRefLocation(chapterSeq, paragraphSeq, offset, endOffset, mergedCount)
    }

    /** 扫描中间产物：入表命中、留痕重叠、致命拒绝态。 */
    private data class ScanResult(
        val accepted: List<RawHit>,
        val overlaps: List<OverlapRecord>,
        val fatal: BackRefResult.InsufficientData?,
    )

    /** 名物表校验中间产物：清洗后名物清单与致命拒绝态。 */
    private data class NameInspection(
        val cleanNames: List<String>,
        val fatal: BackRefResult.InsufficientData?,
    )

    /** 名物表闸：trim 后全空视为名物表为空整条拒绝；空白条目剔除后保留有效名并去重。 */
    private fun inspectNames(names: List<String>): NameInspection {
        val clean = names.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) {
            return NameInspection(
                cleanNames = emptyList(),
                fatal = BackRefResult.InsufficientData("名物表为空：trim 后无有效名物，无法建立双向引用索引"),
            )
        }
        return NameInspection(cleanNames = clean.distinct(), fatal = null)
    }

    /** 章序闸：负数非法；同书内章序重复属目录口径失真，整版拒绝。 */
    private fun inspectChapters(chapters: List<ChapterText>): BackRefResult.InsufficientData? {
        chapters.forEachIndexed { index, chapter ->
            if (chapter.chapterSeq < 0) {
                return BackRefResult.InsufficientData(
                    "章序越界：第 $index 章序为负（${chapter.chapterSeq}），章序不得为负",
                )
            }
        }
        val duplicate = chapters.map { it.chapterSeq }
            .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        if (duplicate.isNotEmpty()) {
            return BackRefResult.InsufficientData(
                "章序越界：章序 ${duplicate.sorted()} 在目录中重复，章序须在全书内唯一",
            )
        }
        return null
    }

    /** 逐段扫描：对每个名物做逐字子串命中，收集原始命中后交最长优先裁定。 */
    private fun scanChapters(
        names: List<String>,
        chapters: List<ChapterText>,
    ): ScanResult {
        val accepted = mutableListOf<RawHit>()
        val overlaps = mutableListOf<OverlapRecord>()

        for (chapter in chapters) {
            chapter.paragraphs.forEachIndexed { paragraphSeq, text ->
                val hits = mutableListOf<RawHit>()
                for (name in names) {
                    var cursor = text.indexOf(name)
                    while (cursor >= 0) {
                        val end = cursor + name.length
                        // 偏移越界闸：indexOf 命中理论上恒在段长内；显式守卫防上游灌入畸形名物污染两表。
                        if (cursor < 0 || end > text.length) {
                            return ScanResult(
                                accepted = emptyList(),
                                overlaps = emptyList(),
                                fatal = BackRefResult.InsufficientData(
                                    "偏移越界：章 ${chapter.chapterSeq} 段 $paragraphSeq 名物「$name」" +
                                        "区间 [$cursor, $end) 越出段长 ${text.length}",
                                ),
                            )
                        }
                        hits.add(RawHit(name, chapter.chapterSeq, paragraphSeq, cursor, end))
                        cursor = text.indexOf(name, cursor + 1)
                    }
                }
                val (winners, covered) = resolveOverlaps(chapter.chapterSeq, paragraphSeq, hits)
                accepted.addAll(winners)
                overlaps.addAll(covered)
            }
        }
        return ScanResult(accepted = accepted, overlaps = overlaps, fatal = null)
    }

    /**
     * 最长优先裁定：同段命中按名长降序、起始升序排定；长名先占区间，与已占区间完全重叠的短名
     * 判被覆盖记入留痕；部分重叠时短名未被占据的区段仍可入表，不整段丢弃。
     */
    private fun resolveOverlaps(
        chapterSeq: Int,
        paragraphSeq: Int,
        hits: List<RawHit>,
    ): Pair<List<RawHit>, List<OverlapRecord>> {
        val ordered = hits.sortedWith(
            compareByDescending<RawHit> { it.endOffset - it.offset }.thenBy { it.offset }.thenBy { it.name },
        )
        val occupied = mutableListOf<RawHit>()
        val winners = mutableListOf<RawHit>()
        val covered = mutableListOf<OverlapRecord>()

        for (hit in ordered) {
            val occupier = occupied.firstOrNull { it.offset <= hit.offset && hit.endOffset <= it.endOffset }
            if (occupier != null) {
                covered.add(
                    OverlapRecord(
                        winner = occupier.name,
                        covered = hit.name,
                        chapterSeq = chapterSeq,
                        paragraphSeq = paragraphSeq,
                        offset = hit.offset,
                    ),
                )
                continue
            }
            winners.add(hit)
            occupied.add(hit)
        }
        return winners to covered
    }

    /** 装配收口：按名物归并位置、合并同章同段相邻命中、建章级表、判重叠上限；无冲突出 Indexed，超上限出 Conflicted。 */
    private fun assembleResult(
        bookId: String,
        chapters: List<ChapterText>,
        scanned: ScanResult,
    ): BackRefResult {
        if (scanned.fatal != null) return scanned.fatal

        val byName = mutableMapOf<String, MutableList<RawHit>>()
        scanned.accepted.forEach { hit ->
            byName.getOrPut(hit.name) { mutableListOf() }.add(hit)
        }
        val mergedByName = byName.mapValues { (_, hits) ->
            mergeAdjacent(hits.sortedWith(compareBy({ it.chapterSeq }, { it.paragraphSeq }, { it.offset })))
        }
        val byChapter = mutableMapOf<Int, MutableSet<String>>()
        mergedByName.forEach { (name, locations) ->
            locations.forEach { loc ->
                byChapter.getOrPut(loc.chapterSeq) { mutableSetOf() }.add(name)
            }
        }
        val paragraphLengths = chapters.associate { it.chapterSeq to it.paragraphs.map { p -> p.length } }
        val overlaps = scanned.overlaps.sortedWith(OVERLAP_COMPARATOR)
        val tableByChapter = byChapter.mapValues { it.value.toSortedSet() }

        val conflict = conflictIfOverLimit(bookId, mergedByName, tableByChapter, overlaps, paragraphLengths)
        if (conflict != null) return conflict

        val index = buildIndex(bookId, mergedByName, tableByChapter, overlaps, paragraphLengths)
        return BackRefResult.Indexed(index = index, stats = index.stats)
    }

    /** 由两张已归并表装配不可变快照并算统计；不判冲突、不出态，供全量与增量两条路径复用。 */
    private fun buildIndex(
        bookId: String,
        byName: Map<String, List<BackRefLocation>>,
        byChapter: Map<Int, Set<String>>,
        overlaps: List<OverlapRecord>,
        paragraphLengths: Map<Int, List<Int>>,
    ): BackRefIndex {
        val stats = IndexStats(
            nameCount = byName.size,
            hitCount = byName.values.flatten().sumOf { it.mergedCount },
            chapterCount = byChapter.size,
            overlapCount = overlaps.size,
        )
        return BackRefIndex(
            bookId = bookId,
            byName = byName,
            byChapter = byChapter,
            overlaps = overlaps,
            paragraphLengths = paragraphLengths,
            stats = stats,
        )
    }

    /** 重叠上限闸：留痕数超 [MAX_OVERLAPS] 出 Conflicted（保留已建切片），否则返回 null 继续出态。 */
    private fun conflictIfOverLimit(
        bookId: String,
        byName: Map<String, List<BackRefLocation>>,
        byChapter: Map<Int, Set<String>>,
        overlaps: List<OverlapRecord>,
        paragraphLengths: Map<Int, List<Int>>,
    ): BackRefResult.Conflicted? {
        if (overlaps.size <= MAX_OVERLAPS) return null
        return BackRefResult.Conflicted(
            index = buildIndex(bookId, byName, byChapter, overlaps, paragraphLengths),
            overlaps = overlaps,
            reason = "重叠留痕 ${overlaps.size} 条超出上限 $MAX_OVERLAPS，须上层先裁剪互相嵌套的名物表",
        )
    }

    /** 相邻合并：同章同段首尾相接（前条 endOffset == 后条 offset）的命中并入同一区间，mergedCount 累加；跨段或留有间隔各自独立成条。 */
    private fun mergeAdjacent(hits: List<RawHit>): List<BackRefLocation> {
        if (hits.isEmpty()) return emptyList()
        val out = mutableListOf<BackRefLocation>()
        var cursor = hits.first()
        var count = 1
        for (next in hits.drop(1)) {
            val adjacent = cursor.chapterSeq == next.chapterSeq &&
                cursor.paragraphSeq == next.paragraphSeq &&
                cursor.endOffset == next.offset
            if (adjacent) {
                cursor = cursor.copy(endOffset = next.endOffset)
                count += 1
            } else {
                out.add(cursor.toLocation(count))
                cursor = next
                count = 1
            }
        }
        out.add(cursor.toLocation(count))
        return out
    }

    /** 提取各态下可查的索引快照；冲突态保留已建切片可查，数据不足态无可查表。 */
    private fun indexOf(result: BackRefResult): BackRefIndex? = when (result) {
        is BackRefResult.Indexed -> result.index
        is BackRefResult.IncrementallyUpdated -> result.index
        is BackRefResult.Conflicted -> result.index
        is BackRefResult.InsufficientData -> null
    }
}
