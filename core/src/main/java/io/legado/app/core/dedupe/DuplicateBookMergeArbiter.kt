package io.legado.app.core.dedupe

/**
 * 书库「重复书合并裁决与数据归并」纯 JVM 内核件（零平台依赖）。
 *
 * 为什么归 core：两本（或多本）已被判为重复的整书记录，保留哪一本、阅读进度 / 书签 /
 * 摘录 / 标签 / 分组 / 最近阅读如何归并、哪些字段交人工确认，是给定记录后的纯规则判定；
 * 本件不读网络、不读写存储、不起线程、不读系统时钟（时间戳只从入参 [DuplicateBookCandidate.lastReadTime]
 * 来），不持有任何界面类型。书库落表、删除记录、界面回显一律归后置接线层，本件只出「若执行
 * 则如何」的封闭裁决结论与可回滚快照。
 *
 * 〔边界分工〕本件只做「判定重复之后」的保留裁决与字段归并；「像不像同一本」的指纹计算归
 * [ContentFingerprint]，本件只对入参指纹串做相等比较，不算指纹、不做相似度距离。
 *
 * 〔裁决口径〕规格切片无「重复书合并」逐字条文（已全仓 grep `docs/落文-规格切片/` 确认），
 * 下列规则按 C3 兜底，理由写在对应常量与字段 KDoc：
 * - 保留偏好三档：进度领先者 / 最近阅读者 / 体量最大者；并列按最近阅读时间降序、字数降序、
 *   id 字典序升序兜底，单遍扫描可复现，同输入两次调用结论逐字段一致。
 * - 进度取最大值并留痕来源；书签 / 摘录取计数和；标签取并集保序去重，不许丢标签；分组不一致
 *   列为待定（合并结果分组置空）；最近阅读取最新时间戳；字数 / 章节数取较大者。
 * - 任何丢弃性动作都必须可回滚：计划内保留被并本合并前完整记录与需复原字段清单，本件自身
 *   不执行删除、不覆盖进度为 0。
 * - 残缺 / 非法输入一律落封闭 [MergeVerdict] 分支；禁 `null` 兜底、禁抛异常、禁静默降级、
 *   禁空白态。
 */
object DuplicateBookMergeArbiter {

    /**
     * 保留偏好档位。
     *
     * - [EARLIEST_PROGRESS]：保留进度领先者（进度百分比最大的一本；「进度最前」按读到章节
     *   最靠前理解，兜底口径，理由：进度领先者承载更多阅读轨迹，合并后续读落点不回退）。
     * - [LATEST_READ]：保留最近阅读者（最近阅读时间戳最大的一本；时间戳为 0 视为从未阅读）。
     * - [LARGEST_FILE]：保留体量最大者（字数最多；并列再按章节数、最近阅读时间兜底）。
     */
    enum class RetainPreference { EARLIEST_PROGRESS, LATEST_READ, LARGEST_FILE }

    /**
     * 风险进度阈值：兜底 0.5（50%）。两本及以上进度超此线且书签非空时，阅读数据双向有价值，
     * 提示人工确认，不自动合并。阈值集中此处，调参只改这一处。
     */
    const val RISK_PROGRESS_THRESHOLD: Float = 0.5f

    /** 触发风险提示所需的最少书签数：兜底 1（书签非空即算）；摘录不进本风险口径。 */
    const val RISK_BOOKMARK_MIN: Int = 1

    /** 冲突字段标识：进度归属。 */
    const val FIELD_PROGRESS: String = "progress"

    /** 冲突字段标识：分组。 */
    const val FIELD_GROUP: String = "group"

    /** 冲突字段标识：文件路径。 */
    const val FIELD_FILE_PATH: String = "filePath"

    /**
     * 回滚需保留的被并本字段名清单（接线层复原时按此清单取数；本件只列字段，不写库）。
     * 为什么固定清单：丢弃性动作的可回滚性依赖字段不缺项；清单随归并字段口径同步维护。
     */
    val ROLLBACK_FIELD_NAMES: List<String> = listOf(
        "id", "fingerprint", "progress", "bookmarks", "excerpts", "tags",
        "group", "lastReadTime", "filePath", "coverRef",
    )

