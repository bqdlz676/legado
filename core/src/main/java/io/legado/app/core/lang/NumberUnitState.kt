package io.legado.app.core.lang

/**
 * 数字与单位归一状态机的片段模型、单位键、单位归一双态、拒绝原因、事件轨迹与三态 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[NumberUnitNormalizer] 只负责逐码点扫描与求值；片段记录、单位归一双态、
 * 拒绝原因、事件与结论属于对外契约，先在本件钉死，接线层（检索键、章节编号、气泡数量识别等）
 * 只认这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「数字与单位归一」的模型：阿拉伯半角 / 全角数字、中文数量词（万 / 亿
 * 进位组合）、罗马数字（I / V / X / L / C / D / M 减位写法）归为阿拉伯整数，尾随单位按封闭
 * 别名表归到标准单位键。标点全半宽归 [PunctWidthNormalizer]；空白 / 空行 / 叠字标点折叠归
 * [TextNormalizer]；繁简 / 异体表形归 [VariantGlyphNormalizer]；拉丁连字与大小写折叠归
 * [LigatureFoldMapper]；检索词切分与引号语法归 `core/search/QueryNormalizer.kt`；章节序号层级
 * 识别归 `core/compute/ChapterNumbering.kt`。本件不改标点、不改字形、不做分词、不做单位换算。
 */

/**
 * 阈值集中处：本件全部魔法数只在此对象定义一次，调用方与测试都回源这里，禁散落字面量。
 */
object NumberUnitLimits {

    /**
     * 输入长度上限：输入字符数超过此值显式拒绝，不截断继续归一。
     *
     * 规格锚点：沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
     * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
     * 与正文清洗、中文数字归一、标点宽归同一 stage、同量级；规格切片与设计规格无更严条文。
     */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /**
     * 归一数值上限：片段求值达到或超过此值落 [NumberUnitRejectReason.VALUE_EXCEEDED]。
     *
     * 兜底口径：`docs/落文-规格切片/`、`docs/规格-功能与交互底层-统一.md` 均无数字归一位值
     * 上限条文（已实读 grep「数值上限 / 位数 / 万级 / 亿级」）；取值 9_999_999_999_999（万亿
     * 以内，13 位），理由：本件承诺覆盖「万 / 亿」常见组合（含「一万亿」= 10^12），万亿级以上
     * 属生造大数，交上层扩档，不硬凑；Long 内运算，不引入大数库。
     */
    const val MAX_VALUE: Long = 9_999_999_999_999L

    /**
     * 罗马数字允许上限：求值超过此值落 [NumberUnitRejectReason.ROMAN_OUT_OF_RANGE]。
     *
     * 兜底口径：规格无罗马数字范围条文；取值 3999，理由：经典罗马记法以 MMMCMXCIX（3999）
     * 为标准上限，连续叠 M（如 MMMM）已超出传统减位记法惯例，超此值不按罗马序号解读。
     */
    const val ROMAN_MAX: Int = 3_999
}

/**
 * 数字片段命中的写法来源：用于留痕与上层按量级分流，不参与求值。
 */
enum class NumberUnitKind {

    /** 半角阿拉伯数字（0-9）。 */
    ARABIC_HALFWIDTH,

    /** 全角阿拉伯数字（０-９）。 */
    ARABIC_FULLWIDTH,

    /** 中文数量词：个位数字 + 十 / 百 / 千 / 万 / 亿进位组合。 */
    CHINESE_NUMERAL,

    /** 罗马数字：I / V / X / L / C / D / M，含 IV、IX 这类减位写法。 */
    ROMAN_NUMERAL,
}

/**
 * 标准单位键：封闭枚举，新增单位只在 [NumberUnitNormalizer] 别名表与本枚举同批扩充；
 * 不在表内的尾随单位不猜键，落 [UnitResolution.Unrecognized]。
 */
enum class UnitKey {

    /** 长度单位：米。 */
    METER,

    /** 长度单位：公里（千米归此键）。 */
    KILOMETER,

    /** 长度单位：厘米（cm 归此键）。 */
    CENTIMETER,

    /** 质量单位：公斤（千克归此键）。 */
    KILOGRAM,

    /** 比例：百分号（% 与 ％ 同归此键）。 */
    PERCENT,
}

/**
 * 尾随单位归一双态：已按别名表归到标准键 / 未识别原样保留。禁 `null` 单位字段；未识别不猜近形、
 * 不补默认键，交上层按语境裁决。
 */
sealed interface UnitResolution {

    /**
     * 已识别：[key] 为标准单位键，[canonical] 为该键的标准写法（别名归一目标），[raw] 为
     * 原文尾随的单位原字；别名写法不改写进成品文本，只在片段记录里给出标准口径。
     */
    data class Resolved(
        val key: UnitKey,
        val canonical: String,
        val raw: String,
    ) : UnitResolution

