package io.legado.app.core.lang

/**
 * 中文数字归一状态机的片段模型、数位档位、拒绝原因、事件轨迹与三态 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[NumeralNormalizer] 只负责逐码点扫描与进位求和；片段记录、数位档位、
 * 拒绝原因、事件与结论属于对外契约，先在本件钉死，接线层（TTS、检索键、章节编号等）只认
 * 这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「把文本中的中文数字（含十 / 百 / 千 / 万进位）转换为阿拉伯数字」
 * 的模型：原片段、归一数值、尾随量词逐条落 [NumeralFragment]；量词与原文其余部分原样保留，
 * 本件不做单位识别与换算（归 `core/bubble/QuantityRecognizer.kt`），不做空白折叠
 * （归 [TextNormalizer]），不做标点宽归（归 [PunctWidthNormalizer]）。
 */

/**
 * 数位档位：一处中文数字命中的最高进位位；用于留痕与上层按量级分流，不参与求和。
 */
enum class NumeralPlace {

    /** 个位：单字数字（零 / 一 / … / 九，含两与大写壹…玖），未遇到十百千万。 */
    UNIT,

    /** 十位：出现进位字「十 / 拾」。 */
    TEN,

    /** 百位：出现进位字「百 / 佰」。 */
    HUNDRED,

    /** 千位：出现进位字「千 / 仟」。 */
    THOUSAND,

    /** 万位：出现进位字「万 / 萬」。 */
    TEN_THOUSAND,
}

/**
 * 拒绝原因枚举：与 [NumeralState.Rejected] 分支一一对应，便于上层按原因留痕与分流；
 * 拒绝一律携带 [detail] 人话说明，禁静默落默认值。
 */
enum class NumeralRejectReason {

    /** 文本为空：入参空串，无可归一对象，显式拒绝不补默认结论。 */
    EMPTY_INPUT,

    /** 文本超上限：字符数超过 [NumeralNormalizer.MAX_INPUT_LENGTH]，不硬洗、不截断正文。 */
    OVERLONG,

    /** 超出支持位数：归一数值达到或超过 10 的 [NumeralNormalizer.MAX_SUPPORTED_DIGITS] 次方，
     *  超出本件承诺的万级范围，交上层扩档，不硬凑生造大数。 */
    PLACE_EXCEEDED,

    /** 结构非法：进位字相邻（如「十十」「十百」）等不符合中文数字语法的结构，不落默认读法。 */
    ILLEGAL_STRUCTURE,
}

/**
 * 转换片段：一处被归一的中文数字记录——原片段 [original]、归一数值 [value]、尾随量词
 * [quantifier]（无尾随汉字量词时为空串，不猜单位）、原文下标区间 [startIndex] /
 * [endExclusive] 与最高数位 [place]。
 *
 * @property original 转换前的中文数字原片段（含大写与「两」写法）。
 * @property value 进位求和后的阿拉伯整数值。
 * @property quantifier 片段后紧邻的单个汉字量词；无尾随汉字量词时为空串，原样保留不剥离。
 * @property startIndex 片段在原始输入中的起始下标（含）。
 * @property endExclusive 片段在原始输入中的末位下标（不含）。
 * @property place 该片段命中的最高进位数位。
 */
data class NumeralFragment(
    val original: String,
    val value: Int,
    val quantifier: String,
    val startIndex: Int,
    val endExclusive: Int,
    val place: NumeralPlace,
)

/**
 * 状态机事件轨迹：一处片段被转换 / 文本被拒绝各记一条；事件按原文扫描序排列，
 * 不依赖哈希序，供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface NumeralEvent {

    /** 一处中文数字被转换：[fragment] 为片段记录；[revised] 为替换上去的阿拉伯数字串。 */
    data class Converted(
        val fragment: NumeralFragment,
        val revised: String,
    ) : NumeralEvent

    /** 文本被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: NumeralRejectReason,
        val detail: String,
    ) : NumeralEvent
}

/**
 * 归一结论三态封闭集：已转换 / 无需转换 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface NumeralState {

    /**
     * 已转换：[text] 为成品（阿拉伯数字替换中文数字，量词与其余文本原样保留）；
     * [fragments] 为逐条片段表（与 [events] 中转换事件同序）；[convertedCount] 恒等于
     * [fragments] 条数；[maxPlace] 为全部片段中的最高数位；[events] 为轨迹。
     */
    data class Converted(
        val text: String,
        val fragments: List<NumeralFragment>,
        val convertedCount: Int,
        val maxPlace: NumeralPlace,
        val events: List<NumeralEvent>,
    ) : NumeralState

    /**
     * 无需转换：输入中无任何本件支持的中文数字字符；成品原样带回，不补默认值、不静默降级。
     */
    data class NoConversion(
        val text: String,
        val events: List<NumeralEvent>,
    ) : NumeralState

    /**
     * 拒绝：文本为空 / 超上限 / 超出支持位数 / 结构非法；[text] 为原始输入串（原样带回，
     * 不裁剪清洗），[reason] 为枚举原因，[detail] 为人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: NumeralRejectReason,
        val detail: String,
        val events: List<NumeralEvent>,
    ) : NumeralState
}
