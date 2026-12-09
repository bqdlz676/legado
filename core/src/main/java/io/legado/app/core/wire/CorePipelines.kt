package io.legado.app.core.wire

import io.legado.app.core.badge.BadgeCapacity
import io.legado.app.core.badge.BadgeResult
import io.legado.app.core.badge.BookStateBadge
import io.legado.app.core.badge.BookStateSnapshot
import io.legado.app.core.dedupe.ContentFingerprint
import io.legado.app.core.dedupe.ContentFingerprint.DedupeDecision
import io.legado.app.core.dedupe.ContentFingerprint.LibraryEntry
import io.legado.app.core.export.ExportPlanner.ExportPlanResult
import io.legado.app.core.export.ExportPlanner
import io.legado.app.core.export.ExportPlanner.ChapterSource
import io.legado.app.core.health.LibraryHealthScan
import io.legado.app.core.health.LibraryHealthScan.BookChapter
import io.legado.app.core.health.LibraryHealthScan.Bookmark
import io.legado.app.core.health.LibraryHealthScan.HealthReport
import io.legado.app.core.health.LibraryHealthScan.LibrarySnapshot
import io.legado.app.core.health.LibraryHealthScan.ReadingProgress
import io.legado.app.core.importer.ChapterSplitRules
import io.legado.app.core.importer.ChapterSplitRules.Chapter
import io.legado.app.core.importer.ChapterSplitRules.SplitResult
import io.legado.app.core.sort.ShelfSortEntry
import io.legado.app.core.sort.ShelfSortPlanner
import io.legado.app.core.sort.ShelfSortRequest
import io.legado.app.core.sort.ShelfSortResult
import io.legado.app.core.zip.ArchiveImportSelector
import io.legado.app.core.zip.ArchiveImportSelector.ArchiveEntry
import io.legado.app.core.zip.ArchiveImportSelector.SelectedBook
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult

/**
 * 〔wire 内核流水线〕把已入库的纯 JVM 内核串成两条可端到端跑夹具的纯函数流水线：
 * [shelfPipeline] 体检 → 角标 → 排序；[importPipeline] 选择 → 切章 → 去重 → 导出命名。
 *
 * 〔纯度承诺〕本件不读时钟 / 随机 / 文件 / 存储、不联网；时间由入参 `now` 传入（测试侧
 * 用 `core/port/PortFakes.kt` 的 `ScriptedClock` 喂固定脚本）；不反向依赖平台层与 ui 层。
 * 上游 sealed 结论全分支穷尽处理；任一步异常（防御性收口，上游内核 KDoc 均声明纯函数
 * 不抛运行时异常）一律转 [StepOutcome.Fault]，流水线不中断、不出 `null`。跨件对接的
 * 适配函数全部独立公开、可单测，缝编号见各适配器。
 */
object CorePipelines {

    // ─────────────────────────── 一、书架流水线 ───────────────────────────

    /**
     * 书架编排入参：一条记录携带体检 / 角标 / 排序三步切片。
     * 〔缝 S1〕上游三件各持独立快照类型，本记录只打包、不复制计算口径；装配见
     * [toHealthSnapshot]，切片见 [toSortEntry]。
     */
    data class ShelfWireRecord(
        val healthBook: LibraryHealthScan.LibraryBook,
        val state: BookStateSnapshot,
        val sortEntry: ShelfSortEntry,
    )

    /** 书架流水线输入：三步切片记录 + 体检其余三类记录 + 排序请求 + 角标容量与覆盖文案 + 时刻。 */
    data class ShelfPipelineInput(
        val records: List<ShelfWireRecord>,
        val chapters: List<BookChapter>,
        val bookmarks: List<Bookmark>,
        val progress: List<ReadingProgress>,
        val sortRequest: ShelfSortRequest,
        val badgeCapacity: BadgeCapacity,
        val badgeTextOverrides: Map<String, String> = emptyMap(),
        /** 当前时刻（epoch 毫秒）；调用方从时钟端口取好后传入，本件不读系统时钟。 */
        val now: Long,
    )

    /** 单条书的角标裁决留痕：记录 id + 该步封闭结论（正常结论或故障收口）。 */
    data class BookVerdict(val recordId: String, val badge: StepOutcome<BadgeResult>)

