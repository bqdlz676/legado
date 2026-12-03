package io.legado.app.core.lang

/**
 * 繁简 / 异体字形归一状态机的片段记录、拒绝原因、事件轨迹与三态 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[VariantGlyphNormalizer] 只负责按注入映射表逐字符扫描与替换判定；
 * 字形记录、拒绝原因、事件与结论属于对外契约，先在本件钉死，接线层（排版前清洗、
 * 检索键归一、摘录高亮回算等）只认这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「按一张调用方注入的单字符映射表，把命中字替换为归一字、
 * 未命中字原样保留并计入保留数」的模型：原字、归一字、是否命中逐条落 [GlyphRecord]；
 * 本件不做词级整段替换、不做保护区间跳过、不挂内置繁简 / 异体字表（归
 * `core/src/main/java/io/legado/app/core/lang/ScriptVariantMapper.kt`）；空白折叠归
 * [TextNormalizer]，标点全半宽归 [PunctWidthNormalizer]，中文数字进位归 [NumeralNormalizer]。
 */

/**
 * 阈值集中处：本件全部魔法数只在此对象定义一次，调用方与测试都回源这里，禁散落字面量。
 */
object VariantGlyphLimits {

    /**
     * 输入长度上限：输入字符数超过此值显式拒绝，不截断继续归一。
     *
     * 规格锚点：沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
     * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
     * 与正文清洗、数字归一、标点宽归同一 stage、同量级；规格切片与设计规格无更严条文。
     */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /**
     * 映射表条目上限：注入条目数超过此值显式拒绝，防失控大表拖垮扫描。
     *
     * 兜底口径：`docs/落文-规格切片/`、`docs/落文-设计规格.md`、
     * `docs/规格-功能与交互底层-统一.md` 均无字形映射表条目上限条文（已实读 grep
     * 「字形 / 异体 / 繁简 / 映射表 / 条目上限」）；取值 100_000，理由：CJK 统一表意
     * 文字及扩展 A / 兼容区合计约九万余字形，十万条目可覆盖全量单字对照表并留余量，
     * 又足以拦下误注入的词表 / 大文本条目。
     */
    const val MAX_TABLE_ENTRIES: Int = 100_000
}

/**
 * 拒绝原因枚举：与 [VariantGlyphState.Rejected] 分支一一对应，便于上层按原因留痕与分流；
 * 拒绝一律携带 [detail] 人话说明，禁静默落默认值、禁歧义猜选。
 */
enum class GlyphRejectReason {

    /** 输入为空：入参空串，无可归一对象，显式拒绝不补默认结论。 */
    EMPTY_INPUT,

    /** 映射表为空：条目清单一条未落，无可命中规则，不按「全保留」静默放行。 */
    EMPTY_TABLE,

    /** 映射键非单字符：条目键长度 ≠ 1（多字符键 / 代理对键），本件只做单字映射。 */
    KEY_NOT_SINGLE_CHAR,

    /** 映射值非单字符：条目值长度 ≠ 1，归一字必须是单字符。 */
    VALUE_NOT_SINGLE_CHAR,

    /** 同键映射到多个值：同一键对应两个及以上不同归一字，歧义不猜，整表拒绝。 */
    AMBIGUOUS_KEY,

    /** 输入超上限：字符数超过 [VariantGlyphLimits.MAX_INPUT_LENGTH]，不硬洗、不截断正文。 */
    OVERLONG_INPUT,

    /** 映射表超上限：条目数超过 [VariantGlyphLimits.MAX_TABLE_ENTRIES]，不静默裁条。 */
    TABLE_TOO_LARGE,
}

/**
 * 字形记录：一处字符被归一或原样保留的逐条留痕——原文下标 [startIndex]、原字
 * [original]、归一字 [normalized]、是否命中映射 [mapped]。
 *
 * 下标按 UTF-16 code unit 计，不拆代理对；键 / 值经校验均为单字符，故 [original] /
 * [normalized] 长度恒为 1。未命中字 [normalized] 与 [original] 相同，原样保留不剥离。
 *
 * @property startIndex 字符在原始输入中的下标（含）。
 * @property original 原字切片（未命中即原字本身）。
 * @property normalized 替换上去的归一字；未命中时与 [original] 一致。
 * @property mapped true = 命中映射表完成替换；false = 未命中、原样保留并计入保留数。
 */
data class GlyphRecord(
    val startIndex: Int,
    val original: String,
    val normalized: String,
    val mapped: Boolean,
)

/**
 * 状态机事件轨迹：一处字符被替换 / 一处未命中保留 / 文本被拒绝各记一条；事件按原文
 * 扫描序（表条目校验按条目序）排列，不依赖哈希序，供上层留痕、回放与定位是哪一处
 * 触发了判定。
 */
sealed interface GlyphEvent {

    /** 一处字符命中映射表被替换：[record] 为该处字形记录。 */
    data class Mapped(val record: GlyphRecord) : GlyphEvent

    /** 一处字符未命中映射表，原样保留：[record] 为该处字形记录。 */
    data class Retained(val record: GlyphRecord) : GlyphEvent

    /** 文本或映射表被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: GlyphRejectReason,
        val detail: String,
    ) : GlyphEvent
}

/**
 * 归一结论三态封闭集：已归一 / 无变化 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface VariantGlyphState {

    /**
     * 已归一：[text] 为成品（命中字替换为归一字，未命中字原样保留）；[records] 为逐条
     * 字形表（与 [events] 中替换 / 保留事件同序）；[mappedCount] 恒等于 [records] 中
     * [GlyphRecord.mapped] 为 true 的条数；[retainedCount] 为未命中保留条数；
     * [events] 为轨迹。
     */
    data class Normalized(
        val text: String,
        val records: List<GlyphRecord>,
        val mappedCount: Int,
        val retainedCount: Int,
        val events: List<GlyphEvent>,
    ) : VariantGlyphState

    /**
     * 无变化：输入中无任何字符命中映射表，逐条记录全部为未命中保留；成品原样带回，
     * 不补默认值、不静默降级为「全保留成品」。
     */
    data class Unchanged(
        val text: String,
        val records: List<GlyphRecord>,
        val events: List<GlyphEvent>,
    ) : VariantGlyphState

    /**
     * 拒绝：输入为空 / 表空 / 键或值非单字符 / 同键多值 / 输入超上限 / 表超上限；
     * [text] 为原始输入串（原样带回，不裁剪清洗），[reason] 为枚举原因，[detail] 为
     * 人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: GlyphRejectReason,
        val detail: String,
        val events: List<GlyphEvent>,
    ) : VariantGlyphState
}
