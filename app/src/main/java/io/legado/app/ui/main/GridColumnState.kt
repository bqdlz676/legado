package io.legado.app.ui.main

/**
 * WB138 · 书架网格列数自适应状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「按屏宽与目标卡片宽推算书架网格列数、把列数夹取到上下限、回报实际
 * 卡片宽与宽度补偿」的输入模型、sealed 状态、事件与集中阈值；列数推算与夹取的纯规则收口在
 * [GridColumnResolver]。本件不画 Compose、不取平台宽度测量、不读全局配置、不压返回栈。
 *
 * 分域对照：封面等比裁切与圆角收窄归 core/shelf/ShelfCoverCropper；页眉三段贪心截断归
 * core/render/PageHeaderPlanner；底部 Tab 返回栈归 [BottomNavMachine]；字体预览网格列数与
 * 分页归 ui/font/FontPreviewGridLayout。本件只出书架卡片网格的列数与卡宽，不替上述件算几何。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM 单测内
 * 直接构造与断言；结论由纯算术得出，不依赖调用次序、不依赖 hash 序。
 */

/**
 * 网格列数自适应阈值集中表：列数区间、最小卡宽、默认间距与默认目标卡宽比例各一处定义，
 * 规则代码内禁散落魔法数。规格有出处的逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明
 * 取值理由（W21）。
 */
object GridColumnThresholds {

    /**
     * 默认目标卡宽占屏宽比例：0.28。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:20）：书架页书籍卡片
     * 「宽=屏宽×0.28，高=屏高×0.42」。
     */
    const val DEFAULT_TARGET_CARD_WIDTH_RATIO: Double = 0.28

    /**
     * 默认卡片间距（dp）：12。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:16）：通用卡片 Token
     * 「间距：卡片之间 12dp」。
     */
    const val DEFAULT_SPACING: Double = 12.0

    /**
     * 列数下限（兜底）：1。规格书架卡条目（切片-25:20）只给宽高比例、未给列数区间；
     * 单列是极窄屏 / 大字号下的降级出口，连目标卡宽都放不下时也保底单列出图，不落空白网格。
     */
    const val DEFAULT_MIN_COLUMNS: Int = 1

    /**
     * 列数上限（兜底）：5。规格未给书架网格列数上限；参照同仓 ui/font/FontPreviewGridSpec
     * 的预览格上限 6，书架卡宽于预览格、单屏并列不宜过密，故取 5 列封顶，超出部分由解析器
     * 夹回上限并在 [GridColumnState.Clamped] 留痕，不静默加列。
     */
    const val DEFAULT_MAX_COLUMNS: Int = 5

    /**
     * 最小卡宽（dp，兜底）：48。规格切片-25 未给书架卡片最小宽度条目；参照在册最小可触行
     * 量级切片-25:56「每行 48dp」设置行卡，窄于此值的实际卡宽视为过窄，由宿主据此提示或
     * 退回单列；本阈值只做集中登记与单测锚点，解析器不据此自动降级（拒绝原因封闭集见
     * [GridColumnRejectReason]）。
     */
    const val MIN_CARD_WIDTH: Double = 48.0
}

/**
 * 列数推算输入快照（不可变）：屏宽、目标卡片宽、间距与列数区间全部由调用方注入。
 *
 * @property screenWidth 可用屏宽（dp，测量口径由宿主侧端口回填，本件不读平台）；须 > 0
 * @property targetCardWidth 目标卡片宽（dp）；须 > 0
 * @property spacing 卡片之间间距（dp）；须 ≥ 0
 * @property minColumns 列数下限；须 ≥ 1 且 ≤ [maxColumns]
 * @property maxColumns 列数上限；须 ≥ [minColumns]
 */
data class GridColumnRequest(
    val screenWidth: Double,
    val targetCardWidth: Double,
    val spacing: Double,
    val minColumns: Int,
    val maxColumns: Int,
) {
    companion object {

        /**
         * 按默认阈值构造请求：目标卡宽 = 屏宽 × [GridColumnThresholds.DEFAULT_TARGET_CARD_WIDTH_RATIO]，
         * 间距 / 列数区间取集中默认值；宿主有实测口径时可直接构造 [GridColumnRequest] 覆盖。
         */
        fun defaultRequest(screenWidth: Double): GridColumnRequest = GridColumnRequest(
            screenWidth = screenWidth,
            targetCardWidth = screenWidth * GridColumnThresholds.DEFAULT_TARGET_CARD_WIDTH_RATIO,
            spacing = GridColumnThresholds.DEFAULT_SPACING,
            minColumns = GridColumnThresholds.DEFAULT_MIN_COLUMNS,
            maxColumns = GridColumnThresholds.DEFAULT_MAX_COLUMNS,
        )
    }
}