    /**
     * 候选重复书记录（不可变纯数据；裁决函数只读它，不就地改字段）。
     *
     * @param id 接线层给的稳定书标识；同组内不允许重复，重复落 [MergeVerdict.InsufficientData]。
     * @param fingerprint 指纹串（来自 [ContentFingerprint] 派生）；本件只做组内相等比较。
     * @param wordCount 全书字数；负值记非法输入。
     * @param chapterCount 章节数；负值记非法输入。
     * @param lastReadTime 最近阅读时间毫秒；0 表示从未阅读；负值记非法输入。
     * @param progress 阅读进度 0f..1f；越界或非数值记非法输入。
     * @param bookmarkCount 书签条数；负值记非法输入。
     * @param excerptCount 摘录条数；负值记非法输入。
     * @param tags 标签集合；空集合合法，归并时取并集。
     * @param group 分组名；`null` / 空白表示未分组。
     * @param filePath 来源 / 文件路径；同路径不记路径冲突。
     * @param isLocalFile 是否本地文件。
     * @param coverRef 封面标识（可选；归并沿用保留书封面，被并本封面不迁移）。
     */
    data class DuplicateBookCandidate(
        val id: String,
        val fingerprint: String,
        val wordCount: Long,
        val chapterCount: Int,
        val lastReadTime: Long,
        val progress: Float,
        val bookmarkCount: Int,
        val excerptCount: Int,
        val tags: Set<String>,
        val group: String?,
        val filePath: String,
        val isLocalFile: Boolean,
        val coverRef: String? = null,
    )

    /**
     * 字段级冲突：字段标识、两侧取值与建议处置；交接线层 / 人工逐条确认，内核不替用户拍板。
     *
     * @param field [FIELD_PROGRESS] / [FIELD_GROUP] / [FIELD_FILE_PATH]。
     * @param leftId 左侧书标识（保留书或先出现者）。
     * @param leftValue 左侧原值的可读形态。
     * @param rightId 右侧书标识（被并本）。
     * @param rightValue 右侧原值的可读形态。
     * @param suggestion 建议处置一句话；不构成自动动作。
     */
    data class FieldConflict(
        val field: String,
        val leftId: String,
        val leftValue: String,
        val rightId: String,
        val rightValue: String,
        val suggestion: String,
    )

    /**
     * 归并后字段视图（只描述「若执行则如何」，不写库、不删记录、不改入参）。
     *
     * @param progress 归并进度（最大值）；不会被覆盖成 0。
     * @param progressSourceId 进度取值来源书标识；留痕便于回源核对。
     * @param bookmarkCount 书签计数和（两本及以上书签条数相加，不丢书签）。
     * @param excerptCount 摘录计数和。
     * @param tags 标签并集，保序去重；任一标签都不丢弃。
     * @param group 归并分组；分组冲突时为 `null`（待定，交人工选挂）。
     * @param lastReadTime 归并最近阅读时间戳（最大值；全为 0 则为 0）。
     * @param wordCount 归并字数（较大者，取更全副本的体量）。
     * @param chapterCount 归并章节数（较大者）。
     * @param retainedFilePath 沿用保留书路径。
     * @param retainedLocalFile 沿用保留书本地文件标记。
     * @param retainedCoverRef 沿用保留书封面标识；被并本封面不迁入。
     */
    data class MergedFields(
        val progress: Float,
        val progressSourceId: String,
        val bookmarkCount: Int,
        val excerptCount: Int,
        val tags: Set<String>,
        val group: String?,
        val lastReadTime: Long,
        val wordCount: Long,
        val chapterCount: Int,
        val retainedFilePath: String,
        val retainedLocalFile: Boolean,
        val retainedCoverRef: String?,
    )

