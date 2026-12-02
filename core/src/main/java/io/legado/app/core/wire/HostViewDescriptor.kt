package io.legado.app.core.wire

import io.legado.app.core.badge.BadgeCorner
import io.legado.app.core.badge.BadgeDropReason
import io.legado.app.core.badge.BadgeResult
import io.legado.app.core.badge.BadgeTone
import io.legado.app.core.badge.BookBadge
import io.legado.app.core.badge.DroppedBadge
import io.legado.app.core.health.LibraryHealthScan
import io.legado.app.core.health.LibraryHealthScan.ProblemCode
import io.legado.app.core.health.LibraryHealthScan.Severity
import io.legado.app.core.health.LibraryHealthScan.SuggestionCode
import io.legado.app.core.sort.ShelfSortEntry
import io.legado.app.core.sort.ShelfSortKey
import io.legado.app.core.sort.ShelfSortRequest
import io.legado.app.core.sort.ShelfSortResult
import io.legado.app.core.sort.SortDirection

/**
 * 〔wire 结论映射层〕把三个内核（书库体检 / 封面角标 / 书架排序）的 sealed 结论，
 * 一对一映射成宿主界面层可直接消费的纯数据描述。
 *
 * 为什么独立成层：内核结论贴近计算口径；宿主需要不带计算语义、可直接绑定渲染的值对象。
 * 本层只做确定性纯函数映射：不重算体检 / 角标 / 排序，上游已定的次序、入选集合、
 * 最终顺序原样透传；无 IO、不读时钟、不联网、不持有可变状态；不出现平台类型与界面
 * 框架概念；文案只出「键」不出中文句子，色值只引上游配色语义位枚举、不写裸色号。
 *
 * 〔冻结声明〕公开类型名、字段名与字段顺序自 A 段冻结，B 段接线直接当契约用；
 * 后续改动必须在本 KDoc 留痕，不许静默改签名。
 */

/** 文案 / 理由键一处集中；键值即 i18n 层回源标识，本层不持任何展示文案。 */
object WireReasonKeys {
    /** 体检：空书库面板空态。 */
    const val HEALTH_EMPTY_LIBRARY: String = "health.panel.empty_library"
    /** 体检：书数超上限整版拒绝。 */
    const val HEALTH_OVERFLOW: String = "health.panel.overflow"
    /** 体检：重复书 id 身份冲突。 */
    const val HEALTH_ID_CONFLICT: String = "health.panel.id_conflict"
    /** 体检：扫描通过、无问题条目。 */
    const val HEALTH_VALID_CLEAN: String = "health.panel.valid_clean"
    /** 体检：扫描完成且存在问题条目。 */
    const val HEALTH_VALID_WITH_ISSUES: String = "health.panel.valid_with_issues"
    /** 排序：主键 / 次键名解析不到六键枚举。 */
    const val SORT_INVALID_KEY: String = "sort.panel.invalid_key"
}

// ───────────────────────────── 一、书库体检面板 ─────────────────────────────

/**
 * 体检面板描述：与上游 [LibraryHealthScan.HealthReport] 四态一一对应，穷尽无遗漏。
 * 上游中文理由句不下 wire；分支身份即状态，理由键见 [WireReasonKeys]。
 */
sealed interface HealthPanelDescriptor {

    /** 正常扫描完成；issues 次序保持上游稳定排序（严重级 → 问题码 → 首个 id）。 */
    data class Valid(
        val issues: List<HealthIssueDescriptor>,
        val totalIssueCount: Int,
        val headerKey: String,
    ) : HealthPanelDescriptor

    /** 空书库：上游 books 为空集合；只出空态描述，不出问题条目。 */
    data object EmptyLibrary : HealthPanelDescriptor

    /** 超量拒绝：保留上游书数与上限事实；理由走文案键，不携带中文理由句。 */
    data class Overflow(
        val bookCount: Int,
        val upperBound: Int,
        val reasonKey: String,
    ) : HealthPanelDescriptor