/**
 * 拒绝原因码：每条非法输入分支一枚显式码；不存在裸字符串原因、不存在 null 兜底、不存在
 * 静默降级成默认列数。
 */
enum class GridColumnRejectReason {

    /** 屏宽 ≤ 0：宽度测量值非法，交调用方修正布局测量口径。 */
    SCREEN_WIDTH_NOT_POSITIVE,

    /** 目标卡片宽 ≤ 0：目标卡宽无法成立，交调用方修正卡片规格。 */
    TARGET_CARD_WIDTH_NOT_POSITIVE,

    /** 间距为负：卡片间距不可为负，交调用方修正间距入参。 */
    NEGATIVE_SPACING,

    /** 列数区间非法：下限 ≤ 0，或下限大于上限；区间不闭合，夹取无从落位。 */
    INVALID_COLUMN_RANGE,
}

/**
 * 夹取方向：列数被夹回下限还是上限；[GridColumnState.Clamped] 必须带方向留痕，禁静默夹取。
 */
enum class ClampDirection {

    /** 原算列数低于下限，被向上夹到 [GridColumnRequest.minColumns]。 */
    CLAMPED_TO_MIN,

    /** 原算列数高于上限，被向下夹到 [GridColumnRequest.maxColumns]。 */
    CLAMPED_TO_MAX,
}

/**
 * 列数推算结论（sealed 三族）：已定列 / 已夹取 / 拒绝。
 *
 * 接受态一律携带实际卡宽与相对目标卡宽的补偿量；拒绝态原样保留触发拒绝的输入，便于改输入后
 * 直接重试。
 */
sealed interface GridColumnState {

    /**
     * 已定列：原算列数落在列数区间内，未发生夹取。
     *
     * @property columns 最终列数（等于原算列数）
     * @property actualCardWidth 反算实际卡宽（dp）：(屏宽 − (列数−1)×间距) / 列数
     * @property cardWidthDelta 卡宽补偿量（dp）：实际卡宽 − 目标卡宽；正为放宽、负为收窄
     * @property request 触发本结论的原始输入快照
     */
    data class Resolved(
        val columns: Int,
        val actualCardWidth: Double,
        val cardWidthDelta: Double,
        val request: GridColumnRequest,
    ) : GridColumnState

    /**
     * 已夹取：原算列数越出区间，被夹回下限或上限；原算列数与方向一并留痕，禁静默改列数。
     *
     * @property rawColumns 未夹取前的原算列数（向下取整所得，可能为 0）
     * @property finalColumns 夹取后的最终列数（闭区间 [minColumns, maxColumns]）
     * @property direction 夹取方向（夹到下限 / 夹到上限）
     * @property actualCardWidth 反算实际卡宽（dp），口径同 [Resolved.actualCardWidth]
     * @property cardWidthDelta 卡宽补偿量（dp），口径同 [Resolved.cardWidthDelta]
     * @property request 触发本结论的原始输入快照
     */
    data class Clamped(
        val rawColumns: Int,
        val finalColumns: Int,
        val direction: ClampDirection,
        val actualCardWidth: Double,
        val cardWidthDelta: Double,
        val request: GridColumnRequest,
    ) : GridColumnState

    /**
     * 拒绝：输入未通过校验，未产出列数与卡宽。
     *
     * @property reason 拒绝原因码
     * @property detail 人读明细（含非法入参原值），供宿主落日志与回退展示
     * @property request 被拒绝的原始输入快照（原样保留，不补默认值）
     */
    data class Rejected(
        val reason: GridColumnRejectReason,
        val detail: String,
        val request: GridColumnRequest,
    ) : GridColumnState
}

/**
 * 状态机事件：唯一入口。宿主只发事件、不直接改 [GridColumnState]；归约规则见
 * [GridColumnResolver]，纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface GridColumnEvent {

    /**
     * 发起一次列数推算：按携带的输入快照走校验 → 算列数 → 夹取 → 反算卡宽。
     *
     * @property request 列数推算输入快照
     */
    data class Resolve(val request: GridColumnRequest) : GridColumnEvent
}