    /**
     * 回滚快照：被并本合并前的完整记录与需复原字段清单。
     *
     * 为什么整记录留存：合并一旦执行，被并本的进度 / 书签 / 摘录 / 标签都要能按本快照复原；
     * 快照是纯数据，不持有库表连接。
     */
    data class RollbackSnapshot(
        val retainedId: String,
        val absorbed: List<DuplicateBookCandidate>,
        val preservedFieldNames: List<String>,
    )

    /**
     * 合并计划：保留书、被并书列表、归并视图、冲突清单、放弃建议与回滚快照。
     *
     * @param absorbedIds 被并书标识列表（仅描述「若执行则并入保留书」，本件不执行删除）。
     * @param conflicts 字段级冲突清单；空表表示无待人工确认的字段分歧。
     * @param recommendAbort 是否建议放弃自动合并（高风险双向阅读数据，转人工确认）。
     */
    data class MergePlan(
        val retainedId: String,
        val absorbedIds: List<String>,
        val merged: MergedFields,
        val conflicts: List<FieldConflict>,
        val recommendAbort: Boolean,
        val rollback: RollbackSnapshot,
    )

    /**
     * 裁决封闭结论五态，穷尽无遗漏：
     * - [Mergeable] 可合并：规则可自动归并，无待定分组与高风险信号。
     * - [NeedsConfirmation] 需确认：存在分组待定或高风险信号，计划已备好但须人工过目。
     * - [NotMergeable] 不可合并：组内指纹不一致，不是同一本书，拒合并。
     * - [InsufficientData] 数据不足：空组 / 单本组 / 组内 id 重复，不产生任何动作。
     * - [Unacceptable] 不可受理：偏好缺失或字段非法，整版拒绝交接线层先修数据。
     */
    sealed class MergeVerdict {
        /** 可合并：计划见 [plan]。 */
        data class Mergeable(val plan: MergePlan) : MergeVerdict()

        /** 需确认：计划见 [plan]；[reasons] 逐条写明需人工确认的原因。 */
        data class NeedsConfirmation(val plan: MergePlan, val reasons: List<String>) : MergeVerdict()

        /** 不可合并：[reason] 说明；[mismatchedIds] 为指纹与保留基准不一致的书标识。 */
        data class NotMergeable(val reason: String, val mismatchedIds: List<String>) : MergeVerdict()

        /** 数据不足：[reason] 说明缺哪一类，不产合并动作。 */
        data class InsufficientData(val reason: String) : MergeVerdict()

        /** 不可受理：[reason] 说明非法项，不产合并动作。 */
        data class Unacceptable(val reason: String) : MergeVerdict()
    }

    /**
     * 裁决主入口。纯函数：不读网络 / 存储、不改入参；同入参两次调用结论逐字段一致。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下归并）：
     * 偏好缺失 → 空组 / 单本 / id 重复 → 字段非法 → 指纹不一致 → 择优与归并。
     *
     * @param books 重复候选组；顺序即原序号，并列时先出现者优先。
     * @param preference 保留偏好；`null` 落 [MergeVerdict.Unacceptable]。
     */
    fun arbitrate(books: List<DuplicateBookCandidate>, preference: RetainPreference?): MergeVerdict {
        if (preference == null) {
            return MergeVerdict.Unacceptable("保留偏好缺失：无法确定保留哪一本，请接线层传入偏好档位")
        }
        if (books.isEmpty()) {
            return MergeVerdict.InsufficientData("候选组为空，无可裁决的重复书记录")
        }
        if (books.size == 1) {
            return MergeVerdict.InsufficientData("单本组（${books.first().id}）不产生任何合并动作")
        }

        val duplicatedIds = books.groupingBy { it.id }.eachCount()
            .filterValues { count -> count > 1 }.keys.sorted()
        if (duplicatedIds.isNotEmpty()) {
            return MergeVerdict.InsufficientData(
                "组内存在重复书标识：$duplicatedIds；请先清库再裁决",
            )
        }

        books.firstNotNullOfOrNull { invalidReason(it) }?.let { reason ->
            return MergeVerdict.Unacceptable(reason)
        }

        val baseline = books.first().fingerprint
        val mismatched = books.filter { it.fingerprint != baseline }.map { it.id }
        if (mismatched.isNotEmpty()) {
            return MergeVerdict.NotMergeable(
                "组内指纹不一致：基准指纹 $baseline 与 $mismatched 不相同，拒合并，避免把不同的书并掉",
                mismatched,
            )
        }

        val retained = pickRetained(books, preference)
        val absorbed = books.filter { it.id != retained.id }
        val plan = buildPlan(retained, absorbed)

        val reasons = mutableListOf<String>()
        if (plan.recommendAbort) {
            reasons.add(
                "两本及以上进度超过 ${(RISK_PROGRESS_THRESHOLD * 100).toInt()}% 且书签非空，" +
                    "阅读数据双向有价值，建议人工确认后再合并",
            )
        }
        if (plan.conflicts.any { it.field == FIELD_GROUP }) {
            reasons.add("分组不一致，合并后分组待定，需人工选挂分组")
        }
        return if (reasons.isEmpty()) {
            MergeVerdict.Mergeable(plan)
        } else {
            MergeVerdict.NeedsConfirmation(plan, reasons)
        }
    }

