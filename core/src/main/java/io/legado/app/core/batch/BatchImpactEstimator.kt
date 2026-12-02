package io.legado.app.core.batch

/**
 * 书库批量操作（删除 / 移出书架 / 清空分组）的「影响面预估」纯规则内核。
 *
 * 为什么归 core：预估只是把待操作条目翻译成确认弹窗能用的计数、不可恢复项清单、
 * 提示级别与跳过原因，不读时钟、不读网络、不做任何实际删除或写入，可在纯 JVM 下单测；
 * 本件不依赖平台包、不反向引用视觉层 ui 包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。真正落库删改归接线层，本件只出预演结论。
 *
 * 〔口径冻结〕
 * - 时长汇总：阅读秒数逐项饱和累加（溢出钳到 [Long.MAX_VALUE]，不抛异常、不取模）；
 *   展示分钟按「向上取整」换算：`分钟 = 秒数 / 60 整除 + 有余数则加 1`，同样饱和钳顶。
 * - 正在读的书不进不可恢复清单，单独落 [ImpactSummary.activeReadingBooks] 提示位；
 *   级别至少升到 [PromptLevel.STRONG_WARN]。
 * - 已读完的书不被单独剔除：删除操作下其批注 / 书签 / 阅读统计照常计入影响面。
 * - 重复 id：同一非空 id 第二次及以后出现，进 [ImpactSummary.skipped]（原因
 *   [SkipReason.DUPLICATE_ID]），计数只认首次出现的条目；空串 id 进
 *   [SkipReason.BLANK_ID]，不计入影响面。
 * - 空集合是合法输入，但落 [EstimateResult.EmptySelection]，不产出可执行的弹窗数据源。
 * - 操作语义：[BatchOperation.DELETE] 连书、批注、书签、阅读统计一并清除；
 *   [BatchOperation.REMOVE_FROM_SHELF] 仅离开书架，附件与统计保留（对应计数为 0）；
 *   [BatchOperation.CLEAR_GROUP] 仅改组归属，书与附件保留，影响面只统计被清空的分组数。
 * - 纯函数、确定性：同输入两次结论逐位一致；清单按稳定序排列，同输入两次顺序一致。
 */
object BatchImpactEstimator {

    /**
     * 批量操作类型。
     *
     * 为什么枚举化：三类操作对附件 / 统计 / 分组的处置不同，用枚举而非裸字符串，
     * 拼错在编译期暴露，避免接线层传别名导致计数口径漂移。
     */
    enum class BatchOperation {
        /** 删除：书本体、批注、书签、阅读统计一并清除；仅存一份的本地文件不可恢复。 */
        DELETE,

        /** 移出书架：书离开书架，批注 / 书签 / 阅读统计保留，本地文件不动。 */
        REMOVE_FROM_SHELF,

        /** 清空分组：组内书移出该分组，书本体与附件全保留；分组将被清空。 */
        CLEAR_GROUP,
    }

    /**
     * 跳过原因：条目未计入影响面的封闭分类，穷尽无遗漏。
     *
     * @param rank 稳定排序权重：空 id 0、重复 id 1、不在书架 2、不在分组 3。
     */
    enum class SkipReason(val rank: Int) {
        /** id 为空串：身份不存在，无法定位，不计入影响面。 */
        BLANK_ID(0),

        /** 重复 id：同 id 首次已计入，后续条目跳过，计数不翻倍。 */
        DUPLICATE_ID(1),

        /** 移出书架操作下该书本就不在书架：操作对它无影响。 */
        NOT_ON_SHELF(2),

        /** 清空分组操作下该书没有所属分组：无组可清。 */
        NOT_IN_GROUP(3),
    }

    /**
     * 提示级别：普通确认 / 强提醒 / 禁止直接执行，权重冻结在 [rank]，禁分支内另写魔法序。
     */
    enum class PromptLevel(val rank: Int) {
        /** 普通确认：无不可恢复项、无在读书，一次确认即可执行。 */
        CONFIRM(0),