    /**
     * 未识别：尾随单位候选 [raw] 不在封闭别名表内；无尾随单位时 [raw] 为空串。原样保留、
     * 不剥离、不换算。
     */
    data class Unrecognized(
        val raw: String,
    ) : UnitResolution
}

/**
 * 拒绝原因枚举：与 [NumberUnitState.Rejected] 分支一一对应，便于上层按原因留痕与分流；
 * 拒绝一律携带 [detail] 人话说明，禁静默落默认值、禁歧义猜选。
 */
enum class NumberUnitRejectReason {

    /** 文本为空：入参空串，无可归一对象，显式拒绝不补默认结论。 */
    EMPTY_INPUT,

    /** 文本超上限：字符数超过 [NumberUnitLimits.MAX_INPUT_LENGTH]，不硬洗、不截断正文。 */
    OVERLONG,

    /** 中文数量词组合非法：倍率字相邻（如「一万亿亿」「十十」）等不符合中文数字语法的结构。 */
    ILLEGAL_NUMERAL,

    /** 数值超上限：片段求值达到或超过 [NumberUnitLimits.MAX_VALUE]，超出承诺量级，不硬凑大数。 */
    VALUE_EXCEEDED,

    /** 罗马写法非法：出现非合法减位对（如 IL、VX、IC）或字符不在罗马字集内，不按序号解读。 */
    ROMAN_MALFORMED,

    /** 罗马数值超范围：求值超过 [NumberUnitLimits.ROMAN_MAX]，超出经典罗马记法上限。 */
    ROMAN_OUT_OF_RANGE,
}

/**
 * 归一数字片段：一处被归一的数字记录——原片段 [original]、归一数值 [value]、写法来源 [kind]、
 * 尾随单位归一双态 [unit]、原文下标区间 [startIndex] / [endExclusive]（区间含尾随单位原字）。
 *
 * @property original 转换前的数字原片段（不含尾随单位）。
 * @property value 求值后的阿拉伯整数值。
 * @property kind 片段写法来源，见 [NumberUnitKind]。
 * @property unit 尾随单位归一双态；无尾随单位落 [UnitResolution.Unrecognized]（raw 为空串）。
 * @property startIndex 片段在原始输入中的起始下标（含）。
 * @property endExclusive 片段（含尾随单位）末位下标（不含）。
 */
data class NumberUnitFragment(
    val original: String,
    val value: Long,
    val kind: NumberUnitKind,
    val unit: UnitResolution,
    val startIndex: Int,
    val endExclusive: Int,
)

/**
 * 状态机事件轨迹：一处片段被归一 / 文本被拒绝各记一条；事件按原文扫描序排列，不依赖哈希序，
 * 供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface NumberUnitEvent {

    /** 一处数字被归一：[fragment] 为片段记录；[revised] 为替换上去的阿拉伯数字串。 */
    data class Normalized(
        val fragment: NumberUnitFragment,
        val revised: String,
    ) : NumberUnitEvent

    /** 文本被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: NumberUnitRejectReason,
        val detail: String,
    ) : NumberUnitEvent
}

/**
 * 归一结论三态封闭集：已归一 / 无命中 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface NumberUnitState {

    /**
     * 已归一：[text] 为成品（阿拉伯数字替换原数字写法，单位原字与其余文本原样保留）；
     * [fragments] 为逐条片段表（与 [events] 中归一桩事件同序）；[normalizedCount] 恒等于
     * [fragments] 条数；[preservedCount] 为未命中数字、原样透传的字符数；[events] 为轨迹。
     */
    data class Normalized(
        val text: String,
        val fragments: List<NumberUnitFragment>,
        val normalizedCount: Int,
        val preservedCount: Int,
        val events: List<NumberUnitEvent>,
    ) : NumberUnitState

    /**
     * 无命中：输入中无任何本件支持的数字写法；成品原样带回，[preservedCount] 等于输入
     * 字符数，不补默认值、不静默降级。
     */
    data class NoMatch(
        val text: String,
        val preservedCount: Int,
        val events: List<NumberUnitEvent>,
    ) : NumberUnitState

    /**
     * 拒绝：文本为空 / 超上限 / 中文组合非法 / 数值超上限 / 罗马写法非法 / 罗马超范围；
     * [text] 为原始输入串（原样带回，不裁剪清洗），[reason] 为枚举原因，[detail] 为人话说明，
     * [events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: NumberUnitRejectReason,
        val detail: String,
        val events: List<NumberUnitEvent>,
    ) : NumberUnitState
}
