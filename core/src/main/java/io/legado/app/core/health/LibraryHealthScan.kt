package io.legado.app.core.health

/**
 * 书库数据体检：对书 / 章节 / 书签 / 进度快照做只读扫描，输出封闭问题清单。
 *
 * 为什么归 core：体检是零平台依赖的纯规则内核，只判断「数据哪里有问题」，不读时钟、
 * 不读全局状态、不回写库表，可在纯 JVM 下单测；本件不 import `android.*`、`androidx.*`
 * 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * 归并、重抓取、清表等修复动作一律归接线层，本件只出报告。
 *
 * 〔口径冻结〕
 * - 重复书：同书名（trim）+ 同作者（trim）判重复；同书名不同作者不算重复，另记
 *   「同名异作者」提示。
 * - 章节序号从 1 起算；书内缺号即报，连续缺口合并成区间（如 3-5）。
 * - 所有残缺 / 非法输入落封闭 [HealthReport] 分支：空书库、超量拒绝、id 冲突整版收口；
 *   id 空串记 [ProblemCode.MISSING_ID] 问题但不中断扫描。禁 `null` 兜底、禁静默降级、
 *   禁空白态。
 * - 纯函数、确定性：同输入两次扫描结论逐位一致；问题清单按严重级 → 问题码 → 首个 id
 *   稳定排序，单条内 id 升序去重。
 */
object LibraryHealthScan {

    /**
     * 书数上限（含本值为可扫）。
     *
     * 依据：逐条 O(N) 比对在超大库上会放大扫描成本；超过上限整版拒绝交接线层分批 /
     * 建索引，本件不在内部做近似抽样降级。阈值集中此处，调参只改这一处。
     */
    const val MAX_BOOK_COUNT: Int = 100_000

    /**
     * 单条问题最多回传的 id 个数。
     *
     * 依据：问题清单要进卡片 / 报告渲染，超长 id 列表会撑爆展示；超出部分只在
     * [Issue.totalCount] 记总数，回源由接线层按问题码再拉全量。上限集中此处。
     */
    const val MAX_IDS_PER_ISSUE: Int = 20

    /** 章节序号起始值：允许从 1 起算，小于本值的序号视为越位，缺号即报。 */
    const val CHAPTER_INDEX_BASE: Int = 1

    /**
     * 书条目快照（只读入参，本件不回写库表）。
     *
     * @param id 书唯一标识；空串落 [ProblemCode.MISSING_ID]，不中断扫描。
     * @param title 书名；空白判空书名。
     * @param author 作者；参与重复 / 同名异作者归组。
     * @param coverUrl 封面地址；空白判无封面。
     */
    data class LibraryBook(
        val id: String,
        val title: String,
        val author: String,
        val coverUrl: String,
    )

    /**
     * 章节条目快照。
     *
     * @param bookId 所属书 id。
     * @param chapterId 章节唯一标识；空串落 [ProblemCode.MISSING_ID]。
     * @param index 书内序号，从 1 起算。
     * @param title 章节标题（留痕用，体检不判空章名）。
     */
    data class BookChapter(
        val bookId: String,
        val chapterId: String,
        val index: Int,
        val title: String,
    )

    /**
     * 书签条目快照。
     *
     * @param bookmarkId 书签唯一标识；空串落 [ProblemCode.MISSING_ID]。
     * @param bookId 所属书 id；在书库中查不到即孤儿书签。
     * @param chapterId 定位章节 id；空串表示未定位到章，在章节库中查不到即孤儿书签。
     */
    data class Bookmark(
        val bookmarkId: String,
        val bookId: String,
        val chapterId: String,
    )

    /**
     * 阅读进度快照。
     *
     * @param bookId 所属书 id；空串落 [ProblemCode.MISSING_ID]。
     * @param chapterIndex 章内序号（从 1 起算）；越出书内章数即进度越界。
     * @param chapterId 定位章节 id；空串表示只记序号，非空却查不到即进度指向缺章。
     */
    data class ReadingProgress(
        val bookId: String,
        val chapterIndex: Int,
        val chapterId: String,
    )

    /** 体检输入快照：四类记录一次给齐；空集合由边界态收口。 */
    data class LibrarySnapshot(
        val books: List<LibraryBook>,
        val chapters: List<BookChapter>,
        val bookmarks: List<Bookmark>,
        val progress: List<ReadingProgress>,
    )

