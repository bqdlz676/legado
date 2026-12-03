package io.legado.app.core.shelf

/**
 * 书架网格架位排布状态机 · 阈值集中表（WB223，纯 Kotlin，平台无关）。
 *
 * 为什么独立成表：列数 / 行数合法区间是排布器与单测共同引用的口径，规则代码内禁散落魔法数；
 * 规格有出处的逐条锚到 `规格文件:行号`，规格未给的标「兜底」并写明取值理由（W21）。
 *
 * 分域：本表只管「每行几列、每页几行」的合法边界；列数自适应推算归
 * `app/src/main/java/io/legado/app/ui/main/GridColumnState.kt` 与
 * `app/src/main/java/io/legado/app/ui/main/GridColumnResolver.kt`，本件不按屏宽推列数。
 */
object ShelfRowPackThresholds {

    /**
     * 每行列数下限（含）：1。
     *
     * 锚点（W21）：单列是极窄宽度下的降级出口，口径参照同仓字体预览网格下限
     * `app/src/main/java/io/legado/app/ui/font/FontPreviewGridLayout.kt:15`
     * （`FontPreviewGridSpec.MIN_COLUMNS = 1`）。
     */
    const val COLUMNS_MIN: Int = 1

    /**
     * 每行列数上限（含）：8。
     *
     * 兜底理由（W21）：书架页规格 `docs/落文-规格切片/切片-10-书架页.md` 全文为竖排卡片
     * 排布与进度口径，未给网格列数上沿；`docs/落文-规格切片/切片-25-卡片设计规格.md:27`
     * 仅载「栅格 3 列间距 8dp」一种参考档。书架卡片需容竖排书名 22sp 与作者 11sp
     * （切片-10 原文），列过窄不可读；上限取 8，比同仓字体预览上限 6
     * （`FontPreviewGridLayout.kt:21` `MAX_COLUMNS = 6`）略放宽，预留横屏宽档。规格补列数
     * 上沿条文后以规格为准并回填本锚行。
     */
    const val COLUMNS_MAX: Int = 8

    /**
     * 每页行数下限（含）：1。
     *
     * 兜底理由（W21）：书架页规格未给每页行数下限；单行页是条目极少或极矮屏高的降级出口，
     * 口径与列数下限同理由。调参只改本常量与对应单测。
     */
    const val ROWS_PER_PAGE_MIN: Int = 1

    /**
     * 每页行数上限（含）：8。
     *
     * 兜底理由（W21）：规格未给书架每页行数上沿；参照同仓字体预览默认每页 4 行
     * （`FontPreviewGridLayout.kt:45` `DEFAULT_ROWS_PER_PAGE = 4`），书架竖排卡片单卡
     * 高约屏高 0.42（`docs/落文-规格切片/切片-25-卡片设计规格.md:20`），一屏容不下太多行，
     * 8 行作为密度上沿兜底，防极端屏高下入参失控。规格补行数条文后回填本锚行。
     */
    const val ROWS_PER_PAGE_MAX: Int = 8
}

/**
 * 架位排布拒绝原因码封闭集合：合法边界输入被挡回，记忆仍可信；明细文案进
 * [ShelfRowPackState.Rejected.detail]。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；码本身不散落魔法字符串。
 */
enum class ShelfRowPackRejectReason {

    /** 条目总数为负：总数不可为负，交调用方修正数据源，不按 0 兜底成空集。 */
    TOTAL_COUNT_NEGATIVE,

    /** 每行列数不在 [ShelfRowPackThresholds.COLUMNS_MIN, COLUMNS_MAX] 闭区间。 */
    COLUMNS_OUT_OF_RANGE,

    /** 每页行数不在 [ShelfRowPackThresholds.ROWS_PER_PAGE_MIN, ROWS_PER_PAGE_MAX] 闭区间。 */
    ROWS_PER_PAGE_OUT_OF_RANGE,
}

/**
 * 页索引夹取方向：请求页越界时夹到首页 / 末页，并在排布态上显式留痕。
 *
 * 〔取舍说明〕页索引越界走夹取而非硬失败：书架翻页手势偶发越界（条目收缩后旧页号悬空、
 * 快速连点翻页）不应打断浏览；夹到边界页并以 [clamped] 与方向留痕，接入层可据此纠正
 * 手势态。几何非法（列数 / 行数 / 总数）仍走 [ShelfRowPackState.Rejected] 硬拒绝，不夹取。
 * 夹取口径与 `core/src/main/java/io/legado/app/core/index/PageScrollMapper.kt` 的偏移夹取
 * 一致：夹边界 + 方向痕，不静默落在合法页而不留痕。
 */
enum class ShelfRowPackClampDirection {

    /** 请求页在合法区间内，未夹取。 */
    NONE,

    /** 请求页 < 0，夹到首页（第 0 页）。 */
    TO_FIRST,

    /** 请求页 ≥ 总页数，夹到末页。 */
    TO_LAST,
}

