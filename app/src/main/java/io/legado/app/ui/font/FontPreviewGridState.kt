package io.legado.app.ui.font

/**
 * 字体预览网格排布状态机 · 状态 / 事件 / 拒绝原因契约（WB29，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明 sealed 状态、事件、拒绝原因码与预览格数据模型；
 * 列数推算、页数计算、切页与重排的纯规则收口在 [FontPreviewGridLayout] 的 reduce 内，
 * 本层不持有可变状态、不接平台类型、不读全局配置。
 *
 * 边界口径：空字体集落 [Empty]；几何入参非法落 [Rejected] 并携带结构化原因；
 * 超量条目截断落 [Truncated]；不存在 null 兜底、不存在静默空白态。
 */

/**
 * 待排布的字体预览条目输入快照（不可变）。
 *
 * @param id 字体稳定标识（路径 / 资产名 / 系统族名），用于预览格去重与回填。
 * @param name 展示名（文件名或字体族名），原样带到预览格。
 */
data class FontPreviewInput(
    val id: String,
    val name: String,
)

/**
 * 排布后的单个预览格：字号档与预览文案按条目序号循环取样，取样规则集中在
 * [FontPreviewGridLayout]，本模型只承载结果。
 *
 * @param id 沿用输入条目 [FontPreviewInput.id]。
 * @param name 沿用输入条目 [FontPreviewInput.name]。
 * @param sizeTierIndex 字号档序号（在 `SIZE_TIERS_SP` 内按序循环取样）。
 * @param sizeSp 该格使用的字号（sp，取值来自字号档表）。
 * @param previewText 该格预览文案（按序循环取样）。
 */
data class FontPreviewCell(
    val id: String,
    val name: String,
    val sizeTierIndex: Int,
    val sizeSp: Int,
    val previewText: String,
)

/**
 * 状态机拒绝原因码：每个非法几何分支一枚显式码；不存在裸字符串原因、不存在 null 兜底。
 */
enum class GridRejectReason {

    /** 可用宽度为负：宽度不可为负，交调用方修正布局测量值。 */
    NEGATIVE_AVAILABLE_WIDTH,

    /** 每页行数 ≤0：分页容量无法成立，交调用方修正行数入参。 */
    NON_POSITIVE_ROWS_PER_PAGE,
}

/**
 * 状态机状态。五态覆盖：空 / 已排布 / 已分页 / 超量截断 / 拒绝。
 * 所有可失败分支都携带原因或明细，不出现静默空白态。
 */
sealed interface FontPreviewGridState {

    /**
     * 空：输入字体集为空，不产出空网格假装成功；上层据此渲染空态引导。
     */
    object Empty : FontPreviewGridState

    /**
     * 已排布：列数与页数已定，尚未选定当前页。
     *
     * @param columns 列数（钳制在列数下限与上限之间）。
     * @param rowsPerPage 每页行数（排布时入参原样保留，供后续切页切片）。
     * @param pages 总页数；条目为 0 时不会进入本分支。
     * @param totalCount 参与排布的条目数（截断后口径）。
     * @param capped 是否发生超量截断。
     * @param cells 本网格全部预览格，按输入顺序排列。
     */
    data class Arranged(
        val columns: Int,
        val rowsPerPage: Int,
        val pages: Int,
        val totalCount: Int,
        val capped: Boolean,
        val cells: List<FontPreviewCell>,
    ) : FontPreviewGridState

    /**
     * 已分页：在已排布网格上选定当前页，携带当前页序号与本页预览格。
     *
     * @param columns 列数（与排布口径一致）。
     * @param rowsPerPage 每页行数（排布时入参原样保留，供重排后重切本页）。
     * @param pages 总页数。
     * @param currentPage 当前页序号，闭区间 [0, pages - 1]。
     * @param capped 是否发生超量截断。
     * @param cells 本网格全部预览格（重排 / 翻页后据此重切本页）。
     * @param pageCells 当前页预览格，按网格顺序排列。
     */
    data class Paged(
        val columns: Int,
        val rowsPerPage: Int,
        val pages: Int,
        val currentPage: Int,
        val capped: Boolean,
        val cells: List<FontPreviewCell>,
        val pageCells: List<FontPreviewCell>,
    ) : FontPreviewGridState

    /**
     * 超量截断：原始条目数超过预览上限，截断到保留数后再排布；截断是显式分支，
     * 不静默丢弃尾部条目。
     *
     * @param originalCount 截断前原始条目数。
     * @param keptCount 截断后保留的条目数（= 预览上限）。
     * @param cap 本次使用的预览上限。
     * @param columns 截断后网格列数。
     * @param rowsPerPage 每页行数（排布时入参原样保留，供后续切页切片）。
     * @param pages 截断后网格总页数。
     * @param capped 恒为 true，标记本分支由超量截断进入。
     * @param cells 截断保留下来的预览格，按输入顺序排列。
     */
    data class Truncated(
        val originalCount: Int,
        val keptCount: Int,
        val cap: Int,
        val columns: Int,
        val rowsPerPage: Int,
        val pages: Int,
        val capped: Boolean,
        val cells: List<FontPreviewCell>,
    ) : FontPreviewGridState

    /**
     * 拒绝：几何入参非法，[reason] 为结构化原因码，[detail] 带回触发分支的关键数值。
     *
     * @param reason 拒绝原因码，见 [GridRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值，便于上层定位测量问题。
     * @param availableWidth 原样回传的可用宽度（非法时保留原值）。
     * @param rowsPerPage 原样回传的每页行数（非法时保留原值）。
     */
    data class Rejected(
        val reason: GridRejectReason,
        val detail: String,
        val availableWidth: Int,
        val rowsPerPage: Int,
    ) : FontPreviewGridState
}

/**
 * 状态机事件。排布所需字体集在 [LayoutRequested] 内带入；
 * 翻页与重排由后续事件在既有状态上迁移，本层不直接读注册表 / 测量框架。
 */
sealed interface FontPreviewGridEvent {

    /**
     * 请求按可用宽度与每页行数排布字体集；首次进入或字体集整体刷新时发出。
     *
     * @param fonts 待排布字体条目；空集落 [FontPreviewGridState.Empty]。
     * @param availableWidth 可用宽度（dp）；负值落 [GridRejectReason.NEGATIVE_AVAILABLE_WIDTH]。
     * @param rowsPerPage 每页行数；≤0 落 [GridRejectReason.NON_POSITIVE_ROWS_PER_PAGE]。
     */
    data class LayoutRequested(
        val fonts: List<FontPreviewInput>,
        val availableWidth: Int,
        val rowsPerPage: Int,
    ) : FontPreviewGridEvent

    /**
     * 在当前排布上选定页码；越界页号钳回闭区间 [0, pages - 1]。
     *
     * @param page 期望页序号；负数按 0 钳回，超末页按末页钳回。
     */
    data class PageRequested(val page: Int) : FontPreviewGridEvent

    /**
     * 旋转 / 宽度变化：按新宽度与新行数重排，保留当前页并钳回重排后的有效范围；
     * 不丢弃既有预览格，只重算列数、页数与本页切片。
     *
     * @param availableWidth 重排后的可用宽度（dp）。
     * @param rowsPerPage 重排后的每页行数。
     */
    data class RelayoutRequested(
        val availableWidth: Int,
        val rowsPerPage: Int,
    ) : FontPreviewGridEvent
}