        /** 强提醒：含部分不可恢复项或在读书，需二次确认。 */
        STRONG_WARN(1),

        /** 禁止直接执行：有效条目全部为不可恢复项，必须逐本确认或先备份。 */
        BLOCKED(2);

        /** 取两者中更高一级；级别只升不降。 */
        fun raise(other: PromptLevel): PromptLevel =
            if (other.rank > this.rank) other else this
    }

    /**
     * 待操作书条目快照（只读入参，本件不回写库表）。
     *
     * @param id 书唯一标识；空串落 [SkipReason.BLANK_ID]。
     * @param onShelf 是否在书架上；移出书架操作下为 false 的条目跳过。
     * @param annotationCount 批注条数；负值按 0 兜底（防御性，不抛异常）。
     * @param bookmarkCount 书签条数；负值按 0 兜底。
     * @param readSeconds 阅读时长秒；负值按 0 兜底，累加走饱和加法。
     * @param localFile 是否本地文件。
     * @param uniqueLocalCopy 本地文件是否唯一副本；仅 [localFile] 为 true 时有意义。
     * @param reading 是否正在读；单独进在读提示位。
     * @param finished 是否已读完；不参与剔除，删除时附件与统计照常计入。
     * @param groupId 所属分组标识；空白表示未分组，清空分组操作下未分组条目跳过。
     */
    data class BookImpact(
        val id: String,
        val onShelf: Boolean,
        val annotationCount: Int,
        val bookmarkCount: Int,
        val readSeconds: Long,
        val localFile: Boolean,
        val uniqueLocalCopy: Boolean,
        val reading: Boolean,
        val finished: Boolean,
        val groupId: String?,
    )

    /**
     * 不可恢复项：删除后无法从本端找回的书，必须从计数里单独拎出给强制提示位。
     *
     * @param bookId 书 id（升序排列）。
     * @param detail 人类可读明细（为何不可恢复）。
     */
    data class UnrecoverableItem(
        val bookId: String,
        val detail: String,
    )

    /**
     * 被跳过的书：未计入影响面，带原因与明细留痕，可回源核对。
     *
     * @param bookId 书 id；空 id 时用入参序号定位（`book#N`）。
     * @param reason 跳过原因分类。
     * @param detail 人类可读明细。
     */
    data class SkippedBook(
        val bookId: String,
        val reason: SkipReason,
        val detail: String,
    )

    /**
     * 影响面汇总：可直接当确认弹窗的数据源。
     *
     * @param bookCount 计入影响的去重书数。
     * @param annotationCount 将被清除的批注条数（仅删除操作非 0）。
     * @param bookmarkCount 将被清除的书签条数（仅删除操作非 0）。
     * @param readSecondsTotal 阅读时长合计秒（饱和累加；仅删除操作非 0）。
     * @param readMinutesTotal 阅读时长合计分钟（向上取整，饱和钳顶）。
     * @param affectedGroupCount 将被清空的分组个数（仅清空分组操作非 0）。
     * @param unrecoverable 不可恢复项清单（升序）；不混在计数里。
     * @param activeReadingBooks 正在读的书 id 清单（升序），单独提示位。
     * @param skipped 被跳过的书与原因（按原因权重 → id 稳定排序）。
     * @param level 提示级别。
     * @param notes 人类可读留痕条目（口径说明、兜底处置等）。
     */
    data class ImpactSummary(
        val bookCount: Int,
        val annotationCount: Int,
        val bookmarkCount: Int,
        val readSecondsTotal: Long,
        val readMinutesTotal: Long,
        val affectedGroupCount: Int,
        val unrecoverable: List<UnrecoverableItem>,
        val activeReadingBooks: List<String>,
        val skipped: List<SkippedBook>,
        val level: PromptLevel,
        val notes: List<String>,
    )

