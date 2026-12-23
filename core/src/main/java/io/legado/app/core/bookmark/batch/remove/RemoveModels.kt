package io.legado.app.core.bookmark.batch.remove

/**
 * 批量删除（remove）子包纯数据模型：入参快照、删除明细、按书分组与跳过留痕。
 *
 * 为什么单列模型件：模型只承载不可变值与封闭分类；分组 / 校验 / 门面分件后，
 * 单测可直接构造模型断言分组归属与计数。本包类型 FQN 落在
 * `core.bookmark.batch.remove` 下，与既有 `core.host.bookmarkmark` 内的近名类型隔离。
 */

/**
 * 跳过原因封闭分类：穷尽无遗漏，新增情形必须先补枚举值。
 *
 * @param rank 稳定排序权重：跳过清单排序只认权重，不认输入先后。
 */
enum class RemoveSkipReason(val rank: Int) {
    /** 选择 id 为空串：身份不存在，无法定位，不计入删除。 */
    BLANK_ID(0),

    /** 重复选中：同一 id 第二次及以后出现只认首次，删除计数不翻倍。 */
    DUPLICATE_SELECTION(1),

    /** 快照查无此 id：越界 / 已被外部删除，剔除并留痕。 */
    NOT_FOUND(2),
}

/**
 * 书签快照（只读入参，本包不回写库表）。
 *
 * @param id 书签唯一标识。
 * @param bookId 所属书标识；跨书混选时删除明细按此归组。
 * @param chapterIndex 所在章节序号（从 0 起）。
 * @param color 书签颜色整数（ARGB 裸值）。
 */
data class RemoveBookmark(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val color: Int,
)

/**
 * 一条待删除明细：门面产出后交接线层真正落库删除，本包不执行删除。
 *
 * @param id 书签 id。
 * @param bookId 所属书标识。
 * @param chapterIndex 所在章节序号。
 * @param color 书签颜色（随明细带出，便于回执核对）。
 */
data class RemovedEntry(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val color: Int,
)

/**
 * 按书归组的删除明细：跨书混选时同一本书的条目收进同一组。
 *
 * @param bookId 所属书标识。
 * @param entries 该书内待删除条目（按章节序号 → id 稳定排序）。
 */
data class RemoveGroup(
    val bookId: String,
    val entries: List<RemovedEntry>,
)

/**
 * 被跳过的选择项：未计入删除，带原因与明细留痕。
 *
 * @param id 选择项 id；空白时用选择序号定位（`sel#N`）。
 * @param reason 跳过原因分类。
 * @param detail 人类可读明细。
 */
data class RemoveSkipped(
    val id: String,
    val reason: RemoveSkipReason,
    val detail: String,
)

/**
 * 删除汇总：可直接当批量删除确认回执的数据源。
 *
 * @param deletedCount 实际待删除书签条数。
 * @param bookCount 涉及的不同书本数（跨书混选时按去重 bookId 计）。
 * @param groups 按书分组清单（按 bookId 升序）。
 * @param skipped 跳过清单（按原因权重 → id 稳定排序）。
 * @param nowMs 调用方传入时间戳；本包不读系统钟。
 */
data class RemoveSummary(
    val deletedCount: Int,
    val bookCount: Int,
    val groups: List<RemoveGroup>,
    val skipped: List<RemoveSkipped>,
    val nowMs: Long,
)

/**
 * 删除封闭结论：已出汇总 / 空选择 / 全部被跳过，三态互斥，禁 `null` 兜底。
 */
sealed interface RemoveResult {

    /** 删除完成：[summary] 为稳定排序后的汇总。 */
    data class Done(val summary: RemoveSummary) : RemoveResult

    /** 空选择：选择集合为空；不进入逐项归类，不出删除回执，不崩。 */
    data class EmptySelection(val reason: String) : RemoveResult

    /** 全部被跳过：选择非空但没有任何条目计入删除；[skipped] 带原因留痕。 */
    data class AllSkipped(val skipped: List<RemoveSkipped>, val reason: String) : RemoveResult
}
