package io.legado.app.core.shelf

/**
 * 书架封面「等比裁切 + 圆角上限」状态机的模型层：输入 / 矩形 / 裁切结果 / sealed 状态与事件。
 *
 * 为什么存在：书架卡片展示封面时，需要按卡片槽的宽高比从封面原图居中裁出一块等比区域，
 * 再给出绘制矩形与生效圆角；这套几何规则是零平台依赖的纯算术，视觉层只读本件输出的快照
 * 去解码 / 绘制，内核不碰 View / Canvas / Bitmap。沉到 core 可被纯 JVM 单测，接线层只按
 * 结论调解码与绘制端口。
 *
 * 〔分工边界〕
 * - 本件只做：承载输入面、源 / 绘矩形模型、裁切结果模型、封闭状态族与请求事件；不做几何计算，
 *   几何口径归 [ShelfCoverCropper]。
 * - 不做：缩略图压缩 / 编码 / 字节估算归 `core/thumb/CoverThumbPlanner.kt`；无封面书名占位归
 *   `core/cover/CoverPlaceholderPlanner.kt`；行内图片对齐归 `core/render/InlineImagePlacer.kt`；
 *   引文卡片版心裁切归 `core/quote/QuoteCardLayoutPlanner.kt`；本件不反向依赖它们的私有符号。
 *
 * 〔规格回源〕圆角基数取自 `docs/落文-规格切片/切片-25-卡片设计规格.md:13`（通用卡片圆角
 * 16dp）；书架卡片比例取自 `docs/落文-规格切片/切片-25-卡片设计规格.md:20`（宽=屏宽×0.28，
 * 高=屏高×0.42）。规格未给「圆角占槽短边比例」与「极小卡阈值」，下列收窄比例与最小短边均为
 * **兜底口径**，取值理由逐条写在 [ShelfCoverLimits] 常量 KDoc；规格补出条文后只改常量表。
 * `docs/落文-规格切片/切片-10-书架页.md:22` 的「无封面图，书名就是封面」走占位件，不在本件。
 *
 * 〔边界口径〕sealed 结果态，禁 `null`、禁抛异常、禁静默降级、禁空白态：
 * - 原图宽 / 高非正、槽宽 / 槽高非正、圆角为负、圆角超槽短边半值 → [ShelfCoverState.Rejected]，
 *   带原因码与涉案数值；
 * - 圆角被收窄时必须回报原始圆角与生效圆角，禁静默改值。
 *
 * 〔纯函数承诺〕本件全部为不可变数据；计算器不读时钟、不联网、不持有可变状态，同输入两次
 * 裁决逐字段一致，输出不依赖集合哈希序。
 */
object ShelfCoverLimits {

    /**
     * 兜底：常规卡圆角上限占槽短边的比例。
     *
     * 取值理由：规格只给固定圆角 16dp（`切片-25:13`），未给圆角随槽尺寸缩放的比例；取 0.25
     * 使 16dp 落在约 120px 短边（占比 0.133）之内不被收窄，同时短边再小也不让圆角吃掉整张卡。
     * 规格补出圆角比例条文后以规格为准并回填本锚行。
     */
    const val RADIUS_NARROW_FRACTION: Double = 0.25

    /**
     * 兜底：极小卡圆角占槽短边的比例（低于常规档，避免小缩略图被大圆角收成一团）。
     *
     * 取值理由：规格未区分大卡 / 小卡圆角档；小槽短边不足时圆角按更小比例收窄，留直角感。
     */
    const val TINY_CARD_RADIUS_FRACTION: Double = 0.20

    /**
     * 兜底：判极小卡的槽短边下限（设计像素）；短边低于此值按极小卡口径收窄圆角。
     *
     * 取值理由：规格未给极小卡阈值；参照书架格缩略图常见体量，24px 以下视为图标级小槽，圆角档
     * 下调。规格补出阈值后以规格为准并回填本锚行。
     */
    const val MIN_SLOT_SHORT_EDGE: Int = 24
}

/**
 * 封面裁切裁决拒绝原因码封闭集合。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；涉案数值写进 [ShelfCoverState.Rejected.detail]，码本身不散落魔法字符串。
 */
enum class ShelfCoverRejectReason {

    /** 原图宽 ≤ 0；不静默按零宽裁切。 */
    SOURCE_WIDTH_NOT_POSITIVE,

    /** 原图高 ≤ 0；不静默按零高裁切。 */
    SOURCE_HEIGHT_NOT_POSITIVE,

    /** 卡片槽宽 ≤ 0；不静默取默认槽宽。 */
    SLOT_WIDTH_NOT_POSITIVE,

