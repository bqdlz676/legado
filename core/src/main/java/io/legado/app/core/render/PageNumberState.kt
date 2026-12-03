package io.legado.app.core.render

/**
 * 页脚页码样式与位置状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「页脚页码三档样式（纯数字 / 总页数比 / 罗马数字）与三档位置
 * （左 / 中 / 右）如何选择、模板如何解析、非法输入如何拒绝」的决策模型与状态 / 事件序列；
 * 不算格宽、不做截断、不折行分页、不绘像素。页眉页脚一行三段的格宽分配与截断归
 * [PageHeaderPlanner]，本件只出页码文本与落位位置，两处不重复裁量页脚宽度。
 *
 * 〔单位口径〕页码 / 总页数均为 1 起始正整数；模板占位符沿用既有 `ReaderInfoTemplate`
 * 口径：`{页码}` 当前页、`{总页数}` 全册总页数。决策数据不可变，非法输入走封闭 sealed
 * 分支，禁 `null` 兜底、禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕罗马数字可表示上限、模板长度上限、未就绪占位符全部收在 [PageNumberThresholds]，
 * 分支内不散落魔法数；规格无条目者在 KDoc 内写兜底理由。
 */
object PageNumberThresholds {

    /**
     * 罗马数字可表示上限：标准减法式（I/V/X/L/C/D/M）仅能表示 1..3999，
     * 4000 及以上需加横线乘千记号，本件不引入。
     * 兜底理由：规格切片与设计规格均无页脚页码样式条目（已 grep
     * `docs/落文-规格切片/切片-25-卡片设计规格.md`、`docs/落文-设计规格.md`、
     * `docs/落文-规格切片/切片-09-阅读页竖排.md`，页眉 / 页脚 / 页码 / 罗马 / 总页数零命中）；
     * 按罗马数字标准减法式通例取 3999。
     */
    const val ROMAN_MAX: Int = 3999

    /**
     * 页码模板长度上限（字符数）：模板为短占位串，超长视为脏模板灌入，入口拒绝。
     * 兜底理由：规格未给模板长度档；与 [PageHeaderThresholds.MAX_FIELD_CHARS]（24）
     * 同口径，取 24 防脏字段灌入。
     */
    const val MAX_TEMPLATE_CHARS: Int = 24

    /**
     * 页码未就绪占位符：当前页 / 总页数尚未算出时，已占位分支携带的上屏占位文本。
     * 兜底理由：规格未指定占位字形；参照中文排版省略通例取三连中点「···」，不补默认页码。
     */
    const val PENDING_PLACEHOLDER: String = "···"

    /** 模板占位符：当前页码。 */
    const val TOKEN_PAGE: String = "{页码}"

    /** 模板占位符：全册总页数。 */
    const val TOKEN_TOTAL: String = "{总页数}"
}

/** 页码样式封闭集：纯数字、总页数比、罗马数字；未知样式由入口拒绝，不就近兜底。 */
enum class PageNumberStyle {
    /** 纯数字：当前页以阿拉伯数字上屏。 */
    PLAIN,

    /** 总页数比：当前页 / 总页数，需总页数就绪。 */
    RATIO,

    /** 罗马数字：当前页按标准减法式转罗马数字上屏。 */
    ROMAN,
}

/** 页码落位位置封闭集：左、中、右；未知位置由入口拒绝，不就近居中兜底。 */
enum class PageNumberPosition {
    /** 左对齐落位。 */
    LEFT,

    /** 居中落位。 */
    CENTER,

    /** 右对齐落位。 */
    RIGHT,
}

/** 拒绝原因码：样式 / 位置 / 页码 / 总页数 / 模板非法，不补默认页码、不静默降级。 */
enum class PageNumberRejectReason {
    /** 样式未知：传入样式为 `null` 或不在封闭集内；不猜纯数字兜底。 */
    STYLE_UNKNOWN,