    /** 书架流水线单一结果对象：三步中间结论原样保留，外加可显示描述。 */
    data class ShelfPipelineOutcome(
        val health: StepOutcome<HealthReport>,
        val badgeByBook: List<BookVerdict>,
        val sort: StepOutcome<ShelfSortResult>,
        val display: ShelfDisplay,
    )

    /** 书架可显示描述封闭集合：空但可显示 / 阻断态仍给中文短句，不造占位书、不出 `null`。 */
    sealed interface ShelfDisplay {
        /** 正常排序列表：每条携带排序条目与角标结论（可能是故障收口，不替换成合成角标）。 */
        data class Displayed(val books: List<DisplayedBook>) : ShelfDisplay
        /** 空书架：体检空库或排序空架；给可展示的空态描述。 */
        data class Empty(val summary: String) : ShelfDisplay
        /** 阻断态：上游超量 / id 冲突 / 键非法 / 步骤异常等；保留上游事实与原因短句。 */
        data class Blocked(val summary: String, val fault: StepOutcome.Fault?) : ShelfDisplay
    }

    /** 排序后的单条书：排序条目 + 角标步骤结论。 */
    data class DisplayedBook(val entry: ShelfSortEntry, val badge: StepOutcome<BadgeResult>)

    /**
     * 跑书架流水线：体检 → 逐书角标裁决 → 排序，逐步收口不中断。体检阻断态下，角标与
     * 排序仍在空 / 残缺输入上跑完，结果对象每一步都有可回源结论。
     */
    fun shelfPipeline(input: ShelfPipelineInput): ShelfPipelineOutcome {
        val health = runStep(WireStep.HEALTH_SCAN) { LibraryHealthScan.scan(toHealthSnapshot(input)) }

        val badgeByBook = input.records.map { record ->
            val verdict = runStep(WireStep.BADGE_ADJUDICATE) {
                BookStateBadge.adjudicate(
                    state = record.state,
                    now = input.now,
                    capacity = input.badgeCapacity,
                    textOverrides = input.badgeTextOverrides,
                )
            }
            BookVerdict(record.healthBook.id, verdict)
        }

        val sort = runStep(WireStep.SORT_PLAN) {
            ShelfSortPlanner.plan(input.records.map { toSortEntry(it) }, input.sortRequest)
        }

        return ShelfPipelineOutcome(health, badgeByBook, sort, resolveShelfDisplay(health, sort, badgeByBook))
    }

    /** 〔缝 S1〕体检快照装配：记录包的书条目与其余三类记录打包成上游 [LibrarySnapshot]，可单独单测。 */
    fun toHealthSnapshot(input: ShelfPipelineInput): LibrarySnapshot = LibrarySnapshot(
        books = input.records.map { it.healthBook },
        chapters = input.chapters,
        bookmarks = input.bookmarks,
        progress = input.progress,
    )

    /** 〔缝 S2〕排序条目切片：记录包到上游 [ShelfSortEntry] 的纯透传映射，不改字段口径。 */
    fun toSortEntry(record: ShelfWireRecord): ShelfSortEntry = record.sortEntry