/**
 * 排布后单一行的条目区间（不可变）。
 *
 * 区间口径：[startIndex, endIndex) 为全量条目序号的半开区间；[filledCount] 为本行实条目数，
 * [capacity] 为本行格位数（= 列数），[emptySlots] 为本行余位，供 UI 在末行渲染占位卡片。
 * 整行为空的尾行（仅可能出现在末页）同样成条，`filledCount = 0`、`emptySlots = capacity`，
 * 区间两端相同，不省略。
 *
 * @param rowIndexInPage 页内行序号，从 0 起。
 * @param startIndex 本行首条在全量条目序列中的下标（含）。
 * @param endIndex 本行末条之后的下标（不含）。
 * @param filledCount 本行实条目数。
 * @param capacity 本行格位数，等于列数。
 * @param emptySlots 本行余位数 = capacity - filledCount。
 */
data class ShelfRowPackRowInterval(
    val rowIndexInPage: Int,
    val startIndex: Int,
    val endIndex: Int,
    val filledCount: Int,
    val capacity: Int,
    val emptySlots: Int,
)

/**
 * 书架网格架位排布状态机封闭状态（纯 JVM 内核件）。
 *
 * 〔职责〕给定条目总数、每行列数、每页行数、当前页索引，产出总页数、本页各行区间、本页余位
 * 与末页余位；非法输入落显式拒绝分支，空集落空态。本件不读时钟、不读网络、不读写存储、
 * 不起线程，不持有视图状态，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界分工冻结在本件〕
 * - 列数 / 行数合法区间越界：落 [Rejected]，不静默夹到边界值；总数为负同样拒绝。
 * - 总数为 0：落 [Empty]，不按单页空态兜底。
 * - 页索引越界：夹取首页 / 末页并标 [Packed.clamped] 与 [Packed.clampDirection]，非硬失败。
 * - 末页余位 [Packed.lastPageTrailingSlots] 必须给出，供 UI 在末页渲染占位格；本页余位
 *   [Packed.pageTrailingSlots] 同口径给出。
 *
 * 〔不可变承诺〕所有进入状态的数值快照复制；同一输入两次排布逐字段一致（幂等）；不抛运行时
 * 异常，非法输入一律落封闭 [Rejected] 分支，禁 `null`、禁默认值兜底、禁静默降级。
 */
sealed interface ShelfRowPackState {

    /** 空集：条目总数为 0，无页、无行区间；与拒绝态互斥。 */
    data object Empty : ShelfRowPackState

    /**
     * 非法输入拒绝态：携带结构化原因码、明细文案与原始入参，便于接入层对账与修正。
     *
     * @param reason 拒绝原因码，见 [ShelfRowPackRejectReason]。
     * @param detail 人读明细，说明哪个入参越界、合法区间是什么；不含平台文案。
     * @param totalCount 原始条目总数（未修正）。
     * @param columns 原始列数（未修正）。
     * @param rowsPerPage 原始每页行数（未修正）。
     * @param requestedPage 原始请求页索引（未修正）。
     */
    data class Rejected(
        val reason: ShelfRowPackRejectReason,
        val detail: String,
        val totalCount: Int,
        val columns: Int,
        val rowsPerPage: Int,
        val requestedPage: Int,
    ) : ShelfRowPackState

    /**
     * 排布完成态：本页各行区间与余位均可直接交给渲染层。
     *
     * @param totalCount 全量条目总数（> 0）。
     * @param columns 每行列数（合法区间内）。
     * @param rowsPerPage 每页行数（合法区间内）。
     * @param capacityPerPage 单页容量 = columns × rowsPerPage。
     * @param pageCount 总页数；totalCount > 0 时至少 1 页。
     * @param requestedPage 原始请求页索引（夹取前）。
     * @param currentPage 夹取后的实际页索引，闭区间 [0, pageCount - 1]。
     * @param clamped 请求页是否被夹取；未越界为 false。
     * @param clampDirection 夹取方向，见 [ShelfRowPackClampDirection]。
     * @param rows 本页逐行区间，长度 = rowsPerPage；尾行可能整行为空。
     * @param pageFilledCount 本页实条目数。
     * @param pageTrailingSlots 本页余位数 = capacityPerPage - pageFilledCount。
     * @param lastPageTrailingSlots 末页余位数 = capacityPerPage - 末页实条目数；末页满时为 0。
     */
    data class Packed(
        val totalCount: Int,
        val columns: Int,
        val rowsPerPage: Int,
        val capacityPerPage: Int,
        val pageCount: Int,
        val requestedPage: Int,
        val currentPage: Int,
        val clamped: Boolean,
        val clampDirection: ShelfRowPackClampDirection,
        val rows: List<ShelfRowPackRowInterval>,
        val pageFilledCount: Int,
        val pageTrailingSlots: Int,
        val lastPageTrailingSlots: Int,
    ) : ShelfRowPackState
}