    /** 位置未知：传入位置为 `null` 或不在封闭集内；不猜居中兜底。 */
    POSITION_UNKNOWN,

    /** 页码非正：当前页 ≤ 0；页码须从 1 起始。 */
    PAGE_NOT_POSITIVE,

    /** 比式缺总页数：RATIO 样式未给总页数；比式无法成串。 */
    TOTAL_MISSING,

    /** 总页数小于页码：总页数 < 当前页；页码越界。 */
    TOTAL_LESS_THAN_PAGE,

    /** 罗马数字超上限：页码 > [PageNumberThresholds.ROMAN_MAX]，标准减法式不可表示。 */
    ROMAN_OUT_OF_RANGE,

    /** 模板为空：模板串长度为 0；无占位串可解析。 */
    TEMPLATE_EMPTY,

    /** 模板超长：模板字符数 > [PageNumberThresholds.MAX_TEMPLATE_CHARS]。 */
    TEMPLATE_TOO_LONG,

    /** 模板含非法占位符：不成对花括号、嵌套花括号或未登记的 `{...}` 记号。 */
    TEMPLATE_MALFORMED,
}

/**
 * 页脚页码请求模型：样式 + 位置 + 当前页 + 可选总页数 + 模板。
 *
 * @property style 页码样式；`null` 表示未知，落 [PageNumberRejectReason.STYLE_UNKNOWN]。
 * @property position 落位位置；`null` 表示未知，落 [PageNumberRejectReason.POSITION_UNKNOWN]。
 * @property page 当前页码，1 起始；`null` 表示页码未就绪（落占位分支），≤ 0 落拒绝分支。
 * @property totalPages 全册总页数；RATIO 样式必填，其余样式可为 `null`。
 * @property template 模板串，占位符 [PageNumberThresholds.TOKEN_PAGE] /
 *   [PageNumberThresholds.TOKEN_TOTAL]；空串、超长或含非法记号落拒绝分支。
 */
data class PageNumberRequest(
    val style: PageNumberStyle?,
    val position: PageNumberPosition?,
    val page: Int?,
    val totalPages: Int?,
    val template: String,
)

/**
 * 页脚页码封闭状态集：三态互斥，覆盖「已生成 / 已占位 / 拒绝」全部出口。
 */
sealed class PageNumberState {

    /**
     * 已生成：页码文本与落位位置均已确定，可直接上屏。
     *
     * @property text 渲染文本；模板占位符已替换为当期值。
     * @property position 生效落位位置。
     * @property style 生效样式。
     */
    data class Rendered(
        val text: String,
        val position: PageNumberPosition,
        val style: PageNumberStyle,
    ) : PageNumberState()

    /**
     * 已占位：页码尚未就绪（如总页数 / 当前页待分页完成），携带占位符；
     * 不补默认页码、不猜当前页。
     *
     * @property placeholder 上屏占位文本。
     * @property position 落位位置（位置已可确定，仅页码值未就绪）。
     */
    data class Pending(
        val placeholder: String,
        val position: PageNumberPosition,
    ) : PageNumberState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认页码、不补默认样式 / 位置。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: PageNumberRejectReason,
    ) : PageNumberState()
}

/** 状态机事件序列：按合成顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class PageNumberEvent {

    /** 收到一次页脚页码请求。 */
    data class RequestReceived(val request: PageNumberRequest) : PageNumberEvent()

    /** 样式 / 位置 / 模板已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class InputChecked(val valid: Boolean, val reason: String?) : PageNumberEvent()

    /** 页码值已检视；[ready] 为 false 时落占位分支，[valid] 为 false 时随后落拒绝分支。 */
    data class PageChecked(val ready: Boolean, val valid: Boolean) : PageNumberEvent()

    /** 模板占位符已替换，生成上屏文本。 */
    data class TextComposed(val text: String) : PageNumberEvent()

    /** 合成结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: PageNumberState) : PageNumberEvent()
}