    /** 书架描述收口：按体检 → 排序上游 sealed 分支穷尽映射；故障优先于空态展示。 */
    private fun resolveShelfDisplay(
        health: StepOutcome<HealthReport>,
        sort: StepOutcome<ShelfSortResult>,
        badges: List<BookVerdict>,
    ): ShelfDisplay {
        (health as? StepOutcome.Fault)?.let {
            return ShelfDisplay.Blocked("体检步骤异常，未产出可排序书库：${it.message}", it)
        }
        when (val report = (health as StepOutcome.Ok).value) {
            is HealthReport.EmptyLibrary -> return ShelfDisplay.Empty("书库为空：没有可展示的书籍。")
            is HealthReport.Overflow ->
                return ShelfDisplay.Blocked("书数超过体检上限，整版未展开：${report.reason}", null)
            is HealthReport.IdConflict ->
                return ShelfDisplay.Blocked("存在重复书 id，身份无法确定：${report.reason}", null)
            is HealthReport.Valid -> Unit
        }

        (sort as? StepOutcome.Fault)?.let {
            return ShelfDisplay.Blocked("排序步骤异常：${it.message}", it)
        }
        when (val result = (sort as StepOutcome.Ok).value) {
            ShelfSortResult.EmptyShelf -> return ShelfDisplay.Empty("书架为空：没有可排序的书籍。")
            is ShelfSortResult.InvalidKey -> return ShelfDisplay.Blocked("排序键非法：${result.reason}", null)
            is ShelfSortResult.DuplicateKey ->
                return ShelfDisplay.Blocked("主次排序键重复：${result.primary} 与 ${result.secondary}", null)
            is ShelfSortResult.DuplicateManualOrder ->
                return ShelfDisplay.Blocked("手序重复：序号 ${result.manualOrder} 被 ${result.ids.size} 条共用", null)
            ShelfSortResult.PinnedInvalid -> return ShelfDisplay.Blocked("置顶标记非法（占位态）。", null)
            is ShelfSortResult.Sorted -> {
                val badgeMap = badges.associate { it.recordId to it.badge }
                val books = result.books.map { entry ->
                    DisplayedBook(entry, badgeMap[entry.id] ?: StepOutcome.Fault(
                        WireStep.BADGE_ADJUDICATE, "排序条目在角标留痕中找不到对应记录：${entry.id}",
                    ))
                }
                return ShelfDisplay.Displayed(books)
            }
        }
    }

    // ─────────────────────────── 二、导入流水线 ───────────────────────────

    /**
     * 导入编排入参：条目元数据 + 该条目全文本（切章用）。
     * 〔缝 S3〕选择器只留元数据、不读解压字节；正文由接线层配齐，流水线自身不碰文件端口。
     */
    data class ImportWireRecord(val entry: ArchiveEntry, val bodyText: String)

    /** 导入流水线输入：编排记录 + 去重初始章节库 + 导出模式与书名 + 切段参数。 */
    data class ImportPipelineInput(
        val records: List<ImportWireRecord>,
        val initialLibrary: List<LibraryEntry> = emptyList(),
        val exportMode: ExportPlanner.ExportMode,
        val bookTitle: String,
        val step: Int = 1,
        val charThreshold: Int = 0,
    )

    /** 单条入选书的切章留痕：书名 / 展示名 / 全文本 + 切章步骤结论。 */
    data class ChapterSplitVerdict(
        val bookName: String,
        val displayName: String,
        val bodyText: String,
        val split: StepOutcome<SplitResult>,
    )

    /** 单章去重留痕：章名 + 去重结论 + 是否进入导出候选。 */
    data class ChapterDedupeVerdict(
        val bookName: String,
        val chapterTitle: String,
        val decision: StepOutcome<DedupeDecision>,
        val accepted: Boolean,
    )

    /** 被丢弃候选留痕：候选标识 + 丢弃步骤 + 原因短句，供接线层回源核对取舍。 */
    data class DroppedCandidate(val candidate: String, val stage: WireStep, val reason: String)

    /** 导入流水线单一结果对象：四步中间结论 + 丢弃清单 + 可显示描述。 */
    data class ImportPipelineOutcome(
        val select: StepOutcome<SelectResult>,
        val splits: List<ChapterSplitVerdict>,
        val dedupe: List<ChapterDedupeVerdict>,
        val export: StepOutcome<ExportPlanResult>,
        val dropped: List<DroppedCandidate>,
        val display: ImportDisplay,
    )

    /** 导入可显示描述封闭集合：已规划段列表 / 空 / 阻断三态，不抛异常、不出 `null`。 */
    sealed interface ImportDisplay {
        /** 规划成功：段列表来自上游 [ExportPlanResult.Planned]，次序与文件名原样透传。 */
        data class Planned(val segments: List<ExportPlanner.PlanSegment>) : ImportDisplay
        /** 无可导出内容：零候选 / 零章 / 全部被去重掉；给空态描述。 */
        data class Empty(val summary: String) : ImportDisplay
        /** 阻断态：书名缺失 / 参数非法 / 步骤异常；保留上游事实与原因短句。 */
        data class Blocked(val summary: String, val fault: StepOutcome.Fault?) : ImportDisplay
    }