    /**
     * 问题严重级：阻断 > 严重 > 提示。
     *
     * 为什么分三级：接线层要先修打不开的阻断项，再清残缺数据，提示项可后处理；
     * 排序权重冻结在 [rank]，禁在分支里另写魔法序。
     */
    enum class Severity {
        /** 阻断：进度越界等会导致开书失败的问题，必须先修。 */
        BLOCKING,

        /** 严重：数据残缺或悬挂，影响正常使用。 */
        SERIOUS,

        /** 提示：可后处理的观感 / 歧义项。 */
        NOTICE;

        /** 稳定排序权重：阻断 0、严重 1、提示 2。 */
        val rank: Int get() = ordinal
    }

    /**
     * 建议动作码：只给可操作方向，本件不修数据；具体归并 / 重抓取由接线层执行。
     */
    enum class SuggestionCode {
        /** 合并同书同作者的重复条目，保留最早一项。 */
        MERGE_DUP,

        /** 同名异作者需人工消歧（改书名 / 绑作者），不可自动合并。 */
        DISAMBIGUATE,

        /** 回填书名。 */
        REPAIR_TITLE,

        /** 重新拉取章节目录。 */
        REFETCH_CHAPTERS,

        /** 清理指向已失书 / 失章的孤儿书签。 */
        REMOVE_ORPHAN_BOOKMARK,

        /** 进度越界：回退到首章或清除失效进度。 */
        RESET_PROGRESS,

        /** 按序号重定位章节，或修复失效的 chapterId。 */
        REPAIR_PROGRESS_CHAPTER,

        /** 补封面；规格允许「书名即封面」，故仅提示。 */
        RESTORE_COVER,

        /** 按序号重建章节索引，补齐 / 重排断档。 */
        REINDEX_CHAPTERS,

        /** 回填缺失主键 id。 */
        FILL_MISSING_ID,
    }

    /**
     * 问题码：八类必检项 + 同名异作者提示 + id 缺失边界项；码值冻结，接线层按码回源。
     *
     * @param severity 该码默认严重级，挂在码上避免接线层再查表。
     * @param suggestion 该码默认建议动作码。
     */
    enum class ProblemCode(
        val severity: Severity,
        val suggestion: SuggestionCode,
    ) {
        /** 重复书：同书名 + 同作者。 */
        DUP_BOOK(Severity.SERIOUS, SuggestionCode.MERGE_DUP),

        /** 同名异作者：同书名不同作者，不判重复，仅提示消歧。 */
        SAME_NAME_DIFF_AUTHOR(Severity.NOTICE, SuggestionCode.DISAMBIGUATE),

        /** 空书名：书名 trim 后为空。 */
        EMPTY_TITLE(Severity.SERIOUS, SuggestionCode.REPAIR_TITLE),

        /** 零章书：书在库中但无任何章节条目。 */
        ZERO_CHAPTER_BOOK(Severity.SERIOUS, SuggestionCode.REFETCH_CHAPTERS),

        /** 孤儿书签：所属书不存在，或定位章节不存在。 */
        ORPHAN_BOOKMARK(Severity.SERIOUS, SuggestionCode.REMOVE_ORPHAN_BOOKMARK),

        /** 进度越界：章序号小于 1 或大于书内章数。 */
        PROGRESS_OUT_OF_RANGE(Severity.BLOCKING, SuggestionCode.RESET_PROGRESS),

        /** 进度指向不存在章：所属书已失，或序号在范围内但 chapterId 对不上任何章节。 */
        PROGRESS_MISSING_CHAPTER(Severity.SERIOUS, SuggestionCode.REPAIR_PROGRESS_CHAPTER),

        /** 无封面：封面地址空白；规格允许书名即封面，故仅提示。 */
        NO_COVER(Severity.NOTICE, SuggestionCode.RESTORE_COVER),

        /** 章序号断档：书内 1..最大序号之间缺号，连续缺口合并区间。 */
        CHAPTER_INDEX_GAP(Severity.NOTICE, SuggestionCode.REINDEX_CHAPTERS),

        /** id 缺失：任一记录主键为空串；计入问题但不中断扫描。 */
        MISSING_ID(Severity.SERIOUS, SuggestionCode.FILL_MISSING_ID),
    }