    /**
     * 预估封闭结论：已出影响面 / 空选择 / 全部被跳过，三态互斥，禁 `null` 兜底。
     */
    sealed interface EstimateResult {

        /** 预估完成：[summary] 为稳定排序后的影响面汇总。 */
        data class Estimated(val summary: ImpactSummary) : EstimateResult

        /** 空选择：输入集合为空；不进入逐项统计，不出弹窗数据源。 */
        data class EmptySelection(val reason: String) : EstimateResult

        /** 全部被跳过：输入非空但没有任何条目计入影响面；[skipped] 带原因留痕。 */
        data class AllSkipped(val skipped: List<SkippedBook>, val reason: String) : EstimateResult
    }

    /** 单次预估允许的最大书数：十万本量级；超过整版拒绝分批，本件不抽样降级。 */
    const val MAX_BOOK_COUNT: Int = 100_000

    /**
     * 预估主入口：拿待操作条目列表与操作类型，出封闭影响面结论。
     *
     * 分支顺序：空集合闸 → 超量闸 → 去重与跳过归位 → 按操作类型汇总 → 定级。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次一致。
     */
    fun estimate(books: List<BookImpact>, operation: BatchOperation): EstimateResult {
        if (books.isEmpty()) {
            return EstimateResult.EmptySelection(
                reason = "选择为空：待操作书共 0 条，不进入逐项统计。",
            )
        }
        if (books.size > MAX_BOOK_COUNT) {
            return EstimateResult.AllSkipped(
                skipped = emptyList(),
                reason = "条目数 ${books.size} 超过上限 $MAX_BOOK_COUNT，整版拒绝；请分批预估，本件不抽样降级。",
            )
        }

        val skipped = mutableListOf<SkippedBook>()
        val seenIds = mutableSetOf<String>()
        val valid = mutableListOf<BookImpact>()

        books.forEachIndexed { index, book ->
            val locator = book.id.ifBlank { "book#${index + 1}" }
            when {
                book.id.isBlank() -> skipped += SkippedBook(
                    bookId = locator,
                    reason = SkipReason.BLANK_ID,
                    detail = "id 为空串，身份不存在，未计入影响面。",
                )
                book.id in seenIds -> skipped += SkippedBook(
                    bookId = book.id,
                    reason = SkipReason.DUPLICATE_ID,
                    detail = "重复 id：首次条目已归位（计入或跳过），本条跳过，计数不翻倍。",
                )
                else -> {
                    seenIds += book.id
                    when {
                        operation == BatchOperation.REMOVE_FROM_SHELF && !book.onShelf -> skipped += SkippedBook(
                            bookId = book.id,
                            reason = SkipReason.NOT_ON_SHELF,
                            detail = "移出书架：该书本就不在书架，操作对它无影响。",
                        )
                        operation == BatchOperation.CLEAR_GROUP && book.groupId.isNullOrBlank() -> skipped += SkippedBook(
                            bookId = book.id,
                            reason = SkipReason.NOT_IN_GROUP,
                            detail = "清空分组：该书没有所属分组，无组可清。",
                        )
                        else -> valid += book
                    }
                }
            }
        }

        if (valid.isEmpty()) {
            return EstimateResult.AllSkipped(
                skipped = skipped.sortedWith(SKIP_ORDER),
                reason = "非空选择但全部条目被跳过，无可执行的影响面。",
            )
        }

        val counts = aggregate(valid, operation)
        val unrecoverable = if (operation == BatchOperation.DELETE) {
            valid.filter { it.localFile && it.uniqueLocalCopy }
                .sortedBy { it.id }
                .map { UnrecoverableItem(it.id, "仅有一份本地文件副本，删除后不可从本端找回。") }
        } else {
            emptyList()
        }
        val activeReading = valid.filter { it.reading }.map { it.id }.sorted()

        val level = when {
            operation == BatchOperation.DELETE &&
                valid.isNotEmpty() &&
                unrecoverable.size == valid.size -> PromptLevel.BLOCKED
            unrecoverable.isNotEmpty() || activeReading.isNotEmpty() -> PromptLevel.STRONG_WARN
            else -> PromptLevel.CONFIRM
        }

        val notes = buildNotes(operation, valid, counts)
        return EstimateResult.Estimated(
            ImpactSummary(
                bookCount = valid.size,
                annotationCount = counts.annotations,
                bookmarkCount = counts.bookmarks,
                readSecondsTotal = counts.seconds,
                readMinutesTotal = minutesOf(counts.seconds),
                affectedGroupCount = counts.groups,
                unrecoverable = unrecoverable,
                activeReadingBooks = activeReading,
                skipped = skipped.sortedWith(SKIP_ORDER),
                level = level,
                notes = notes,
            ),
        )
    }

