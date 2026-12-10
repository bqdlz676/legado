package io.legado.app.ui.main

/**
 * WB238 · 书架网格间距与安全区适配状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「按屏幕宽、尺寸类、列数、基础边距、基础间距与安全区内边距，
 * 求双侧实际边距、列间距、行间距与内容可用宽，并在超界时收缩边距」的输入模型、
 * sealed 状态、事件与集中阈值；纯算术归约收口在 [ShelfGridInsetFitter]。本件不画
 * Compose、不取平台宽度测量、不读全局配置、不压返回栈、不碰协程与 IO。
 *
 * 分域对照：列数按屏宽与目标卡宽推算归 [GridColumnState] / [GridColumnResolver]；
 * 条目逐行逐页装填归 core/shelf/ShelfRowPacker；字体预览扁平格列数与分页归
 * ui/font/FontPreviewGridLayout。本件只出网格的边距 / 间距 / 可用宽几何，不替上述件
 * 算列数、不切条目区间。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，可在普通
 * JVM 单测内直接构造与断言；结论由纯算术得出，不依赖调用次序、不依赖 hash 序。
 */

/**
 * 书架网格间距适配阈值集中表：尺寸类列数档位、默认边距与间距各一处定义，规则代码内
 * 禁散落魔法数。规格有出处的逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明
 * 取值理由（W21）。
 */
object ShelfGridInsetThresholds {

    /**
     * 默认基础边距（dp）：12。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:30）：专题横条卡
     * 「满宽（左右各 12dp 边距）」，书架网格双侧边距沿用同一 Token。
     */
    const val DEFAULT_BASE_MARGIN: Double = 12.0

    /**
     * 默认基础间距（dp，列间距与行间距同源）：12。
     *
     * 规格锚点（W21，docs/落文-规格切片/切片-25-卡片设计规格.md:16）：通用卡片
     * Token「间距：卡片之间 12dp」。
     */
    const val DEFAULT_BASE_SPACING: Double = 12.0

    /**
     * 全局列数上限（兜底）：8。规格切片-25 未给书架网格列数上限；参照在册列数闸
     * [GridColumnThresholds.DEFAULT_MAX_COLUMNS] 的 5 列书架口径放宽到 8，留给
     * EXPANDED 大屏档；超过上限由适配器拒绝而非静默夹回。
     */
    const val MAX_COLUMNS: Int = 8

    /** COMPACT 尺寸类列数下限（兜底）：1。窄屏至少单列成格，不落空白网格。 */
    const val COMPACT_COLUMNS_MIN: Int = 1

    /**
     * COMPACT 尺寸类列数上限：4。任务书口径「compact 超过 4 列」判尺寸类与列数
     * 不匹配；窄屏并列超 4 列后单卡宽不足以横排书名与作者。
     */
    const val COMPACT_COLUMNS_MAX: Int = 4

    /**
     * MEDIUM 尺寸类列数下限（兜底）：3。平板竖屏 / 手机横屏宽度已够三列并列；
     * 少于 3 列更接近 COMPACT 档，按不匹配拒绝而非跨档兜底。
     */
    const val MEDIUM_COLUMNS_MIN: Int = 3

    /** MEDIUM 尺寸类列数上限（兜底）：6。参照字体预览格上限 6 同档密度。 */
    const val MEDIUM_COLUMNS_MAX: Int = 6

    /** EXPANDED 尺寸类列数下限（兜底）：4。大屏横屏单列三列观感过疏，下限取 4。 */
    const val EXPANDED_COLUMNS_MIN: Int = 4

    /** EXPANDED 尺寸类列数上限（兜底）：与 [MAX_COLUMNS] 同值 8。 */
    const val EXPANDED_COLUMNS_MAX: Int = MAX_COLUMNS
}

/**
 * 屏幕尺寸类（宽度档位）：与列数档位一一对应；档位只登记区间，不负责按屏宽自动归类，
 * 归类口径由宿主侧端口回填后注入请求。
 */
enum class SizeClass {

    /** 窄屏档：手机竖屏，列数闭区间 [COMPACT_COLUMNS_MIN, COMPACT_COLUMNS_MAX]。 */
    COMPACT,

