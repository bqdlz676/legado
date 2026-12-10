package io.legado.app.core.shelf

/**
 * 书架网格几何快照：拖拽落点换算所依赖的版面参数，全部由接入层测量后注入，core 不自取尺寸。
 *
 * 〔职责边界〕本件只承载换算所需的几何量；卡片文案、进度、徽标归展示与 [ShelfBadgeState]，
 * 自动排序策略归 [ShelfOrderPolicy]，手动重排后的序列裁决归 [ShelfReorderMachine]，互不引用私有符号。
 *
 * @param columns 每行卡片列数；必须为正，否则由 [DragInsertResolver] 拒收
 * @param rowHeight 单行卡片高度（与坐标同一度量单位）；必须为正，否则拒收
 * @param spacing 卡片横向 / 纵向间距（同一度量单位）
 * @param pageOffset 当前页顶部在整书中的纵向偏移，用于把落点坐标归算到页内
 * @param pageHeight 单页可容纳的纵向高度；用于判定落点是否跨页，必须为正
 */
data class DragGridGeometry(
    val columns: Int,
    val rowHeight: Double,
    val spacing: Double,
    val pageOffset: Double,
    val pageHeight: Double,
)

/**
 * 书架网格条目快照：稳定标识 + 在网格中的行列位置；不携带书名 / 进度等展示字段。
 *
 * @param id 条目稳定标识；全书架内唯一，空白 id 由 [DragInsertResolver] 拒收
 * @param row 条目当前所在网格行（从 0 起）
 * @param column 条目当前所在网格列（从 0 起）
 */
data class DragInsertItem(
    val id: String,
    val row: Int,
    val column: Int,
)

/**
 * 拖拽插入位事件封闭集合；机器只认本集合，视觉 / 接入层不得就地改槽位顺序。
 *
 * 事件不持有平台类型：坐标为纯 [Double]，条目为不可变快照；接入层负责把指针事件归一成本事件。
 */
sealed interface DragInsertEvent {

    /**
     * 指针拖至某坐标：携带被拖拽条目快照与当前落点坐标。
     *
     * @param x 落点横向坐标（与几何同一度量单位）；非有限值由机器拒收
     * @param y 落点纵向坐标（与几何同一度量单位）；非有限值由机器拒收
     * @param source 被拖拽条目；空白标识 / 不在书目内由机器拒收
     */
    data class DragAt(
        val x: Double,
        val y: Double,
        val source: DragInsertItem,
    ) : DragInsertEvent
}

/**
 * 拖拽插入位拒绝原因码封闭集合：非法边界输入被显式挡回，不静默忽略也不造空白壳。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；细节文案进 [DragInsertState.Rejected.detail]。
 */
enum class DragInsertRejectReason {

    /** 列数非正：网格无法分行分列，几何非法，整次换算拒收。 */
    COLUMNS_NON_POSITIVE,

    /** 行高 / 页高非正：纵向单元格高度或单页高度无法成立，几何非法，整次换算拒收。 */
    ROW_HEIGHT_NON_POSITIVE,

    /** 拖动坐标非有限：x / y 含 NaN 或无穷大，无法参与行列换算，整次换算拒收。 */
    COORDINATE_NON_FINITE,

    /** 条目为空：书目列表为空，或被拖拽条目标识空白 / 不在书目内，无槽位可参照。 */
    ITEM_EMPTY,

    /** 条目超上限：书目条数超过 [DragInsertThreshold.MAX_ITEMS]，超出单网格可承载规模。 */
    ITEM_OVER_LIMIT,
}

/**
 * 拖拽插入位换算结果封闭集合（不可变快照）；一切槽位推算只走 [DragInsertResolver.resolve]。
 *
 * 〔分工〕本件只管「由拖动坐标与网格几何算出插入槽位、同槽不变、跨行跨页落点、越界夹取」；
 * 排序策略归 [ShelfOrderPolicy]，徽标规则归 [ShelfBadgePlanner]，重排后序列生成归
 * [ShelfReorderMachine]。边界一律显式成态并带原因，不返回 null、不默认值兜底、不静默降级。
 */
sealed interface DragInsertState {

    /** 未开始：尚无拖拽事件，槽位未进入换算流程。 */
    object Idle : DragInsertState

    /** 计算中：事件已收到、槽位尚未换算出结果；接入层在此期间保持原槽位展示。 */
    object Computing : DragInsertState

    /**
     * 已定位：落点被换算成一个目标插入槽位，并回报与源槽的关系标记。
     *
     * @param targetSlot 钳制后的目标插入槽位，必在 [0, 条目数-1] 内
     * @param sourceSlot 被拖拽条目当前槽位（源槽）
     * @param sameSlot 是否视为同槽：目标槽即源槽，或落在同槽容差内，顺序不变
     * @param crossRow 是否跨行：目标行与源行不同
     * @param crossPage 是否跨页：目标所在页与源条目所在页不同
     * @param targetRow 换算并夹取后的目标行
     * @param targetColumn 换算并夹取后的目标列
     */
    data class Located(
        val targetSlot: Int,
        val sourceSlot: Int,
        val sameSlot: Boolean,
        val crossRow: Boolean,
        val crossPage: Boolean,
        val targetRow: Int,
        val targetColumn: Int,
    ) : DragInsertState

    /**
     * 显式拒绝：几何非法 / 坐标非有限 / 条目为空 / 条目超上限；不静默忽略、不回退默认态。
     *
     * @param reason 拒绝原因码
     * @param detail 人类可读的拒收细节，点名列数 / 行高 / 坐标 / 条目标识，供提示与单测逐字断言
     */
    data class Rejected(
        val reason: DragInsertRejectReason,
        val detail: String,
    ) : DragInsertState
}

/**
 * 拖拽插入位阈值与规格锚点集中定义；禁在换算逻辑体内散落魔法数。
 *
 * 〔W21 锚规格〕卡片宽高比锚 `docs/落文-规格切片/切片-25-卡片设计规格.md:20`（宽=屏宽×0.28，
 * 高=屏高×0.42）；卡片间距锚同文件 `:16`（卡片之间 12dp）。书架卡规格未给列数、拖拽容差与
 * 条目数上限：列数由接入层按实测版面注入几何，下列容差与上限为兜底取值，规格补齐口径后以规格为准
 * 并回填本件锚行。
 */
object DragInsertThreshold {

    /** 卡片宽占屏宽比，锚切片-25:20；用于由行高推导横向单元格节拍。 */
    const val CARD_WIDTH_RATIO: Double = 0.28

    /** 卡片高占屏高比，锚切片-25:20；与宽比配合得到卡片宽高节拍。 */
    const val CARD_HEIGHT_RATIO: Double = 0.42

    /** 卡片间距参考值（dp），锚切片-25:16；实测间距以几何入参为准，本常量仅作规格留档。 */
    const val CARD_SPACING_DP: Double = 12.0

    /**
     * 同槽容差（单元格距离）：目标行列与源行列距离不超过此值视为同槽。
     *
     * 兜底理由：规格切片未给拖拽吸附 / 同槽容差条目；取 1 个单元格，即邻格内的小幅抖动不触发换位，
     * 待规格补手势阈值口径后回填。
     */
    const val SAME_SLOT_CELL_TOLERANCE: Int = 1

    /**
     * 单网格条目数上限：书目条数超过此值整次拒收。
     *
     * 兜底理由：书架页与规格切片均未给单网格条目数上限；取 500 作为纯内核规模护栏，避免一次
     * 换算承载无界列表，待规格补条目容量口径后回填。
     */
    const val MAX_ITEMS: Int = 500
}