    /** 汇总中间产物：附件计数、秒数合计、分组个数；不对外暴露。 */
    private data class Aggregate(
        val annotations: Int,
        val bookmarks: Int,
        val seconds: Long,
        val groups: Int,
    )

    /** 按操作类型汇总：删除清附件与统计；移出书架 / 清空分组保留附件与统计。 */
    private fun aggregate(books: List<BookImpact>, operation: BatchOperation): Aggregate {
        val clearsAttachments = operation == BatchOperation.DELETE
        var annotations = 0
        var bookmarks = 0
        var seconds = 0L
        val groups = mutableSetOf<String>()

        for (book in books) {
            if (clearsAttachments) {
                annotations += book.annotationCount.coerceAtLeast(0)
                bookmarks += book.bookmarkCount.coerceAtLeast(0)
                seconds = saturatingAdd(seconds, book.readSeconds.coerceAtLeast(0))
            }
            if (operation == BatchOperation.CLEAR_GROUP) {
                val group = book.groupId?.trim().orEmpty()
                if (group.isNotEmpty()) groups += group
            }
        }
        return Aggregate(annotations, bookmarks, seconds, groups.size)
    }

    /** 饱和加法：和超过 [Long.MAX_VALUE] 钳顶，不取模、不抛异常。 */
    private fun saturatingAdd(a: Long, b: Long): Long {
        if (b >= 0 && a > Long.MAX_VALUE - b) return Long.MAX_VALUE
        return a + b
    }

    /** 秒转分钟：向上取整；秒数已钳顶时分钟同步钳顶，避免秒 +59 二次溢出。 */
    private fun minutesOf(seconds: Long): Long {
        if (seconds >= Long.MAX_VALUE) return Long.MAX_VALUE
        val remainder = seconds % 60
        return seconds / 60 + if (remainder > 0) 1 else 0
    }

    /** 留痕条目：操作口径、在读提示、不可恢复比例，接线层可直接展示核对。 */
    private fun buildNotes(
        operation: BatchOperation,
        valid: List<BookImpact>,
        counts: Aggregate,
    ): List<String> {
        val notes = mutableListOf<String>()
        notes += when (operation) {
            BatchOperation.DELETE -> "删除：书本体、批注、书签与阅读统计一并清除。"
            BatchOperation.REMOVE_FROM_SHELF -> "移出书架：批注、书签与阅读统计保留，本地文件不动。"
            BatchOperation.CLEAR_GROUP -> "清空分组：书本体与附件保留，仅移出所属分组。"
        }
        val readingCount = valid.count { it.reading }
        if (readingCount > 0) notes += "含正在读的书 $readingCount 本，已列入在读提示位。"
        if (operation == BatchOperation.DELETE) {
            notes += "阅读时长合计 ${counts.seconds} 秒，折合 ${minutesOf(counts.seconds)} 分钟（向上取整）。"
        }
        return notes
    }

    /** 跳过清单稳定排序：原因权重 → bookId；同输入两次顺序一致。 */
    private val SKIP_ORDER: Comparator<SkippedBook> = compareBy(
        { it.reason.rank },
        { it.bookId },
    )
}
