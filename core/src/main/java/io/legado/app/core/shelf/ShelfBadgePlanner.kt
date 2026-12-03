package io.legado.app.core.shelf

/**
 * 书架卡片右上徽标显示规则裁决器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把一本书的候选徽标集 + 进度百分比 + 容量上限裁决成 [ShelfBadgeState]：
 * 进度 0 派生未读、进度 (0,100) 派生在读、进度 100 派生已读完；候选徽标先按「与派生状态一致」
 * 分组，组内按优先级降序（已读完 > 未读 > 在读）、并列按类型声明序决胜；一致徽标先占槽，
 * 容量有余再按优先级补位不一致徽标（带降淡标记）；挤下的候选逐条留痕计数，禁静默丢弃。
 *
 * 〔与相邻件的边界〕分组级未读数聚合归 [ShelfGroupSummarizer]，刷新指示归 [ShelfRefreshMachine]，
 * 封面裁切分域归 [ShelfCoverCropper]；七类四角位书籍状态角标归 `core/badge/BookStateBadge.kt`。
 * 本件只做单卡右上三枚阅读状态徽标的显示判定与同卡优先级取舍，不做角位排布、停读时长、
 * 文案覆盖解析与库 / 网络读写。
 *
 * 〔为什么归 core〕裁决规则是零 android / 零 ui 依赖的纯 JVM 规则，可在纯 JVM 下单测；
 * 视觉侧只发事件、不就地改状态，规则全部收口在这里。
 *
 * 〔不可变承诺〕入参不被改写；同一输入两次裁决结果逐位一致；结果只依赖入参显式值，不依赖
 * Map / Set 的 hash 迭代序；无 IO、无系统时钟、无随机、无可变全局。
 */
object ShelfBadgePlanner {

    /**
     * 事件入口：按 [ShelfBadgeEvent.Plan] 裁决展示列表。
     *
     * @param event 规划事件；其余事件类型封闭保留，新增事件须在本函数补齐分支
     * @return [ShelfBadgeState]：[Displayed] / [None] / [Rejected] 三态之一
     */
    fun plan(event: ShelfBadgeEvent): ShelfBadgeState = when (event) {
        is ShelfBadgeEvent.Plan -> plan(
            bookId = event.bookId,
            progressPercent = event.progressPercent,
            badges = event.badges,
            maxDisplay = event.maxDisplay,
        )
    }

    /**
     * 裁决入口：一本书的候选徽标集 + 进度百分比 → 展示徽标 / 隐藏留痕。
     *
     * @param bookId 书目稳定标识；空白（空串 / 纯空格）落 [ShelfBadgeRejectReason.BLANK_BOOK_ID]
     * @param progressPercent 进度百分比 [0,100]；负或大于 100 落
     *  [ShelfBadgeRejectReason.PROGRESS_OUT_OF_RANGE]
     * @param badges 候选徽标类型集；空集落 [ShelfBadgeRejectReason.EMPTY_BADGE_SET]，
     *  重复类型落 [ShelfBadgeRejectReason.DUPLICATE_BADGE_TYPE]
     * @param maxDisplay 同卡最多展示枚数；不传取 [ShelfBadgeLimits.MAX_DISPLAY_BADGES]，
     *  < 0 落 [ShelfBadgeRejectReason.INVALID_CAPACITY]
     * @return [ShelfBadgeState] 三态之一
     */
    fun plan(
        bookId: String,
        progressPercent: Int,
        badges: List<ShelfBadgeType>,
        maxDisplay: Int = ShelfBadgeLimits.MAX_DISPLAY_BADGES,
    ): ShelfBadgeState {
        val normalizedId = bookId.trim()
        if (normalizedId.isBlank()) {
            return reject(
                ShelfBadgeRejectReason.BLANK_BOOK_ID,
                "书籍 id 为空白：拒绝裁决，不造空白归属徽标",
                offendingBookId = bookId,
                offendingType = null,
            )
        }
        if (badges.isEmpty()) {
            return reject(
                ShelfBadgeRejectReason.EMPTY_BADGE_SET,
                "徽标集为空：拒绝裁决，不是无边空态",
                offendingBookId = normalizedId,
                offendingType = null,
            )
        }
        val duplicate = firstDuplicate(badges)
        if (duplicate != null) {
            return reject(
                ShelfBadgeRejectReason.DUPLICATE_BADGE_TYPE,
                "徽标类型重复：${duplicate.code}；不静默去重，拒绝整组候选",
                offendingBookId = normalizedId,
                offendingType = duplicate,
            )
        }
        if (progressPercent < ShelfBadgeLimits.PROGRESS_PERCENT_MIN ||
            progressPercent > ShelfBadgeLimits.PROGRESS_PERCENT_MAX
        ) {
            return reject(
                ShelfBadgeRejectReason.PROGRESS_OUT_OF_RANGE,
                "进度百分比越界：$progressPercent；合法闭区间 " +
                    "[${ShelfBadgeLimits.PROGRESS_PERCENT_MIN}," +
                    "${ShelfBadgeLimits.PROGRESS_PERCENT_MAX}]，不落截断默认值",
                offendingBookId = normalizedId,
                offendingType = null,
            )
        }
        if (maxDisplay < 0) {
            return reject(
                ShelfBadgeRejectReason.INVALID_CAPACITY,
                "展示枚数上限为负：$maxDisplay；本件不猜默认容量",
                offendingBookId = normalizedId,
                offendingType = null,
            )
        }

        val derived = deriveBadge(progressPercent)
        val ordered = rank(badges, derived)

        val agreeing = ordered.filter { it == derived }
        val diverging = ordered.filter { it != derived }

        val chosen = mutableListOf<ShelfBadgeEntry>()
        val hidden = mutableListOf<ShelfHiddenBadge>()

        agreeing.forEach { type ->
            if (chosen.size < maxDisplay) {
                chosen += entry(type, agrees = true)
            } else {
                hidden += ShelfHiddenBadge(type, type.priority, ShelfBadgeHideReason.CAPACITY_EXCEEDED)
            }
        }
        val remainingSlots = maxDisplay - chosen.size
        diverging.forEachIndexed { index, type ->
            if (index < remainingSlots) {
                chosen += entry(type, agrees = false)
            } else {
                hidden += ShelfHiddenBadge(type, type.priority, ShelfBadgeHideReason.INCOMPATIBLE_PROGRESS)
            }
        }

        if (chosen.isEmpty()) {
            return ShelfBadgeState.None(
                bookId = normalizedId,
                progressPercent = progressPercent,
                derived = derived,
                hidden = hidden,
            )
        }
        return ShelfBadgeState.Displayed(
            bookId = normalizedId,
            progressPercent = progressPercent,
            derived = derived,
            displayed = chosen,
            hidden = hidden,
        )
    }