    /** 字段合法性：返回第一条非法原因；全部合法返 `null`。空白标识 / 负计数 / 进度越界 / 非数值均在此拦。 */
    private fun invalidReason(book: DuplicateBookCandidate): String? {
        if (book.id.isBlank()) return "存在空白书标识，无法回源保留 / 被并关系"
        if (book.fingerprint.isBlank()) return "书 ${book.id} 指纹为空，无法做组内一致性比较"
        if (book.wordCount < 0) return "书 ${book.id} 字数为负：${book.wordCount}"
        if (book.chapterCount < 0) return "书 ${book.id} 章节数为负：${book.chapterCount}"
        if (book.lastReadTime < 0) return "书 ${book.id} 最近阅读时间戳为负：${book.lastReadTime}"
        if (book.progress.isNaN() || book.progress < 0f || book.progress > 1f) {
            return "书 ${book.id} 进度越界（须 0f..1f）：${book.progress}"
        }
        if (book.bookmarkCount < 0) return "书 ${book.id} 书签数为负：${book.bookmarkCount}"
        if (book.excerptCount < 0) return "书 ${book.id} 摘录数为负：${book.excerptCount}"
        return null
    }

    /**
     * 择优保留书：按偏好主键取最优；并列按最近阅读时间降序、字数降序、id 字典序升序兜底，
     * 保证同一份输入两次择优结果一致。
     */
    private fun pickRetained(
        books: List<DuplicateBookCandidate>,
        preference: RetainPreference,
    ): DuplicateBookCandidate {
        val comparator = when (preference) {
            RetainPreference.EARLIEST_PROGRESS ->
                compareByDescending<DuplicateBookCandidate> { it.progress }
            RetainPreference.LATEST_READ ->
                compareByDescending<DuplicateBookCandidate> { it.lastReadTime }
            RetainPreference.LARGEST_FILE ->
                compareByDescending<DuplicateBookCandidate> { it.wordCount }
        }.let { base ->
            base.thenByDescending { it.lastReadTime }
                .thenByDescending { it.wordCount }
                // 平手按 id 字典序保留先出现（较小 id）者；maxWith 下兜底须反向序收口。
                .thenByDescending { it.id }
        }
        return books.maxWith(comparator)
    }