    /** id 冲突：保留冲突 id 列表（上游已升序去重）；理由走文案键。 */
    data class IdConflict(
        val conflictingIds: List<String>,
        val reasonKey: String,
    ) : HealthPanelDescriptor
}

/** 单条体检问题描述：宿主可直接渲染的问题条目；严重级 / 动作码原样取上游码。 */
data class HealthIssueDescriptor(
    val code: ProblemCode,
    val severity: Severity,
    val suggestion: SuggestionCode,
    val ids: List<String>,
    val totalCount: Int,
)

/**
 * 把上游体检结论映射为面板描述。四态穷尽；正常态问题清单为空时给空描述列表，
 * 不返回 null、不造占位条目。
 */
fun LibraryHealthScan.HealthReport.toHealthPanelDescriptor(): HealthPanelDescriptor = when (this) {
    is LibraryHealthScan.HealthReport.Valid -> HealthPanelDescriptor.Valid(
        issues = issues.map { it.toIssueDescriptor() },
        totalIssueCount = issues.size,
        headerKey = if (issues.isEmpty()) {
            WireReasonKeys.HEALTH_VALID_CLEAN
        } else {
            WireReasonKeys.HEALTH_VALID_WITH_ISSUES
        },
    )

    is LibraryHealthScan.HealthReport.EmptyLibrary -> HealthPanelDescriptor.EmptyLibrary

    is LibraryHealthScan.HealthReport.Overflow -> HealthPanelDescriptor.Overflow(
        bookCount = bookCount,
        upperBound = LibraryHealthScan.MAX_BOOK_COUNT,
        reasonKey = WireReasonKeys.HEALTH_OVERFLOW,
    )

    is LibraryHealthScan.HealthReport.IdConflict -> HealthPanelDescriptor.IdConflict(
        conflictingIds = conflictingIds,
        reasonKey = WireReasonKeys.HEALTH_ID_CONFLICT,
    )
}

/** 单条问题映射；上游中文明细句不下 wire。 */
private fun LibraryHealthScan.Issue.toIssueDescriptor(): HealthIssueDescriptor = HealthIssueDescriptor(
    code = code,
    severity = severity,
    suggestion = suggestion,
    ids = ids,
    totalCount = totalCount,
)

// ───────────────────────────── 二、封面角标面板 ─────────────────────────────

/**
 * 封面角标面板描述：与上游 [BadgeResult] 五态一一对应。上游解析后文案 / 兜底文案 /
 * 已拼装细节串不下 wire；宿主只读本层类型码、角位、优先级、配色语义位与文案键。
 */
sealed interface BadgePanelDescriptor {

    /** 正常裁决结果；badges 次序保持上游优先级降序 / 类型声明序。 */
    data class Ready(
        val badges: List<BadgeSlotDescriptor>,
        val dropped: List<BadgeDropDescriptor>,
        val fallbackTextKeys: List<String>,
    ) : BadgePanelDescriptor

    /** 不在书架：前置过滤态，不挂任何角标；不是错误态。 */
    data object NotInShelf : BadgePanelDescriptor

    /** 容量非法：maxCount < 0；交上层修容量入参，本层不猜默认值。 */
    data object InvalidCapacity : BadgePanelDescriptor

    /** 进度越界：非有限数或不在 0..1；不落截断默认值。 */
    data object InvalidProgress : BadgePanelDescriptor

    /** 时刻倒流：最后打开时刻晚于现在或为负；不回拨时钟。 */
    data object ClockBackward : BadgePanelDescriptor
}

/** 入选角标描述：封面单角标的纯数据槽位；tone 为 P1 五槽配色语义位，本层不持裸色值。 */
data class BadgeSlotDescriptor(
    val code: String,
    val corner: BadgeCorner,
    val preferredCorner: BadgeCorner,
    val displaced: Boolean,
    val priority: Int,
    val tone: BadgeTone,
    val textKey: String,
)

/** 落选候选留痕描述：解释该候选为何没进入选列表。 */
data class BadgeDropDescriptor(
    val code: String,
    val priority: Int,
    val reason: BadgeDropReason,
)

