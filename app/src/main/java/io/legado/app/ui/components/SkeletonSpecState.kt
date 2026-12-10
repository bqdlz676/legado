package io.legado.app.ui.components

/**
 * WB290 · 列表骨架占位尺寸映射状态机模型（纯 Kotlin，零平台依赖，不持有可变状态）。
 *
 * 为什么存在：列表 / 网格在数据未到之前先铺一层骨架灰块占位；占位块的列宽、行高、行高比、
 * 间距与边距、末行不满列的对齐，需要一个可在普通 JVM 单测内逐分支推演的中立规则。本件只产出
 * 骨架占位的几何尺寸快照，不画 Compose、不读 DisplayMetrics、不驱动扫光动画、不接真实数据列表。
 *
 * 〔语义边界 · 禁 null、禁静默降级〕
 *  - 视口宽为零或为负：落 [SkeletonSpecRejectReason.VIEWPORT_INVALID]，不按 1px 就近兜底。
 *  - 列数为零或为负：落 [SkeletonSpecRejectReason.COLUMN_COUNT_INVALID]，不夹到单列兜底。
 *  - 占位条目数为零或为负：落 [SkeletonSpecRejectReason.ITEM_COUNT_INVALID]，不出空网格。
 *  - 边距为负：落 [SkeletonSpecRejectReason.INSET_INVALID]；左右边距合计吃掉整个视口
 *    （可用宽 ≤ 0）同落 [SkeletonSpecRejectReason.INSET_INVALID]，不夹到 0 边距。
 *  - 间距为负：落 [SkeletonSpecRejectReason.SPACING_INVALID]；间距大到一行放不下任一卡片
 *    （预留间距后卡宽 ≤ 0）落 [SkeletonSpecRejectReason.SPACING_EXCEEDS_VIEWPORT]，
 *    不压缩间距、不静默减列。
 *  - 内容高为零或为负：落 [SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID]；总高按行均摊后
 *    单行高 ≤ 0 同落该码，不把行高夹到 1px。
 *  - 末行项数少于列数：不拒绝，落确定序 [SkeletonRowAlign.START]（项靠左缘排布，不居中、
 *    不拉伸铺满）；末行项数等于列数落 [SkeletonRowAlign.FULL]。
 *
 * 〔分域 · 与既有件的边界（W22）〕
 *  - `ui/components/TabStripCenterResolver.kt`：页签条选中项横向滚动居中偏移；本件不算滚动
 *    偏移，只算骨架网格的占位几何。
 *  - `ui/components/ComponentPalette.kt`：配色 / 圆角 / 时长 token 唯一来源；本件不算颜色、
 *    不派生色值，圆角沿用既有卡片规格，本件不重复登记。
 *  - `ui/main/CoverLoadPriorityPlanner.kt`：封面请求出队次序；本件不排请求队列、不碰解码缓存。
 *  - `ui/card/CardElevationStacker.kt`：卡片层级圆角内缩与阴影衰减；本件不算层级与阴影强度。
 *  - `ui/main/GridColumnResolver.kt`：实卡网格按目标卡宽反推列数并夹取到上下限；本件列数由
 *    入参给定、不推算列数、不做夹取，只在给定列数下反算骨架卡宽与行高。
 */

// ─────────────────────────── 集中默认常量（W21 锚点） ───────────────────────────

/**
 * 骨架网格默认阈值集中表：列数 / 间距 / 边距各一处定义，规则代码内禁散落魔法数。
 * 规格有出处的逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明取值理由。
 */
object SkeletonSpecDefaults {

    /**
     * 默认列数：3。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:27）：发现页典籍竖卡
     * 「栅格 3 列间距 8dp」。骨架占位与真实卡片同栅格，列数对齐该档。
     */
    const val DEFAULT_COLUMN_COUNT: Int = 3

    /**
     * 默认卡片间距（dp）：8。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:27）：典籍竖卡「栅格 3 列
     * 间距 8dp」。通用卡片间距 12dp 见同文件 :16，属非栅格横卡口径；本件默认走栅格档 8dp。
     */
    const val DEFAULT_SPACING_DP: Int = 8

    /**
     * 默认左右边距（dp）：12。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:30）：专题横条卡
     * 「满宽（左右各 12dp 边距）」。
     */
    const val DEFAULT_SIDE_MARGIN_DP: Int = 12
}

// ─────────────────────────── 末行对齐相位 ───────────────────────────

/**
 * 末行对齐相位：末行项数是否铺满整列。相位由末行项数与列数的比较决定，不依赖遍历次序。
 */
enum class SkeletonRowAlign {

    /** 末行项数等于列数：整行铺满，各列卡宽一致。 */
    FULL,

    /** 末行项数少于列数：剩余空位不补占位项，已有项靠左缘排布，不居中、不拉伸。 */
    START,
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 入口拒绝原因码：与 [SkeletonSpecState.Rejected] 分支一一对应，供上层按码提示，
 * 不靠匹配字符串猜状态。
 */
enum class SkeletonSpecRejectReason {

