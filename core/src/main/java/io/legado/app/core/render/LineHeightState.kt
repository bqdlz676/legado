package io.legado.app.core.render

/**
 * 行距字号联动换算状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「给定字号与行距倍数，换算单行高度：字号 / 倍数越出合法区间时夹取并
 * 如实回报原值与生效值，单行高超过最大行高时反推夹取倍数，字号或倍数变化时给出重排提示标记；
 * 非法输入（非正、非有限值）走封闭拒绝分支」的决策模型与状态 / 事件序列；不折行、不分页、
 * 不读字形度量、不绘像素。每页行数与版心预算归 `core/compute/HorizontalPaginationBudget.kt`，
 * 段落首行缩进与层级归 `core/compute/IndentHierarchy.kt`，页眉三段文字分配归 [PageHeaderPlanner]，
 * 表格列宽分配归 [TableLayoutPlanner]，行内图片占位归 [InlineImagePlacer]，本段只在「单行高度
 * 换算」这一专题上出决策数据；实际 sp→px 密度换算与上屏落格由后置接线层另单消费。
 *
 * 〔单位口径〕字号与行高沿用请求方口径（阅读页为 sp），本内核不做 px / dp / sp 换算；倍数为
 * 「单行高 = 字号 × 倍数」的纯比例，1.0 = 单倍字身高。决策数据不可变，夹取一律携带原值，不
 * 静默丢输入、不静默降级、不空白态。无法合法落位走封闭 sealed 分支，禁 `null` 兜底。
 *
 * 〔阈值集中〕字号区间、倍数区间、最大行高、浮点容差全部收在 [LineHeightThresholds]，分支内
 * 不散落魔法数；取值依据见各常量 KDoc，规格未给条目的阈值在 KDoc 内写兜底理由。
 */
object LineHeightThresholds {

    /**
     * 正文字号默认值。依据：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp」；
     * sp→px 密度换算归接线层，本件只持字号单位口径。
     */
    const val DEFAULT_FONT_SIZE: Float = 18f

    /**
     * 默认行距倍数。依据：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`「行距 = 字号 × 1.8」，
     * 单倍字身高记 1.0，1.8 为正文标准行距档。
     */
    const val DEFAULT_LINE_RATIO: Float = 1.8f

    /**
     * 字号下限。依据：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`「注音小字无衬线 10sp」为
     * 规格内出现的最小字号；低于此值的输入夹取到本档并回报原值，不在内核里猜更小字号。
     */
    const val FONT_SIZE_MIN: Float = 10f

    /**
     * 字号上限（兜底）：规格切片只给正文 18sp、章节标题「比正文大 2sp」（即 20sp），未给字号
     * 硬上限；取 24sp 在标题档之上留一档余量，超出夹取到本档。若后续规格给出字号谱系，应回
     * 本常量单源改值，不在分支内散落。
     */
    const val FONT_SIZE_MAX: Float = 24f

    /**
     * 行距倍数下限（兜底）：规格只锚定 1.8 一档，未给倍数下限；单倍字身高（1.0）为可读行距
     * 通例下限，低于此值字身互相挤压，输入夹取到本档并回报原值。
     */
    const val RATIO_MIN: Float = 1.0f

    /**
     * 行距倍数上限（兜底）：规格未给倍数上限；三倍字身以上行距失去连续阅读节奏，取 3.0 为
     * 可读上限，超出夹取到本档。
     */
    const val RATIO_MAX: Float = 3.0f

    /**
     * 单行高度上限（兜底）：规格切片未给单行高硬上限；取 48（字号单位口径），约为正文基准
     * 18 的 2.67 倍。单行高超过此值时不抬字号，反推夹取倍数到行高压线；须上层换字号或放宽
     * 版心时，由 [LineHeightState.Clamped] 携带的标记交接线层处置。
     */
    const val MAX_LINE_HEIGHT: Float = 48f

    /** 浮点比较容差：乘法与夹取累计误差约 1e-6，留此容差避免「恰好等于上下限」被误判夹取；与同域排版件同口径。 */
    const val EPSILON: Float = 1e-6f
}

/**
 * 换算请求模型：字号 + 行距倍数。
 *
 * @property fontSize 字号（请求方口径，阅读页为 sp）；必须 > 0 且为有限值，否则走拒绝分支。
 * @property lineRatio 行距倍数（1.0 = 单倍字身高）；必须 > 0 且为有限值，否则走拒绝分支。
 */
data class LineHeightRequest(
    val fontSize: Float,
    val lineRatio: Float,
) {
    companion object {
        /** 默认请求：正文 18sp、行距 1.8 倍；锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`。 */
        val Default: LineHeightRequest = LineHeightRequest(
            fontSize = LineHeightThresholds.DEFAULT_FONT_SIZE,
            lineRatio = LineHeightThresholds.DEFAULT_LINE_RATIO,
        )
    }
}

/** 夹取标记：记录哪一个维度被压到了区间边界或行高上限，供接线层与排障逐位核对。 */
enum class ClampFlag {
    /** 字号低于下限，已夹取到 [LineHeightThresholds.FONT_SIZE_MIN]。 */
    FONT_SIZE_LOWER,

    /** 字号高于上限，已夹取到 [LineHeightThresholds.FONT_SIZE_MAX]。 */
    FONT_SIZE_UPPER,