/** 把上游角标裁决结果映射为面板描述；合法但无入选角标时列表为空，不算错误态。 */
fun BadgeResult.toBadgePanelDescriptor(): BadgePanelDescriptor = when (this) {
    is BadgeResult.Ready -> BadgePanelDescriptor.Ready(
        badges = selected.map { it.toSlotDescriptor() },
        dropped = dropped.map { it.toDropDescriptor() },
        fallbackTextKeys = fallbackTextKeys,
    )

    BadgeResult.NotInShelf -> BadgePanelDescriptor.NotInShelf
    BadgeResult.InvalidCapacity -> BadgePanelDescriptor.InvalidCapacity
    BadgeResult.InvalidProgress -> BadgePanelDescriptor.InvalidProgress
    BadgeResult.ClockBackward -> BadgePanelDescriptor.ClockBackward
}

/** 入选角标映射：只取纯数据槽位；解析文案、兜底文案与已拼装细节串不下 wire。 */
private fun BookBadge.toSlotDescriptor(): BadgeSlotDescriptor = BadgeSlotDescriptor(
    code = type.code,
    corner = corner,
    preferredCorner = preferredCorner,
    displaced = displaced,
    priority = priority,
    tone = tone,
    textKey = textKey,
)

/** 落选留痕映射：类型码 / 优先级 / 落选原因原样透传。 */
private fun DroppedBadge.toDropDescriptor(): BadgeDropDescriptor = BadgeDropDescriptor(
    code = type.code,
    priority = priority,
    reason = reason,
)

// ───────────────────────────── 三、书架列表顺序 ─────────────────────────────

/**
 * 排序结论描述：与上游 [ShelfSortResult] 六态一一对应。上游最终次序完全透传；
 * 本层只补位置索引、胜出层级标注与缺值标记，不重排顺序。
 */
sealed interface ShelfOrderDescriptor {

    /** 排序成功：items 的 position 从 0 起，即上游列表下标。 */
    data class Ordered(
        val items: List<OrderedItemDescriptor>,
        val primaryKey: ShelfSortKey?,
        val secondaryKey: ShelfSortKey?,
    ) : ShelfOrderDescriptor

    /** 空书架：入参列表为空，无书可排；不出空组壳、不造占位书。 */
    data object EmptyShelf : ShelfOrderDescriptor

    /** 键非法：保留解析失败的原始键名备查；理由走文案键，不携带中文理由句。 */
    data class InvalidKey(
        val keyName: String,
        val reasonKey: String,
    ) : ShelfOrderDescriptor

    /** 键重复：主键与次键为同一键；同键再比不提供区分度。 */
    data class DuplicateKey(
        val primary: ShelfSortKey,
        val secondary: ShelfSortKey,
    ) : ShelfOrderDescriptor

    /** 手序重复：共用同一手序号的书籍交上层消歧；ids 按上游输入先后列出。 */
    data class DuplicateManualOrder(
        val manualOrder: Int,
        val ids: List<String>,
    ) : ShelfOrderDescriptor

    /** 置顶非法（占位态）：现有类型通道下运行时不可达，先占 sealed 分支。 */
    data object PinnedInvalid : ShelfOrderDescriptor
}

/** 单个列表项的顺序描述。 */
data class OrderedItemDescriptor(
    val position: Int,
    val id: String,
    val pinned: Boolean,
    val winner: SortWinner,
    val missingFields: List<MissingField>,
)

/** 胜出层级标注：只读相邻项按上游冻结层级口径（置顶 → 主键 → 次键 → 原输入次序）判定。 */
enum class SortWinner {
    /** 置顶压过排序键：置顶项恒在前。 */
    PINNED,

    /** 主键决出先后。 */
    PRIMARY,

    /** 主键并列，次键决出先后。 */
    SECONDARY,

    /** 主次键全部并列，按原输入下标兜底。 */
    STABLE_INDEX,

    /** 主键取值缺失，按上游缺值落尾口径排到末位层。 */
    MISSING_TAIL,
}