    /**
     * 单条体检问题。
     *
     * @param code 问题码（携带严重级与建议动作）。
     * @param ids 涉及 id 列表，升序去重后截断到 [MAX_IDS_PER_ISSUE]。
     * @param totalCount 去重后的涉及项总数；超过截断长度时与 [ids] 长度不一致。
     * @param detail 人类可读明细（缺号区间、归组口径等）；无可读明细时为空串。
     */
    data class Issue(
        val code: ProblemCode,
        val ids: List<String>,
        val totalCount: Int,
        val detail: String,
    ) {
        /** 严重级：直接挂在码上，避免接线层再查表。 */
        val severity: Severity get() = code.severity

        /** 建议动作码：同上。 */
        val suggestion: SuggestionCode get() = code.suggestion
    }

    /**
     * 体检封闭结论：正常清单 / 空书库 / 超量拒绝 / id 冲突四态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class HealthReport {

        /** 正常扫描完成：[issues] 为稳定排序后的问题清单（空集表示体检通过）。 */
        data class Valid(val issues: List<Issue>) : HealthReport()

        /** 空书库：books 为空集合；不进入逐项扫描。 */
        data class EmptyLibrary(val reason: String) : HealthReport()

        /** 超量拒绝：书数 > [MAX_BOOK_COUNT]；交接线层分批 / 建索引，本件不抽样降级。 */
        data class Overflow(val bookCount: Int, val reason: String) : HealthReport()