    /** 倍数低于下限，已夹取到 [LineHeightThresholds.RATIO_MIN]。 */
    RATIO_LOWER,

    /** 倍数高于上限，已夹取到 [LineHeightThresholds.RATIO_MAX]。 */
    RATIO_UPPER,

    /** 单行高超过 [LineHeightThresholds.MAX_LINE_HEIGHT]，已反推夹取倍数压到行高上限。 */
    LINE_HEIGHT_CAP,
}

/** 重排提示标记：字号 / 倍数任一被调整，上层须按新行高重排版面；纯换算无调整时为 [NONE]。 */
enum class RelayoutSignal {
    /** 字号与倍数均落合法区间，无夹取；版面无需因本次换算重排。 */
    NONE,

    /** 字号被夹取调整；上层须按新字号重测字宽与折行。 */
    FONT_ADJUSTED,

    /** 倍数被夹取（含行高上限反推）；上层须按新行高重排行距与分页。 */
    LINE_RATIO_ADJUSTED,

    /** 字号与倍数均被夹取；两类重排都须执行。 */
    BOTH_ADJUSTED,
}

/** 拒绝原因码：输入非法，不补默认字号、不补默认倍数、不猜行高。 */
enum class LineHeightRejectReason {
    /** 字号非正（≤ 0）：字身无定义，属几何非法而非可回退项。 */
    FONT_SIZE_NON_POSITIVE,

    /** 倍数非正（≤ 0）：单行高无定义，属几何非法而非可回退项。 */
    RATIO_NON_POSITIVE,

    /** 字号非有限值（NaN / ±Inf）：等价于越出合法字号域，无法参与乘法换算。 */
    FONT_SIZE_NOT_FINITE,

    /** 倍数非有限值（NaN / ±Inf）：等价于越出合法倍数域，无法参与乘法换算。 */
    RATIO_NOT_FINITE,
}

/**
 * 换算封闭状态集：三态互斥，覆盖「已换算 / 已夹取 / 拒绝」全部出口。
 */
sealed class LineHeightState {

    /**
     * 已换算：字号与倍数均落合法区间，单行高 = 字号 × 倍数，无任何夹取。
     *
     * @property fontSize 生效字号（与请求字号一致）。
     * @property lineRatio 生效倍数（与请求倍数一致）。
     * @property lineHeight 单行高度（字号单位口径）= [fontSize] × [lineRatio]。
     * @property relayout 重排提示；本态恒为 [RelayoutSignal.NONE]。
     */
    data class Converted(
        val fontSize: Float,
        val lineRatio: Float,
        val lineHeight: Double,
        val relayout: RelayoutSignal,
    ) : LineHeightState()

    /**
     * 已夹取：至少一个维度被压到合法边界或行高上限；原值与生效值同时带回，夹取不静默。
     *
     * @property originalFontSize 请求原始字号（原样带回，未做任何改写）。
     * @property effectiveFontSize 生效字号；落在 [LineHeightThresholds.FONT_SIZE_MIN] ..
     *   [LineHeightThresholds.FONT_SIZE_MAX]。
     * @property originalRatio 请求原始倍数（原样带回）。
     * @property effectiveRatio 生效倍数；落在 [LineHeightThresholds.RATIO_MIN] ..
     *   [LineHeightThresholds.RATIO_MAX]，行高上限反推后压线。
     * @property lineHeight 生效单行高度（字号单位口径）；不超过 [LineHeightThresholds.MAX_LINE_HEIGHT]。
     * @property flags 本次夹取命中的维度标记；空集不会进入本态。
     * @property relayout 重排提示：字号被调为 [RelayoutSignal.FONT_ADJUSTED]，倍数被调为
     *   [RelayoutSignal.LINE_RATIO_ADJUSTED]，两者皆调为 [RelayoutSignal.BOTH_ADJUSTED]。
     * @property reason 夹取成因与涉及口径（中文短句，回源到原始值与边界实测值）。
     */
    data class Clamped(
        val originalFontSize: Float,
        val effectiveFontSize: Float,
        val originalRatio: Float,
        val effectiveRatio: Float,
        val lineHeight: Double,
        val flags: Set<ClampFlag>,
        val relayout: RelayoutSignal,
        val reason: String,
    ) : LineHeightState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认字号、不补默认倍数、不猜行高。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: LineHeightRejectReason,
    ) : LineHeightState()
}

/** 状态机事件序列：按换算顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class LineHeightEvent {

    /** 收到一次字号 / 倍数换算请求。 */
    data class RequestReceived(val request: LineHeightRequest) : LineHeightEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : LineHeightEvent()

    /** 字号被夹取到区间边界；[flag] 为下界或上界标记。 */
    data class FontSizeClamped(
        val original: Float,
        val effective: Float,
        val flag: ClampFlag,
    ) : LineHeightEvent()

    /** 倍数被夹取到区间边界；[flag] 为下界或上界标记。 */
    data class RatioClamped(
        val original: Float,
        val effective: Float,
        val flag: ClampFlag,
    ) : LineHeightEvent()

    /** 单行高超行高上限，已反推夹取倍数；[originalHeight] 为压线前单行高，[cappedHeight] 为压线后行高。 */
    data class LineHeightCapped(
        val originalHeight: Float,
        val cappedHeight: Float,
    ) : LineHeightEvent()

    /** 换算结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: LineHeightState) : LineHeightEvent()
}