    /**
     * 跑导入流水线：选择 → 逐书切章 → 逐章去重（新章入累积库）→ 导出命名，逐步收口。
     * 去重库在流水线内累积：初始库 + 已判 [DedupeDecision.NewChapter] 的新章；重复 /
     * 近重复 / 过短 / 无正文 / 库异常各态全部进 [ImportPipelineOutcome.dropped]，不静默丢弃。
     */
    fun importPipeline(input: ImportPipelineInput): ImportPipelineOutcome {
        val select = runStep(WireStep.IMPORT_SELECT) {
            ArchiveImportSelector.select(input.records.map { it.entry })
        }

        val recordByEntry = input.records.associateBy { it.entry.name }
        val splits = selectedBooksOf(select).map { book ->
            val record = recordByEntry[book.name]
            val verdict = if (record == null) {
                StepOutcome.Fault(WireStep.CHAPTER_SPLIT, "入选条目在编排记录中找不到对应正文：${book.name}")
            } else {
                runStep(WireStep.CHAPTER_SPLIT) { ChapterSplitRules.split(record.bodyText) }
            }
            ChapterSplitVerdict(book.name, book.displayName, record?.bodyText ?: "", verdict)
        }

        val library = mutableListOf<LibraryEntry>()
        library += input.initialLibrary
        val dedupe = mutableListOf<ChapterDedupeVerdict>()
        val acceptedSources = mutableListOf<ChapterSource>()
        val dropped = mutableListOf<DroppedCandidate>()
        dropped += collectSelectDropped(select)

        splits.forEach { verdict ->
            val splitFault = verdict.split as? StepOutcome.Fault
            if (splitFault != null) {
                dropped += DroppedCandidate(verdict.displayName, WireStep.CHAPTER_SPLIT, splitFault.message)
                return@forEach
            }
            when (val split = (verdict.split as StepOutcome.Ok).value) {
                is SplitResult.Split -> split.chapters.forEachIndexed { index, chapter ->
                    val body = extractChapterBody(verdict.bodyText, chapter)
                    val decision = runStep(WireStep.DEDUPE) { ContentFingerprint.dedupe(body, library) }
                    acceptOrDrop(verdict, chapter, index, body, decision, library, acceptedSources, dedupe, dropped)
                }
                is SplitResult.EmptyText ->
                    dropped += DroppedCandidate(verdict.displayName, WireStep.CHAPTER_SPLIT, "正文为空，无可切章节")
                is SplitResult.Unrecognized ->
                    dropped += DroppedCandidate(verdict.displayName, WireStep.CHAPTER_SPLIT, split.reason)
                is SplitResult.OverflowRejected ->
                    dropped += DroppedCandidate(verdict.displayName, WireStep.CHAPTER_SPLIT, split.reason)
            }
        }

        val export = runStep(WireStep.EXPORT_PLAN) {
            ExportPlanner.plan(input.exportMode, input.bookTitle, acceptedSources, input.step, input.charThreshold)
        }

        return ImportPipelineOutcome(select, splits, dedupe, export, dropped, resolveImportDisplay(export))
    }

    /** 单章去重分流：新增入累积库并进导出候选；其余各态留痕丢弃，原因取自上游结论。 */
    private fun acceptOrDrop(
        verdict: ChapterSplitVerdict,
        chapter: Chapter,
        chapterIndex: Int,
        body: String,
        decision: StepOutcome<DedupeDecision>,
        library: MutableList<LibraryEntry>,
        acceptedSources: MutableList<ChapterSource>,
        dedupe: MutableList<ChapterDedupeVerdict>,
        dropped: MutableList<DroppedCandidate>,
    ) {
        val chapterKey = "${verdict.bookName}#${chapterIndex + 1}"
        val decisionFault = decision as? StepOutcome.Fault
        if (decisionFault != null) {
            dedupe += ChapterDedupeVerdict(verdict.bookName, chapter.title, decision, accepted = false)
            dropped += DroppedCandidate(chapterKey, WireStep.DEDUPE, decisionFault.message)
            return
        }
        when (val d = (decision as StepOutcome.Ok).value) {
            is DedupeDecision.NewChapter -> {
                library += LibraryEntry(chapterKey, body)
                acceptedSources += ChapterSource(chapter.title, chapter.bodyCharCount)
                dedupe += ChapterDedupeVerdict(verdict.bookName, chapter.title, decision, accepted = true)
            }
            is DedupeDecision.ExactDuplicate -> {
                dedupe += ChapterDedupeVerdict(verdict.bookName, chapter.title, decision, accepted = false)
                dropped += DroppedCandidate(chapterKey, WireStep.DEDUPE, "完全重复 ${d.match.retainedId}（汉明距离 ${d.match.hammingDistance}）")
            }
            is DedupeDecision.NearDuplicate -> {
                dedupe += ChapterDedupeVerdict(verdict.bookName, chapter.title, decision, accepted = false)
                dropped += DroppedCandidate(chapterKey, WireStep.DEDUPE, "近重复 ${d.match.retainedId}（汉明距离 ${d.match.hammingDistance}）")
            }
            is DedupeDecision.TooShort -> recordDrop(verdict, chapter, chapterKey, decision, dedupe, dropped, d.reason)
            is DedupeDecision.NoBody -> recordDrop(verdict, chapter, chapterKey, decision, dedupe, dropped, d.reason)
            is DedupeDecision.LibraryOverflow -> recordDrop(verdict, chapter, chapterKey, decision, dedupe, dropped, d.reason)
            is DedupeDecision.DuplicateLibraryId -> recordDrop(verdict, chapter, chapterKey, decision, dedupe, dropped, d.reason)
        }
    }