    /** 中屏档：平板竖屏 / 手机横屏，列数闭区间 [MEDIUM_COLUMNS_MIN, MEDIUM_COLUMNS_MAX]。 */
    MEDIUM,

    /** 宽屏档：平板横屏 / 桌面大屏，列数闭区间 [EXPANDED_COLUMNS_MIN, EXPANDED_COLUMNS_MAX]。 */
    EXPANDED;

    /** 本尺寸类允许的列数闭区间；区间判定收口在适配器，本属性只做档位登记。 */
    val columnRange: IntRange
        get() = when (this) {
            COMPACT ->
                ShelfGridInsetThresholds.COMPACT_COLUMNS_MIN..
                    ShelfGridInsetThresholds.COMPACT_COLUMNS_MAX
            MEDIUM ->
                ShelfGridInsetThresholds.MEDIUM_COLUMNS_MIN..
                    ShelfGridInsetThresholds.MEDIUM_COLUMNS_MAX
            EXPANDED ->
                ShelfGridInsetThresholds.EXPANDED_COLUMNS_MIN..
                    ShelfGridInsetThresholds.EXPANDED_COLUMNS_MAX
        }
}

/**
 * 安全区内边距快照（不可变，dp）：水平两侧参与内容可用宽求交；上下边距原样携带，
 * 供宿主做纵向排布，本件不参与纵向算术。
 *
 * @property left 左侧安全区内边距；须 ≥ 0
 * @property right 右侧安全区内边距；须 ≥ 0
 * @property top 顶部安全区内边距；须 ≥ 0（本件只留痕，不参与宽度算术）
 * @property bottom 底部安全区内边距；须 ≥ 0（本件只留痕，不参与宽度算术）
 */