        /** id 冲突：同一非空书 id 出现两次；身份无法确定，整版拒绝先清库。 */
        data class IdConflict(val conflictingIds: List<String>, val reason: String) : HealthReport()
    }

    /**
     * 对一次书库快照跑全量体检。
     *
     * 为什么暴露单入口：接线层拿快照直接出封闭结论；纯函数、确定性，同输入两次一致。
     * 分支顺序：空书库 → 超量拒绝 → id 冲突 → 逐项扫描。
     */
    fun scan(snapshot: LibrarySnapshot): HealthReport {
        val books = snapshot.books
        if (books.isEmpty()) {
            return HealthReport.EmptyLibrary(
                reason = "书库为空：books 共 0 条，不进入逐项扫描。",
            )
        }
        if (books.size > MAX_BOOK_COUNT) {
            return HealthReport.Overflow(
                bookCount = books.size,
                reason = "书数 ${books.size} 超过上限 $MAX_BOOK_COUNT，整版拒绝；请分批入库或先建索引。",
            )
        }
        val conflictingIds = books
            .map { it.id }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .filter { it.value >= 2 }
            .keys
            .sorted()
        if (conflictingIds.isNotEmpty()) {
            return HealthReport.IdConflict(
                conflictingIds = conflictingIds,
                reason = "存在重复书 id：${conflictingIds.joinToString("、")}；身份无法确定，请先清库再体检。",
            )
        }

        val issues = mutableListOf<Issue>()
        listOf(
            scanMissingId(snapshot),
            scanDuplicateBooks(books),
            scanSameNameDiffAuthor(books),
            scanEmptyTitle(books),
            scanZeroChapter(books, snapshot.chapters),
            scanOrphanBookmarks(snapshot.bookmarks, books, snapshot.chapters),
            scanNoCover(books),
            scanChapterGap(snapshot.chapters),
        ).filterNotNull().let { issues += it }
        issues += scanProgress(snapshot.progress, books, snapshot.chapters)

        return HealthReport.Valid(issues.sortedWith(ISSUE_ORDER))
    }

    /** 问题清单稳定排序：严重级 → 问题码名 → 首个 id；同输入两次顺序一致。 */
    private val ISSUE_ORDER: Comparator<Issue> = compareBy(
        { it.severity.rank },
        { it.code.name },
        { it.ids.firstOrNull() ?: "" },
    )

    /** 构造单条问题：id 升序去重，截断到 [MAX_IDS_PER_ISSUE]，总数记去重后全长。 */
    private fun buildIssue(code: ProblemCode, rawIds: List<String>, detail: String): Issue {
        val distinct = rawIds.distinct().sorted()
        return Issue(
            code = code,
            ids = distinct.take(MAX_IDS_PER_ISSUE),
            totalCount = distinct.size,
            detail = detail,
        )
    }

    /** id 缺失：四类记录主键空串；用「记录类型#序号」定位，计入问题但不中断。 */
    private fun scanMissingId(snapshot: LibrarySnapshot): Issue? {
        val locators = mutableListOf<String>()
        snapshot.books.forEachIndexed { i, b ->
            if (b.id.isBlank()) locators.add("book#${i + 1}")
        }
        snapshot.chapters.forEachIndexed { i, c ->
            if (c.chapterId.isBlank()) locators.add("chapter#${i + 1}")
        }
        snapshot.bookmarks.forEachIndexed { i, m ->
            if (m.bookmarkId.isBlank()) locators.add("bookmark#${i + 1}")
        }
        snapshot.progress.forEachIndexed { i, p ->
            if (p.bookId.isBlank()) locators.add("progress#${i + 1}")
        }
        if (locators.isEmpty()) return null
        return buildIssue(
            ProblemCode.MISSING_ID,
            locators,
            "主键为空串的记录：${locators.joinToString("、")}；请回填 id 后再入库。",
        )
    }

    /** 重复书：同书名（trim）+ 同作者（trim）归组，组内 ≥2 条即报。 */
    private fun scanDuplicateBooks(books: List<LibraryBook>): Issue? {
        val groups = books
            .filter { it.title.isNotBlank() && it.author.isNotBlank() }
            .groupBy { it.title.trim() to it.author.trim() }
            .filter { it.value.size >= 2 }
        if (groups.isEmpty()) return null
        val ids = groups.values.flatMap { it.map { b -> b.id } }
        val keys = groups.keys.joinToString("；") { (t, a) -> "《$t》/$a" }
        return buildIssue(ProblemCode.DUP_BOOK, ids, "同书名同作者重复归组：$keys。")
    }

    /** 同名异作者：同书名下 ≥2 个不同作者；不判重复，仅提示人工消歧。 */
    private fun scanSameNameDiffAuthor(books: List<LibraryBook>): Issue? {
        val groups = books
            .filter { it.title.isNotBlank() }
            .groupBy { it.title.trim() }
            .filter { entry -> entry.value.map { it.author.trim() }.distinct().size >= 2 }
        if (groups.isEmpty()) return null
        val ids = groups.values.flatMap { it.map { b -> b.id } }
        val titles = groups.keys.joinToString("、") { "《$it》" }
        return buildIssue(
            ProblemCode.SAME_NAME_DIFF_AUTHOR,
            ids,
            "同名不同作者，需人工消歧：$titles；不可自动合并。",
        )
    }

    /** 空书名：书名 trim 后为空。 */
    private fun scanEmptyTitle(books: List<LibraryBook>): Issue? {
        val hits = books.filter { it.title.isBlank() }
        if (hits.isEmpty()) return null
        return buildIssue(ProblemCode.EMPTY_TITLE, hits.map { it.id }, "书名空白的书需回填标题。")
    }

    /** 零章书：书在库中但章节列表里没有任何属于它的条目。 */
    private fun scanZeroChapter(books: List<LibraryBook>, chapters: List<BookChapter>): Issue? {
        val chapterBookIds = chapters.map { it.bookId }.toSet()
        val hits = books.filter { it.id.isNotBlank() && it.id !in chapterBookIds }
        if (hits.isEmpty()) return null
        return buildIssue(ProblemCode.ZERO_CHAPTER_BOOK, hits.map { it.id }, "无章节条目，需重新拉取目录。")
    }

    /** 孤儿书签：所属书不存在，或非空 chapterId 在章节库中查不到。 */
    private fun scanOrphanBookmarks(
        bookmarks: List<Bookmark>,
        books: List<LibraryBook>,
        chapters: List<BookChapter>,
    ): Issue? {
        val bookIds = books.map { it.id }.toSet()
        val chapterIds = chapters.map { it.chapterId }.toSet()
        val hits = bookmarks.mapIndexed { i, mark ->
            mark to mark.bookmarkId.ifBlank { "bookmark#${i + 1}" }
        }.filter { (mark, _) ->
            mark.bookId !in bookIds || (mark.chapterId.isNotBlank() && mark.chapterId !in chapterIds)
        }
        if (hits.isEmpty()) return null
        val ids = hits.map { it.second }
        return buildIssue(ProblemCode.ORPHAN_BOOKMARK, ids, "书签指向已失书或已失章，建议清理。")
    }

    /** 进度双判：越界（序号出范围）与指向缺章（序号在内但 chapterId 对不上）。 */
    private fun scanProgress(
        progress: List<ReadingProgress>,
        books: List<LibraryBook>,
        chapters: List<BookChapter>,
    ): List<Issue> {
        val bookIds = books.map { it.id }.toSet()
        val chapterCountByBook = chapters.groupBy { it.bookId }.mapValues { it.value.size }
        val chapterIdsByBook = chapters.groupBy { it.bookId }
            .mapValues { it.value.map { c -> c.chapterId }.toSet() }

        val outOfRange = mutableListOf<String>()
        val missingChapter = mutableListOf<String>()
        progress.forEachIndexed { i, entry ->
            val locator = entry.bookId.ifBlank { "progress#${i + 1}" }
            if (entry.bookId !in bookIds) {
                missingChapter.add(locator)
                return@forEachIndexed
            }
            val count = chapterCountByBook[entry.bookId] ?: 0
            if (entry.chapterIndex < CHAPTER_INDEX_BASE || entry.chapterIndex > count) {
                outOfRange.add(locator)
                return@forEachIndexed
            }
            if (entry.chapterId.isNotBlank()) {
                val owned = chapterIdsByBook[entry.bookId].orEmpty()
                if (entry.chapterId !in owned) missingChapter.add(locator)
            }
        }

        val result = mutableListOf<Issue>()
        if (outOfRange.isNotEmpty()) {
            result += buildIssue(
                ProblemCode.PROGRESS_OUT_OF_RANGE,
                outOfRange,
                "进度章序号小于 1 或大于书内章数，建议回退首章或清除失效进度。",
            )
        }
        if (missingChapter.isNotEmpty()) {
            result += buildIssue(
                ProblemCode.PROGRESS_MISSING_CHAPTER,
                missingChapter,
                "进度指向的书 / 章节不存在：书已失，或序号在范围内但 chapterId 对不上，需重定位或修复。",
            )
        }
        return result
    }

    /** 无封面：封面地址 trim 后为空；规格允许书名即封面，故仅提示。 */
    private fun scanNoCover(books: List<LibraryBook>): Issue? {
        val hits = books.filter { it.coverUrl.isBlank() }
        if (hits.isEmpty()) return null
        return buildIssue(ProblemCode.NO_COVER, hits.map { it.id }, "无封面图；规格允许书名即封面，可后补。")
    }

    /** 章序号断档：按书聚合正序号，1..最大序号内缺号合并区间后报。 */
    private fun scanChapterGap(chapters: List<BookChapter>): Issue? {
        val groups = chapters.groupBy { it.bookId }
        val gapByBook = linkedMapOf<String, List<String>>()
        for ((bookId, list) in groups) {
            val indices = list.map { it.index }.filter { it >= CHAPTER_INDEX_BASE }.distinct().sorted()
            if (indices.isEmpty()) continue
            val missing = missingRanges(indices, CHAPTER_INDEX_BASE, indices.last())
            if (missing.isNotEmpty()) gapByBook[bookId] = missing
        }
        if (gapByBook.isEmpty()) return null
        val detail = gapByBook.entries.joinToString("；") { (id, ranges) -> "$id: 缺 ${ranges.joinToString("、")}" }
        return buildIssue(ProblemCode.CHAPTER_INDEX_GAP, gapByBook.keys.toList(), detail)
    }

    /**
     * 缺号合并：在 [from]..[to] 内对照已有序号，把连续缺号压成「3」或「3-5」区间串。
     */
    private fun missingRanges(have: List<Int>, from: Int, to: Int): List<String> {
        val present = have.toSet()
        val missing = (from..to).filter { it !in present }
        if (missing.isEmpty()) return emptyList()
        val ranges = mutableListOf<String>()
        var start = missing.first()
        var prev = missing.first()
        for (n in missing.drop(1)) {
            if (n == prev + 1) {
                prev = n
            } else {
                ranges += if (start == prev) "$start" else "$start-$prev"
                start = n
                prev = n
            }
        }
        ranges += if (start == prev) "$start" else "$start-$prev"
        return ranges
    }
}