    /** 视口宽 ≤ 0：几何基准不存在，不按 1px 兜底。 */
    VIEWPORT_INVALID,

    /** 列数 ≤ 0：网格无法成立，不夹到单列兜底。 */
    COLUMN_COUNT_INVALID,

    /** 占位条目数 ≤ 0：无占位对象，不出空网格。 */
    ITEM_COUNT_INVALID,

    /** 边距为负，或左右边距合计 ≥ 视口宽：可用宽 ≤ 0，不夹到 0 边距。 */
    INSET_INVALID,

    /** 间距为负：卡片间距不可为负。 */
    SPACING_INVALID,

    /** 间距大到一行放不下任一卡片（预留间距后卡宽 ≤ 0）：不压缩间距、不静默减列。 */
    SPACING_EXCEEDS_VIEWPORT,

    /** 内容高 ≤ 0，或按行均摊后单行高 ≤ 0：不把行高夹到 1px。 */
    CONTENT_HEIGHT_INVALID,
}

// ─────────────────────────── 输入快照 ───────────────────────────

/**
 * 骨架占位尺寸输入快照（不可变）：视口宽、条目数、列数、间距、边距、内容高全部由调用方注入，
 * 本件不读 DisplayMetrics、不取平台密度测量值。
 *
 * @property viewportWidthPx 视口宽（px）；须 > 0。
 * @property itemCount 待铺占位条目数；须 > 0。
 * @property columnCount 网格列数；须 > 0。
 * @property spacingPx 相邻卡片间距（px）；须 ≥ 0，且一行内放得下。
 * @property sideMarginPx 左右各一侧边距（px）；须 ≥ 0，且双边距合计 < 视口宽。
 * @property contentHeightPx 骨架块总高（px）；须 > 0，且均摊后单行高 > 0。
 */
data class SkeletonSpecRequest(
    val viewportWidthPx: Int,
    val itemCount: Int,
    val columnCount: Int,
    val spacingPx: Int,
    val sideMarginPx: Int,
    val contentHeightPx: Int,
)

// ─────────────────────────── 判定终态 ───────────────────────────

/**
 * 骨架占位尺寸判定状态机终态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 生命周期：入口校验 → [Resolved]（几何合法，给列宽 / 行高 / 行高比 / 末行对齐）/
 * [Rejected]（边界输入留痕，原因 + 可读实值）。
 */
sealed interface SkeletonSpecState {

    /**
     * 已解析：几何合法，给出骨架网格每块占位的尺寸与末行相位。
     *
     * @property viewportWidthPx 视口宽（px，入参原值留痕）。
     * @property sideMarginPx 左右边距（px，入参原值留痕）。
     * @property spacingPx 卡片间距（px，入参原值留痕）。
     * @property columnCount 列数（入参原值留痕）。
     * @property itemCount 占位条目数（入参原值留痕）。
     * @property rowCount 总行数：ceil(条目数 / 列数)，半开区间切分。
     * @property lastRowCount 末行项数；等于列数时 [align] 为 [SkeletonRowAlign.FULL]。
     * @property cardWidthPx 单列卡宽（px）：(可用宽 − (列数−1)×间距) / 列数，向下取整。
     * @property rowHeightPx 单行高（px）：内容高 / 行数，向下取整。
     * @property rowHeightRatio 行高比：单行高 / 单列卡宽（高 / 宽，Float），随入参算得，
     *   本件不自持比例常量。
     * @property align 末行对齐相位：铺满 / 靠左缘。
     * @property lastRowWidthPx 末行占位总宽：末行项数×卡宽 + (末行项数−1)×间距；
     *   [SkeletonRowAlign.FULL] 时等于可用宽。
     * @property contentHeightPx 骨架块总高（px，入参原值留痕）。
     */
    data class Resolved(
        val viewportWidthPx: Int,
        val sideMarginPx: Int,
        val spacingPx: Int,
        val columnCount: Int,
        val itemCount: Int,
        val rowCount: Int,
        val lastRowCount: Int,
        val cardWidthPx: Int,
        val rowHeightPx: Int,
        val rowHeightRatio: Float,
        val align: SkeletonRowAlign,
        val lastRowWidthPx: Int,
        val contentHeightPx: Int,
    ) : SkeletonSpecState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带入读取值，不回退默认尺寸 / 默认档。
     */
    data class Rejected(
        val reason: SkeletonSpecRejectReason,
        val message: String,
        val request: SkeletonSpecRequest,
    ) : SkeletonSpecState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 判定事件；本状态机无内存态，事件只携带本次判定输入，不携带上一态快照。
 */
sealed interface SkeletonSpecEvent {

    /**
     * 发起一次「骨架占位几何」尺寸映射。
     *
     * @property request 本次映射输入快照。
     */
    data class Specify(val request: SkeletonSpecRequest) : SkeletonSpecEvent
}