    /** 去重丢弃留痕收口：结论入 dedupe 清单，原因进 dropped 清单。 */
    private fun recordDrop(
        verdict: ChapterSplitVerdict,
        chapter: Chapter,
        chapterKey: String,
        decision: StepOutcome<DedupeDecision>,
        dedupe: MutableList<ChapterDedupeVerdict>,
        dropped: MutableList<DroppedCandidate>,
        reason: String,
    ) {
        dedupe += ChapterDedupeVerdict(verdict.bookName, chapter.title, decision, accepted = false)
        dropped += DroppedCandidate(chapterKey, WireStep.DEDUPE, reason)
    }

    /** 从选择结论各分支取入选书籍；空包 / 超量 / 无可导入分支均返回空列表，不造占位书。 */
    private fun selectedBooksOf(select: StepOutcome<SelectResult>): List<SelectedBook> {
        val result = (select as? StepOutcome.Ok)?.value ?: return emptyList()
        return when (result) {
            is SelectResult.Importable -> result.books
            is SelectResult.ContainsUnsafe -> result.books
            is SelectResult.MissingName -> result.books
            is SelectResult.NoImportable -> emptyList()
            SelectResult.EmptyPackage -> emptyList()
            is SelectResult.OverflowRejected -> emptyList()
        }
    }

    /** 选择步丢弃清单：同名被顶 / 不安全 / 类型不支持三类，逐条带原因留痕。 */
    private fun collectSelectDropped(select: StepOutcome<SelectResult>): List<DroppedCandidate> {
        val result = (select as? StepOutcome.Ok)?.value ?: return emptyList()
        return when (result) {
            is SelectResult.Importable -> selectDroppedOf(result.superseded, result.unsafe, result.unsupportedNames)
            is SelectResult.ContainsUnsafe -> selectDroppedOf(result.superseded, result.unsafe, result.unsupportedNames)
            is SelectResult.MissingName -> selectDroppedOf(result.superseded, result.unsafe, result.unsupportedNames)
            is SelectResult.NoImportable ->
                result.unsafe.map { DroppedCandidate(it.name, WireStep.IMPORT_SELECT, it.reasons.joinToString("、") { r -> r.label }) } +
                    result.unsupportedNames.map { DroppedCandidate(it, WireStep.IMPORT_SELECT, "类型不支持或为目录条目") }
            SelectResult.EmptyPackage -> emptyList()
            is SelectResult.OverflowRejected ->
                listOf(DroppedCandidate("<整包>", WireStep.IMPORT_SELECT, result.reason))
        }
    }