    /**
     * 进度派生状态徽标：进度 = 0 未读；进度 (0,100) 在读；进度 = 100 已读完。
     *
     * @param progressPercent 进度百分比；调用前须已通过区间校验，本函数不重复判越界
     * @return 派生 [ShelfBadgeType]
     */
    fun deriveBadge(progressPercent: Int): ShelfBadgeType = when {
        progressPercent >= ShelfBadgeLimits.FINISHED_PROGRESS_PERCENT -> ShelfBadgeType.FINISHED
        progressPercent <= ShelfBadgeLimits.PROGRESS_PERCENT_MIN -> ShelfBadgeType.UNREAD
        else -> ShelfBadgeType.READING
    }

    /**
     * 候选排序：与派生状态一致者居前；同组内优先级降序；并列按类型声明序决胜（稳定序，
     * 同输入两次调用一致，不依赖 hash 序）。
     */
    private fun rank(
        badges: List<ShelfBadgeType>,
        derived: ShelfBadgeType,
    ): List<ShelfBadgeType> = badges.sortedWith(
        compareByDescending<ShelfBadgeType> { if (it == derived) 1 else 0 }
            .thenByDescending { it.priority }
            .thenBy { it.ordinal },
    )

    /** 取候选集首个重复类型；无重复返回 null。重复判定基于类型封闭集，不依赖输入序。 */
    private fun firstDuplicate(badges: List<ShelfBadgeType>): ShelfBadgeType? {
        val seen = mutableSetOf<ShelfBadgeType>()
        badges.forEach { type ->
            if (!seen.add(type)) return type
        }
        return null
    }

    /** 组装展示徽标条目；优先级 / 展示名为类型冗余副本，便于接线层不回查枚举。 */
    private fun entry(type: ShelfBadgeType, agrees: Boolean): ShelfBadgeEntry =
        ShelfBadgeEntry(
            type = type,
            priority = type.priority,
            label = type.label,
            agreesWithProgress = agrees,
        )

    /** 组装显式拒绝态；细节纯文本，不带平台异常类型。 */
    private fun reject(
        reason: ShelfBadgeRejectReason,
        detail: String,
        offendingBookId: String?,
        offendingType: ShelfBadgeType?,
    ): ShelfBadgeState.Rejected =
        ShelfBadgeState.Rejected(
            reason = reason,
            detail = detail,
            offendingBookId = offendingBookId,
            offendingType = offendingType,
        )
}