/** 排序键缺值标记：与上游缺值兜底口径一一对应。 */
enum class MissingField {
    /** 最近阅读时间戳缺失（null）。 */
    LAST_READ_TIME,

    /** 加入时间戳缺失（null）。 */
    ADDED_TIME,

    /** 书名空白。 */
    TITLE,

    /** 作者空白。 */
    AUTHOR,

    /** 自定义手序序号缺失（null）。 */
    MANUAL_ORDER,
}

/**
 * 把上游排序结论映射为顺序描述。
 *
 * @param request 排序请求：用于解析主键 / 次键枚举并标注胜出层级；映射不修改请求
 */
fun ShelfSortResult.toOrderDescriptor(request: ShelfSortRequest): ShelfOrderDescriptor {
    val primary = ShelfSortKey.fromName(request.primaryKey)
    val secondary = request.secondaryKey?.let { ShelfSortKey.fromName(it) }
    return when (this) {
        is ShelfSortResult.Sorted -> ShelfOrderDescriptor.Ordered(
            items = labelOrdered(books, primary, secondary, request),
            primaryKey = primary,
            secondaryKey = secondary,
        )

        ShelfSortResult.EmptyShelf -> ShelfOrderDescriptor.EmptyShelf

        is ShelfSortResult.InvalidKey -> ShelfOrderDescriptor.InvalidKey(
            keyName = keyName,
            reasonKey = WireReasonKeys.SORT_INVALID_KEY,
        )

        is ShelfSortResult.DuplicateKey -> ShelfOrderDescriptor.DuplicateKey(
            primary = this.primary,
            secondary = this.secondary,
        )

        is ShelfSortResult.DuplicateManualOrder -> ShelfOrderDescriptor.DuplicateManualOrder(
            manualOrder = manualOrder,
            ids = ids,
        )

        ShelfSortResult.PinnedInvalid -> ShelfOrderDescriptor.PinnedInvalid
    }
}

/** 逐项打标：次序以上游 books 为准，本层不重排；只补位置、胜出层级与缺值标记。 */
private fun labelOrdered(
    books: List<ShelfSortEntry>,
    primary: ShelfSortKey?,
    secondary: ShelfSortKey?,
    request: ShelfSortRequest,
): List<OrderedItemDescriptor> = books.mapIndexed { index, book ->
    OrderedItemDescriptor(
        position = index,
        id = book.id,
        pinned = book.pinned,
        winner = winnerFor(books, index, book, primary, secondary, request),
        missingFields = missingFieldsOf(book),
    )
}

/** 判定当前项相对前一项的胜出层级；首项直接按主键 / 置顶口径标注。 */
private fun winnerFor(
    books: List<ShelfSortEntry>,
    index: Int,
    book: ShelfSortEntry,
    primary: ShelfSortKey?,
    secondary: ShelfSortKey?,
    request: ShelfSortRequest,
): SortWinner {
    val prev = books.getOrNull(index - 1) ?: return firstWinner(book, primary)
    if (book.pinned != prev.pinned) return SortWinner.PINNED

    if (primary != null) {
        if (primaryFieldMissing(book, primary)) return SortWinner.MISSING_TAIL
        if (compareMirror(prev, book, primary, request.primaryDirection) != 0) {
            return SortWinner.PRIMARY
        }
    }
    if (secondary != null && compareMirror(prev, book, secondary, request.secondaryDirection) != 0) {
        return SortWinner.SECONDARY
    }
    return SortWinner.STABLE_INDEX
}

/** 首项无相邻前驱：置顶项标 PINNED，否则按主键在否标注 PRIMARY / STABLE_INDEX。 */
private fun firstWinner(book: ShelfSortEntry, primary: ShelfSortKey?): SortWinner = when {
    book.pinned -> SortWinner.PINNED
    primary == null -> SortWinner.STABLE_INDEX
    primaryFieldMissing(book, primary) -> SortWinner.MISSING_TAIL
    else -> SortWinner.PRIMARY
}

