package io.legado.app.core.bookmark.batch.recolor

/**
 * 批量改色（recolor）子包纯数据模型：入参快照、留痕跳过项、改色明细与汇总。
 *
 * 为什么单列模型件：模型只承载不可变值与封闭分类，不含任何分支逻辑；
 * 与校验 / 规划 / 门面分件后，单测可直接构造模型断言，不必绕开工况分支。
 * 本包全部类型 FQN 落在 `core.bookmark.batch.recolor` 下，与既有
 * `core.annotate.BookmarkCluster`、`core.compute.BookmarkRelocator` 的同名近名类型隔离。
 */

/**
 * 跳过原因封闭分类：穷尽无遗漏，新增情形必须先补枚举值，避免裸字符串口径漂移。
 *
 * @param rank 稳定排序权重：按处理先后与严重度排，跳过清单排序只认权重不认输入序。
 */
enum class RecolorSkipReason(val rank: Int) {
    /** 选择 id 为空串：身份不存在，无法定位书签，不计入改色。 */
    BLANK_ID(0),

    /** 重复选中：同一 id 第二次及以后出现只认首次，计数不翻倍。 */
    DUPLICATE_SELECTION(1),

    /** 快照里查无此 id：越界 / 已被外部删除，剔除并留痕。 */
    NOT_FOUND(2),

    /** 目标色与当前色相同：无写值必要，跳过不产生改色明细。 */
    ALREADY_SAME_COLOR(3),
}

/**
 * 书签快照（只读入参，本包不回写库表）。
 *
 * @param id 书签唯一标识；空白 id 的快照项不参与改色定位。
 * @param bookId 所属书标识；跨书混选时明细按此归组留痕。
 * @param chapterIndex 所在章节序号（从 0 起）；改色不改章节，仅随明细带出。
 * @param color 当前颜色整数（ARGB 裸值，不绑平台颜色工具类）。
 */
data class RecolorBookmark(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val color: Int,
)

/**
 * 被跳过的选择项：未产生写值，带原因与人类可读明细，可回源核对。
 *
 * @param id 选择项 id；空白时用选择序号定位（`sel#N`）。
 * @param reason 跳过原因分类。
 * @param detail 明细说明：为何跳过、原值 / 目标值各是什么。
 */
data class RecolorSkipped(
    val id: String,
    val reason: RecolorSkipReason,
    val detail: String,
)

/**
 * 一条有效改色明细：从 [fromColor] 写到 [toColor]。
 *
 * @param id 书签 id。
 * @param bookId 所属书标识。
 * @param chapterIndex 所在章节序号（改色不动章节，原样带出）。
 * @param fromColor 改前颜色。
 * @param toColor 改后颜色（即本次批量目标色）。
 */
data class RecolorChange(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val fromColor: Int,
    val toColor: Int,
)

/**
 * 改色汇总：可直接当批量改色确认回执的数据源。
 *
 * @param changedCount 实际产生写值的书签数。
 * @param unchangedCount 与目标色相同、跳过不写的书签数。
 * @param changes 改色明细（按 id 升序，同输入两次顺序一致）。
 * @param skipped 跳过清单（按原因权重 → id 稳定排序）。
 * @param nowMs 调用方传入的时间戳；本包不读系统钟，保证纯函数确定性。
 */
data class RecolorSummary(
    val changedCount: Int,
    val unchangedCount: Int,
    val changes: List<RecolorChange>,
    val skipped: List<RecolorSkipped>,
    val nowMs: Long,
)

/**
 * 改色封闭结论：已出汇总 / 空选择，两态互斥，禁 `null` 兜底。
 */
sealed interface RecolorResult {

    /** 改色完成：[summary] 为稳定排序后的汇总。 */
    data class Done(val summary: RecolorSummary) : RecolorResult

    /** 空选择：选择集合为空；不进入逐项归类，不出写值回执。 */
    data class EmptySelection(val reason: String) : RecolorResult
}