    /** 选择步丢弃项拼装：被顶 / 不安全 / 不支持三桶合并，次序保持上游原始次序。 */
    private fun selectDroppedOf(
        superseded: List<ArchiveImportSelector.SupersededEntry>,
        unsafe: List<ArchiveImportSelector.UnsafeEntry>,
        unsupportedNames: List<String>,
    ): List<DroppedCandidate> {
        val out = mutableListOf<DroppedCandidate>()
        out += superseded.map { DroppedCandidate(it.name, WireStep.IMPORT_SELECT, "同名被顶，保留 ${it.keptName}") }
        out += unsafe.map { DroppedCandidate(it.name, WireStep.IMPORT_SELECT, it.reasons.joinToString("、") { r -> r.label }) }
        out += unsupportedNames.map { DroppedCandidate(it, WireStep.IMPORT_SELECT, "类型不支持或为目录条目") }
        return out
    }

    /** 导入描述收口：按导出上游 sealed 分支穷尽映射；空章节与书名缺失各有独立态。 */
    private fun resolveImportDisplay(export: StepOutcome<ExportPlanResult>): ImportDisplay {
        (export as? StepOutcome.Fault)?.let { return ImportDisplay.Blocked("导出规划步骤异常：${it.message}", it) }
        return when (val plan = (export as StepOutcome.Ok).value) {
            is ExportPlanResult.Planned -> ImportDisplay.Planned(plan.segments)
            is ExportPlanResult.EmptyChapters -> ImportDisplay.Empty(plan.reason)
            is ExportPlanResult.MissingBookTitle -> ImportDisplay.Blocked(plan.reason, null)
            is ExportPlanResult.InvalidStep -> ImportDisplay.Blocked(plan.reason, null)
            is ExportPlanResult.InvalidThreshold -> ImportDisplay.Blocked(plan.reason, null)
            is ExportPlanResult.InvalidMode -> ImportDisplay.Blocked(plan.reason, null)
            is ExportPlanResult.OverflowRejected -> ImportDisplay.Blocked(plan.reason, null)
        }
    }

    /**
     * 〔缝 S4〕章正文重建：上游 [Chapter] 只给行区间、不返正文串；本适配器按与切章内核
     * 同一换行口径（`\r\n` / `\r` / `\n`）从原文取章正文行并去首尾空白，供去重比对。
     * 区间越界行号自动跳过，不抛异常；独立成函数可单独单测。
     */
    fun extractChapterBody(text: String, chapter: Chapter): String {
        val lines = LINE_SPLIT_REGEX.split(text)
        return ((chapter.startLine + 1)..chapter.endLine)
            .filter { it in lines.indices }
            .joinToString("\n") { lines[it] }
            .trim()
    }

    /** 换行口径与 [ChapterSplitRules] 内置规则保持一致；私有常量，不在分支里另立口径。 */
    private val LINE_SPLIT_REGEX = Regex("\r\n|\r|\n")

    /** 单步执行包装：`try/catch` 兜底任何 [Throwable]；正常结论包 [StepOutcome.Ok]。 */
    private inline fun <T> runStep(step: WireStep, block: () -> T): StepOutcome<T> =
        try {
            StepOutcome.Ok(block())
        } catch (t: Throwable) {
            StepOutcome.Fault(step, t.message ?: t.javaClass.simpleName)
        }
}

/** 流水线步骤标识：故障留痕与丢弃清单按此定位是哪一步出的问题。 */
enum class WireStep {
    HEALTH_SCAN, // 书库体检步
    BADGE_ADJUDICATE, // 角标裁决步
    SORT_PLAN, // 书架排序步
    IMPORT_SELECT, // 压缩包选择步
    CHAPTER_SPLIT, // 切章步
    DEDUPE, // 内容指纹去重步
    EXPORT_PLAN, // 导出命名步
    WITNESS_JUDGE, // 异象见证判定步（W256）
    DIRECTOR_PLAN, // 异象演出编排步（W253）
    WIRE_ADJUDICATE, // 异象接线仲裁步（W301）
}

/**
 * 一步执行结论封闭集合：上游 sealed 结论原样包进 [Ok]；[Fault] 是防御性收口（上游内核
 * KDoc 均声明纯函数不抛运行时异常），异常类型与消息留痕，流水线不中断。
 */
sealed interface StepOutcome<out T> {
    /** 步骤正常产出上游结论。 */
    data class Ok<T>(val value: T) : StepOutcome<T>
    /** 步骤被异常收口：[step] 定位步骤，[message] 为异常消息或类名。 */
    data class Fault(val step: WireStep, val message: String) : StepOutcome<Nothing>
}
