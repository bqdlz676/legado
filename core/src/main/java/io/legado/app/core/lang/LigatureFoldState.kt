package io.legado.app.core.lang

/**
 * 连字展开与大小写折叠映射的状态机契约：片段记录、拒绝原因、事件轨迹与三态 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[LigatureFoldMapper] 只负责按注册表逐字符扫描与折叠判定；记录、
 * 拒绝原因、事件与结论属于对外契约，先在本件钉死，接线层（排版前清洗、检索键归一、
 * 摘录高亮回算等）只认这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「连字（ﬁ / ﬂ / ﬀ / ﬃ / ﬄ / ﬅ / ﬆ）展开为基本字母 +
 * 大小写折叠映射（含 ß→ss 等不可逆替代）」的模型：原字形、折叠结果、是否不可逆逐条落
 * [FoldRecord]。标点全半宽归 [PunctWidthNormalizer]；空白 / 空行 / 叠字标点折叠归
 * [TextNormalizer]；括号嵌套归 [BracketNestChecker]；繁简 / 异体表形归
 * [VariantGlyphNormalizer]；文本方向归 [TextDirectionResolver]。本件不改标点、
 * 不改方向、不挂繁简字表。
 */

/**
 * 阈值集中处：本件全部魔法数只在此对象定义一次，调用方与测试都回源这里，禁散落字面量。
 */
object LigatureFoldLimits {

    /**
     * 输入长度上限：输入字符数超过此值显式拒绝，不截断继续折叠。
     *
     * 规格锚点：沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
     * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
     * 与正文清洗、数字归一、标点宽归同一 stage、同量级；规格切片与设计规格无更严条文。
     */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /**
     * 映射表条目上限：内置注册表 + 调用方注入条目合计超过此值显式拒绝，防失控大表拖垮扫描。
     *
     * 兜底口径：`docs/落文-规格切片/`、`docs/落文-设计规格.md`、
     * `docs/规格-功能与交互底层-统一.md` 均无连字 / 折叠映射表条目上限条文（已实读 grep
     * 「连字 / 折叠 / 映射表 / 条目上限」）；取值 4_096，理由：内置拉丁连字与特殊折叠
     * 字形合计数十条，四千条目可覆盖自定义拉丁扩展对照表并留余量，又足以拦下误注入的
     * 词表 / 大文本条目。
     */
    const val MAX_TABLE_ENTRIES: Int = 4_096
}

/**
 * 拒绝原因枚举：与 [LigatureFoldState.Rejected] 分支一一对应，便于上层按原因留痕与分流；
 * 拒绝一律携带 detail 人话说明，禁静默落默认值、禁歧义猜选。
 */
enum class FoldRejectReason {

    /** 输入为空：入参空串，无可折叠对象，显式拒绝不补默认结论。 */
    EMPTY_INPUT,

    /** 输入超上限：字符数超过 [LigatureFoldLimits.MAX_INPUT_LENGTH]，不硬洗、不截断正文。 */
    OVERLONG_INPUT,

    /** 映射表超上限：内置 + 注入条目合计超过 [LigatureFoldLimits.MAX_TABLE_ENTRIES]，不静默裁条。 */
    TABLE_TOO_LARGE,

    /** 映射键非单字符：注入条目键长度 ≠ 1（多字符键 / 代理对键），本件只做单字键查表。 */
    KEY_NOT_SINGLE_CHAR,

    /** 映射值为空：注入条目折叠结果是空串，不产出空替代。 */
    VALUE_EMPTY,

    /** 同键映射到多个值：同一键对应两个及以上不同折叠结果，歧义不猜，整表拒绝。 */
    AMBIGUOUS_KEY,
}

/**
 * 折叠记录：一处字符被折叠或原样保留的逐条留痕——原文下标 [startIndex]、原字
 * [original]、折叠结果 [folded]、是否不可逆 [irreversible]、判定说明 [reason]。
 *
 * 下标按 UTF-16 code unit 计，不拆代理对；注册表键经校验均为单字符，故 [original]
 * 长度恒为 1。未命中字 [folded] 与 [original] 相同，原样保留不剥离。
 *
 * @property startIndex 字符在原始输入中的下标（含）。
 * @property original 原字切片（未命中即原字本身）。
 * @property folded 折叠上去的基本字母串；未命中时与 [original] 一致。
 * @property irreversible true = 该折叠方向不唯一、无法由成品还原原字形；false = 原样透传。
 * @property reason 不可逆判定依据或透传说明；每条记录都带人话说明，禁空串兜底。
 */
data class FoldRecord(
    val startIndex: Int,
    val original: String,
    val folded: String,
    val irreversible: Boolean,
    val reason: String,
)

/**
 * 状态机事件轨迹：一处字符被折叠 / 一处未命中保留 / 文本被拒绝各记一条；事件按原文
 * 扫描序排列，不依赖哈希序，供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface FoldEvent {

    /** 一处字符命中注册表被折叠：[record] 为该处折叠记录。 */
    data class Mapped(val record: FoldRecord) : FoldEvent

    /** 一处字符未命中注册表，原样保留：[record] 为该处保留记录。 */
    data class Retained(val record: FoldRecord) : FoldEvent

    /** 文本或映射表被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: FoldRejectReason,
        val detail: String,
    ) : FoldEvent
}

/**
 * 折叠结论三态封闭集：已折叠 / 无变化 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface LigatureFoldState {

    /**
     * 已折叠：[text] 为成品（命中字折叠为基本字母串，未命中字原样保留）；[records] 为
     * 逐条折叠表（与 [events] 中折叠 / 保留事件同序）；[mappedCount] 恒等于 [records]
     * 中命中注册表的条数（[FoldRecord] 对应 [FoldEvent.Mapped]）；[retainedCount]
     * 为未命中保留条数；[irreversibleCount] 为命中记录中标注不可逆的条数；
     * [events] 为轨迹。
     */
    data class Normalized(
        val text: String,
        val records: List<FoldRecord>,
        val mappedCount: Int,
        val retainedCount: Int,
        val irreversibleCount: Int,
        val events: List<FoldEvent>,
    ) : LigatureFoldState

    /**
     * 无变化：输入中无任何字符命中注册表，逐条记录全部为未命中保留；成品原样带回，
     * 不补默认值、不静默降级为「全保留成品」。
     */
    data class Unchanged(
        val text: String,
        val records: List<FoldRecord>,
        val events: List<FoldEvent>,
    ) : LigatureFoldState

    /**
     * 拒绝：输入为空 / 输入超上限 / 表超上限 / 键非单字符 / 值为空 / 同键多值；
     * [text] 为原始输入串（原样带回，不裁剪清洗），[reason] 为枚举原因，[detail] 为
     * 人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: FoldRejectReason,
        val detail: String,
        val events: List<FoldEvent>,
    ) : LigatureFoldState
}