    /** 卡片槽高 ≤ 0；不静默取默认槽高。 */
    SLOT_HEIGHT_NOT_POSITIVE,

    /** 期望圆角为负；圆角几何上不可为负，不兜底成 0。 */
    RADIUS_NEGATIVE,

    /** 期望圆角超过槽短边半值；圆角半径不得超过短边一半，否则圆角几何不成立。 */
    RADIUS_EXCEEDS_HALF,
}

/**
 * 裁切输入模型（不可变快照）：原图宽高、卡片槽宽高与期望圆角。
 *
 * 宽 / 高 / 圆角为同一整数单位（通常 px 折算后的设计像素）；单位换算由接线层负责，本件不做
 * dp ↔ px 折算。任一维非法由 [ShelfCoverCropper] 落拒绝分支。
 *
 * @property sourceWidth 封面原图宽（像素），≤0 走 [ShelfCoverRejectReason.SOURCE_WIDTH_NOT_POSITIVE]
 * @property sourceHeight 封面原图高（像素），≤0 走 [ShelfCoverRejectReason.SOURCE_HEIGHT_NOT_POSITIVE]
 * @property slotWidth 卡片槽宽（设计像素），≤0 走 [ShelfCoverRejectReason.SLOT_WIDTH_NOT_POSITIVE]
 * @property slotHeight 卡片槽高（设计像素），≤0 走 [ShelfCoverRejectReason.SLOT_HEIGHT_NOT_POSITIVE]
 * @property expectedRadius 期望圆角（与槽同单位），<0 走 [ShelfCoverRejectReason.RADIUS_NEGATIVE]
 */
data class ShelfCoverInput(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val slotWidth: Int,
    val slotHeight: Int,
    val expectedRadius: Int,
)

/**
 * 矩形模型（像素，左闭右开）：源裁切矩形与绘制矩形共用同一口径。
 *
 * @property left 左边界（含）
 * @property top 上边界（含）
 * @property right 右边界（不含）
 * @property bottom 下边界（不含）
 */
data class ShelfCoverRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    /** 矩形宽 = 右 − 左。 */
    val width: Int get() = right - left

    /** 矩形高 = 下 − 上。 */
    val height: Int get() = bottom - top
}

/**
 * 裁切结果模型（不可变快照）：源裁切矩形、绘制矩形与生效圆角。
 *
 * @property sourceRect 按槽宽高比居中裁出的原图区域（原图坐标系）
 * @property drawRect 绘制矩形；等槽尺寸，原点 (0,0)，由接线层平移到卡片位置
 * @property effectiveRadius 生效圆角；收窄态下为收窄后的圆角，原始值挂在状态分支上
 */
data class ShelfCoverCropResult(
    val sourceRect: ShelfCoverRect,
    val drawRect: ShelfCoverRect,
    val effectiveRadius: Int,
)

/**
 * 封面裁切封闭结果族：已裁切 / 已收窄圆角 / 拒绝三态互斥；每个分支携带载荷或非空原因，
 * 禁 `null` 字段、禁抛异常、禁静默降级、禁空白态。
 */
sealed interface ShelfCoverState {

    /**
     * 已裁切：输入合法，圆角按期望值保留，未触发收窄。
     *
     * @property result 裁切结果（源矩形 / 绘制矩形 / 生效圆角）
     */
    data class Cropped(
        val result: ShelfCoverCropResult,
    ) : ShelfCoverState

    /**
     * 已收窄圆角：圆角超过收窄比例或槽为极小卡，被收窄到上限；原始圆角与生效圆角同时回报，
     * 禁静默改值。裁切几何仍照常成立。
     *
     * @property result 裁切结果；[ShelfCoverCropResult.effectiveRadius] 为收窄后的生效圆角
     * @property originalRadius 收窄前期望圆角（原样回传留痕）
     */
    data class NarrowedRadius(
        val result: ShelfCoverCropResult,
        val originalRadius: Int,
    ) : ShelfCoverState

    /**
     * 拒绝：输入畸形，整段不裁、不降级出半成品；[reason] 为封闭原因码，[detail] 为人话留痕，
     * 待补齐后可重试。
     */
    data class Rejected(
        val reason: ShelfCoverRejectReason,
        val detail: String,
    ) : ShelfCoverState
}

/**
 * 封面裁切事件封闭集合；计算器只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件携带不可变输入，不持有平台类型；同请求两次裁决结果确定，不依赖任何集合遍历序。
 */
sealed interface ShelfCoverEvent {

    /** 提交一次封面裁切请求；计算器校验后出 [ShelfCoverState] 三态之一。 */
    data class CoverRequested(val input: ShelfCoverInput) : ShelfCoverEvent
}