    /** 组装合并计划：归并字段、字段冲突、放弃建议与回滚快照；不触碰存储。 */
    private fun buildPlan(
        retained: DuplicateBookCandidate,
        absorbed: List<DuplicateBookCandidate>,
    ): MergePlan {
        val progressWinner = absorbed.maxWithOrNull(
            compareBy<DuplicateBookCandidate> { it.progress }.thenByDescending { it.lastReadTime },
        )?.takeIf { it.progress > retained.progress } ?: retained

        val mergedProgress = progressWinner.progress
        val mergedBookmarks = retained.bookmarkCount + absorbed.sumOf { it.bookmarkCount }
        val mergedExcerpts = retained.excerptCount + absorbed.sumOf { it.excerptCount }

        val mergedTags = LinkedHashSet<String>()
        retained.tags.forEach { tag -> if (tag.isNotBlank()) mergedTags.add(tag) }
        absorbed.forEach { book -> book.tags.forEach { tag -> if (tag.isNotBlank()) mergedTags.add(tag) } }

        val retainedGroup = retained.group?.trim().orEmpty()
        val groupMismatch = absorbed.any { book ->
            book.group?.trim().orEmpty() != retainedGroup
        }
        val mergedGroup: String? = if (groupMismatch) null else retainedGroup.ifBlank { null }

        val mergedLastRead = maxOf(retained.lastReadTime, absorbed.maxOfOrNull { it.lastReadTime } ?: 0L)
        val mergedWordCount = maxOf(retained.wordCount, absorbed.maxOfOrNull { it.wordCount } ?: 0L)
        val mergedChapterCount = maxOf(retained.chapterCount, absorbed.maxOfOrNull { it.chapterCount } ?: 0)

        val conflicts = mutableListOf<FieldConflict>()

        if (groupMismatch) {
            absorbed.forEach { book ->
                val otherGroup = book.group?.trim().orEmpty()
                if (otherGroup != retainedGroup) {
                    conflicts.add(
                        FieldConflict(
                            field = FIELD_GROUP,
                            leftId = retained.id,
                            leftValue = retainedGroup.ifBlank { "未分组" },
                            rightId = book.id,
                            rightValue = otherGroup.ifBlank { "未分组" },
                            suggestion = "分组不一致，合并结果分组待定；建议人工确认后把保留书改挂到更贴合的分组",
                        ),
                    )
                }
            }
        }

        if (progressWinner.id != retained.id) {
            conflicts.add(
                FieldConflict(
                    field = FIELD_PROGRESS,
                    leftId = retained.id,
                    leftValue = retained.progress.toString(),
                    rightId = progressWinner.id,
                    rightValue = progressWinner.progress.toString(),
                    suggestion = "进度取最大者（${progressWinner.id}）；另一本原进度进回滚快照，不覆盖成 0",
                ),
            )
        }

        absorbed.forEach { book ->
            if (book.filePath != retained.filePath) {
                conflicts.add(
                    FieldConflict(
                        field = FIELD_FILE_PATH,
                        leftId = retained.id,
                        leftValue = retained.filePath.ifBlank { "无路径" },
                        rightId = book.id,
                        rightValue = book.filePath.ifBlank { "无路径" },
                        suggestion = "沿用保留书路径；被并本路径留存回滚快照备查，不迁移文件",
                    ),
                )
            }
        }

        val highEngagedCount = (listOf(retained) + absorbed).count { book ->
            book.progress > RISK_PROGRESS_THRESHOLD && book.bookmarkCount >= RISK_BOOKMARK_MIN
        }
        val recommendAbort = highEngagedCount >= 2

        val merged = MergedFields(
            progress = mergedProgress,
            progressSourceId = progressWinner.id,
            bookmarkCount = mergedBookmarks,
            excerptCount = mergedExcerpts,
            tags = mergedTags,
            group = mergedGroup,
            lastReadTime = mergedLastRead,
            wordCount = mergedWordCount,
            chapterCount = mergedChapterCount,
            retainedFilePath = retained.filePath,
            retainedLocalFile = retained.isLocalFile,
            retainedCoverRef = retained.coverRef,
        )

        val rollback = RollbackSnapshot(
            retainedId = retained.id,
            absorbed = absorbed,
            preservedFieldNames = ROLLBACK_FIELD_NAMES,
        )

        return MergePlan(
            retainedId = retained.id,
            absorbedIds = absorbed.map { it.id },
            merged = merged,
            conflicts = conflicts,
            recommendAbort = recommendAbort,
            rollback = rollback,
        )
    }
}
