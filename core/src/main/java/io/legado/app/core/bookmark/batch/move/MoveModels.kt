package io.legado.app.core.bookmark.batch.move

/**
 * 批量搬章（move）子包纯数据模型：入参快照、位移明细、合并冲突与跳过留痕。
 *
 * 为什么单列模型件：模型只承载不可变值与封闭分类；位移 / 合并 / 门面分件后，
 * 单测可直接构造模型断言钳位与冲突归属。本包类型 FQN 落在
 * `core.bookmark.batch.move` 下，与既有 `core.compute.BookmarkRelocator` 的近名类型隔离。
 */

/**
 * 跳过 / 冲突原因封闭分类：穷尽无遗漏，新增情形必须先补枚举值。
 *
 * @param rank 稳定排序权重：跳过清单排序只认权重，不认输入先后。
 */
enum class MoveSkipReason(val rank: Int) {
    /** 选择 id 为空串：身份不存在，无法定位，不计入搬章。 */
    BLANK_ID(0),

    /** 重复选中：同一 id 第二次及以后出现只认首次，计数不翻倍。 */
    DUPLICATE_SELECTION(1),

    /** 快照查无此 id：越界 / 已被外部删除，剔除并留痕。 */
    NOT_FOUND(2),

    /** 目标章已有同类书签：合并保首条，本条冲突留痕（不进 relocated 清单）。 */
    MERGED_CONFLICT(3),
}

/**
 * 书签快照（只读入参，本包不回写库表）。
 *
 * @param id 书签唯一标识。
 * @param bookId 所属书标识；冲突判重按「书 + 目标章」归键。
 * @param chapterIndex 所在章节序号（从 0 起）。
 * @param color 书签颜色整数（ARGB 裸值）。
 */
data class MoveBookmark(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val color: Int,
)

/**
 * 一条位移明细：章节由 [fromChapter] 搬到 [toChapter]。
 *
 * @param id 书签 id。
 * @param bookId 所属书标识。
 * @param fromChapter 原章节序号。
 * @param toChapter 位移后章节序号（越界已钳到最近有效章）。
 * @param color 书签颜色（随明细带出）。
 * @param clamped 是否因越界被钳位；false 表示位移后仍在有效章区间内。
 */
data class RelocatedEntry(
    val id: String,
    val bookId: String,
    val fromChapter: Int,
    val toChapter: Int,
    val color: Int,
    val clamped: Boolean,
)

/**
 * 合并冲突留痕：目标章已被占，保首条，后到者并入并记录。
 *
 * @param id 后到的冲突书签 id。
 * @param bookId 所属书标识。
 * @param targetChapter 冲突发生的目标章序号。
 * @param keptId 被保留的首条书签 id（基线原位书签或先到的位移书签）。
 * @param detail 人类可读明细：为何合并、保了哪一条。
 */
data class MergeConflict(
    val id: String,
    val bookId: String,
    val targetChapter: Int,
    val keptId: String,
    val detail: String,
)

/**
 * 被跳过的选择项：未计入搬章，带原因与明细留痕。
 *
 * @param id 选择项 id；空白时用选择序号定位（`sel#N`）。
 * @param reason 跳过原因分类。
 * @param detail 人类可读明细。
 */
data class MoveSkipped(
    val id: String,
    val reason: MoveSkipReason,
    val detail: String,
)

/**
 * 搬章汇总：可直接当批量搬章确认回执的数据源。
 *
 * @param movedCount 实际位移的书签条数。
 * @param clampedCount 位移后越界、被钳到最近有效章的条数。
 * @param mergedCount 因目标章已存在同类书签而合并保首条的冲突条数。
 * @param relocated 位移明细（按 id 升序，同输入两次顺序一致）。
 * @param conflicts 合并冲突清单（按 bookId → 目标章 → id 稳定排序）。
 * @param skipped 跳过清单（按原因权重 → id 稳定排序）。
 * @param nowMs 调用方传入时间戳；本包不读系统钟。
 */
data class MoveSummary(
    val movedCount: Int,
    val clampedCount: Int,
    val mergedCount: Int,
    val relocated: List<RelocatedEntry>,
    val conflicts: List<MergeConflict>,
    val skipped: List<MoveSkipped>,
    val nowMs: Long,
)

/**
 * 搬章封闭结论：已出汇总 / 空选择，两态互斥，禁 `null` 兜底。
 */
sealed interface MoveResult {

    /** 搬章完成：[summary] 为稳定排序后的汇总。 */
    data class Done(val summary: MoveSummary) : MoveResult

    /** 空选择：选择集合为空；不进入逐项归类，不出位移回执，不崩。 */
    data class EmptySelection(val reason: String) : MoveResult
}