/** 主键取值是否缺失：时间 null / 文本空白 / 手序 null；进度键类型内不设缺失态。 */
private fun primaryFieldMissing(book: ShelfSortEntry, key: ShelfSortKey): Boolean = when (key) {
    ShelfSortKey.LAST_READ -> book.lastReadTime == null
    ShelfSortKey.ADDED_TIME -> book.addedTime == null
    ShelfSortKey.TITLE -> book.title.isBlank()
    ShelfSortKey.AUTHOR -> book.author.isBlank()
    ShelfSortKey.PROGRESS -> false
    ShelfSortKey.MANUAL_ORDER -> book.manualOrder == null
}

/** 缺值标记汇总：逐项列出在哪些排序键上取值缺失。 */
private fun missingFieldsOf(book: ShelfSortEntry): List<MissingField> = buildList {
    if (book.lastReadTime == null) add(MissingField.LAST_READ_TIME)
    if (book.addedTime == null) add(MissingField.ADDED_TIME)
    if (book.title.isBlank()) add(MissingField.TITLE)
    if (book.author.isBlank()) add(MissingField.AUTHOR)
    if (book.manualOrder == null) add(MissingField.MANUAL_ORDER)
}

/**
 * 只读相邻比较镜像：口径回源 [ShelfSortPlanner] 冻结层级（时间 / 文本 / 进度 / 手序支路），
 * 仅用于胜出层级标注；不就地改动入参、不产生新次序。
 */
private fun compareMirror(a: ShelfSortEntry, b: ShelfSortEntry, key: ShelfSortKey, dir: SortDirection): Int = when (key) {
    ShelfSortKey.LAST_READ -> compareTimeMirror(a.lastReadTime, b.lastReadTime, dir)
    ShelfSortKey.ADDED_TIME -> compareTimeMirror(a.addedTime, b.addedTime, dir)
    ShelfSortKey.TITLE -> compareTextMirror(a.title, b.title, dir)
    ShelfSortKey.AUTHOR -> compareTextMirror(a.author, b.author, dir)
    ShelfSortKey.PROGRESS -> applyDirMirror(a.progress.compareTo(b.progress), dir)
    ShelfSortKey.MANUAL_ORDER -> compareManualMirror(a, b, dir)
}

/** 时间镜像比较：双侧缺失并列；单侧缺失恒排末位（升降序皆然）。 */
private fun compareTimeMirror(a: Long?, b: Long?, dir: SortDirection): Int {
    if (a == null && b == null) return 0
    if (a == null) return 1
    if (b == null) return -1
    return applyDirMirror(a.compareTo(b), dir)
}

/** 文本镜像比较：双侧空白并列；单侧空白恒排末位。 */
private fun compareTextMirror(a: String, b: String, dir: SortDirection): Int {
    val aBlank = a.isBlank()
    val bBlank = b.isBlank()
    if (aBlank && bBlank) return 0
    if (aBlank) return 1
    if (bBlank) return -1
    return applyDirMirror(a.trim().compareTo(b.trim()), dir)
}

/** 手序镜像比较：有手序层居前，无手序层按加入时间兜底。 */
private fun compareManualMirror(a: ShelfSortEntry, b: ShelfSortEntry, dir: SortDirection): Int {
    val aTier = if (a.manualOrder == null) MISSING_TIER else PRESENT_TIER
    val bTier = if (b.manualOrder == null) MISSING_TIER else PRESENT_TIER
    if (aTier != bTier) return aTier.compareTo(bTier)
    return if (aTier == PRESENT_TIER) {
        applyDirMirror((a.manualOrder ?: 0).compareTo(b.manualOrder ?: 0), dir)
    } else {
        compareTimeMirror(a.addedTime, b.addedTime, dir)
    }
}

/** 方向反转：降序取负，升序原样。 */
private fun applyDirMirror(cmp: Int, dir: SortDirection): Int =
    if (dir == SortDirection.ASC) cmp else -cmp

/** 有手序层序号：居前。 */
private const val PRESENT_TIER: Int = 0

/** 无手序层序号：居后，按加入时间兜底。 */
private const val MISSING_TIER: Int = 1