data class SafeAreaInsets(
    val left: Double,
    val right: Double,
    val top: Double,
    val bottom: Double,
) {
    companion object {

        /** 全零内边距：宿主未取到安全区测量时的显式空值，不代表「忽略安全区」。 */
        val ZERO: SafeAreaInsets = SafeAreaInsets(0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * 网格间距适配输入快照（不可变）：屏宽、尺寸类、列数、基础边距、基础间距与安全区
 * 内边距全部由调用方注入；本件不读平台测量值。
 *
 * @property screenWidth 屏幕宽（dp，测量口径由宿主侧端口回填）；须 > 0
 * @property sizeClass 屏幕尺寸类；与 [columns] 档位必须匹配
 * @property columns 每行列数；须 ∈ [1, MAX_COLUMNS] 且落在 [sizeClass] 区间内
 * @property baseMargin 双侧基础边距（dp）；须 ≥ 0
 * @property baseSpacing 基础间距（dp，列间距 / 行间距同源）；须 > 0
 * @property insets 安全区内边距快照；各分量须 ≥ 0，左右合计不得超过屏宽
 */
data class ShelfGridInsetRequest(
    val screenWidth: Double,
    val sizeClass: SizeClass,
    val columns: Int,
    val baseMargin: Double,
    val baseSpacing: Double,
    val insets: SafeAreaInsets,
) {
    companion object {

        /**
         * 按默认阈值构造请求：边距 / 间距取集中默认值，安全区为空值；宿主有实测
         * 口径时可直接构造 [ShelfGridInsetRequest] 覆盖。
         */
        fun defaultRequest(
            screenWidth: Double,
            sizeClass: SizeClass,
            columns: Int,
        ): ShelfGridInsetRequest = ShelfGridInsetRequest(
            screenWidth = screenWidth,
            sizeClass = sizeClass,
            columns = columns,
            baseMargin = ShelfGridInsetThresholds.DEFAULT_BASE_MARGIN,
            baseSpacing = ShelfGridInsetThresholds.DEFAULT_BASE_SPACING,
            insets = SafeAreaInsets.ZERO,
        )
    }
}

/**
 * 拒绝原因码：每条非法输入分支一枚显式码；不存在裸字符串原因、不存在 null 兜底、
 * 不存在静默降级成默认边距或默认列数。
 *
 * 任务书点名的六类主拒绝态：[SCREEN_WIDTH_NOT_POSITIVE]、[COLUMN_COUNT_INVALID]、
 * [SAFE_AREA_INSET_TOO_LARGE]、[BASE_SPACING_NOT_POSITIVE]、[SHRUNK_MARGIN_NEGATIVE]、
 * [SIZE_CLASS_COLUMN_MISMATCH]；另登记两条非负闸 [NEGATIVE_SAFE_AREA_INSET]、
 * [NEGATIVE_BASE_MARGIN]，与主类同口径显式拒绝，不并入兜底。
 */
enum class ShelfGridInsetRejectReason {

    /** 屏宽 ≤ 0：宽度测量值非法，交调用方修正布局测量口径。 */
    SCREEN_WIDTH_NOT_POSITIVE,

    /** 列数 ≤ 0 或超过 [ShelfGridInsetThresholds.MAX_COLUMNS]：列数非法，不夹回。 */
    COLUMN_COUNT_INVALID,

    /** 安全区左右内边距合计大于屏宽：安全区已占满整屏，网格无横向落点。 */
    SAFE_AREA_INSET_TOO_LARGE,

    /** 基础间距 ≤ 0：卡片间距不可为零或为负，交调用方修正间距入参。 */
    BASE_SPACING_NOT_POSITIVE,

    /** 收缩后边距为负：内边距加列间距已耗尽屏宽，零边距仍放不下，交调用方减列或减间距。 */
    SHRUNK_MARGIN_NEGATIVE,

    /** 尺寸类与列数不匹配：列数不在该尺寸类闭区间内（如 COMPACT 超过 4 列）。 */
    SIZE_CLASS_COLUMN_MISMATCH,

    /** 安全区内边距任一分量为负：测量值非法，交调用方修正内边距口径。 */
    NEGATIVE_SAFE_AREA_INSET,

    /** 基础边距为负：边距不可为负，交调用方修正边距入参。 */
    NEGATIVE_BASE_MARGIN,
}

/**
 * 网格间距适配结论（sealed 两族）：已适配 / 已拒绝。
 *
 * 接受态携带双侧实际边距、列间距、行间距与内容可用宽；拒绝态原样保留触发拒绝的
 * 输入，便于改输入后直接重试。
 */
sealed interface ShelfGridInsetState {

    /**
     * 已适配：几何校验通过，边距与间距已按安全区求交并完成超界收缩。
     *
     * @property leftMargin 左侧实际边距（dp）：基础边距与左侧安全区取大值后参与收缩
     * @property rightMargin 右侧实际边距（dp）：口径同 [leftMargin]
     * @property columnGap 列间距（dp）：等于基础间距
     * @property rowGap 行间距（dp）：规格未给独立行距档，兜底沿用基础间距
     * @property contentWidth 内容可用宽（dp）：屏宽 − 双侧实际边距
     * @property columns 最终列数（原样回填，本件不做列数决策）
     * @property sizeClass 最终尺寸类（原样回填）
     * @property request 触发本结论的原始输入快照
     */
    data class Fitted(
        val leftMargin: Double,
        val rightMargin: Double,
        val columnGap: Double,
        val rowGap: Double,
        val contentWidth: Double,
        val columns: Int,
        val sizeClass: SizeClass,
        val request: ShelfGridInsetRequest,
    ) : ShelfGridInsetState

    /**
     * 拒绝：输入未通过校验，未产出边距 / 间距 / 可用宽。
     *
     * @property reason 拒绝原因码
     * @property detail 人读明细（含非法入参原值），供宿主落日志与回退展示
     * @property request 被拒绝的原始输入快照（原样保留，不补默认值）
     */
    data class Rejected(
        val reason: ShelfGridInsetRejectReason,
        val detail: String,
        val request: ShelfGridInsetRequest,
    ) : ShelfGridInsetState
}

/**
 * 状态机事件：唯一入口。宿主只发事件、不直接改 [ShelfGridInsetState]；归约规则见
 * [ShelfGridInsetFitter]，纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface ShelfGridInsetEvent {

    /**
     * 发起一次间距适配：按携带的输入快照走校验 → 安全区求交 → 超界收缩 → 出几何。
     *
     * @property request 间距适配输入快照
     */
    data class Fit(val request: ShelfGridInsetRequest) : ShelfGridInsetEvent
}
