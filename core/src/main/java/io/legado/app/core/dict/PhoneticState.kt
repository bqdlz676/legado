package io.legado.app.core.dict

/**
 * 音标音节切分结论的状态模型与阈值封闭集（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：词典条目携带的注音字符串常被外层括号 / 斜杠包裹，音节之间用空格、
 * 圆点、连字符等多种分隔符书写，重音符号附着在音节之前；上层需要一个确定性的内核
 * 把原串归一、按分隔符切成音节清单并回报音节数与重音序号。音标为空、括号不配对、
 * 分隔符落在首尾或连续出现、音节数超上限、整串超长、重音悬空则整串拒绝并带原因，
 * 不静默截断、不猜默认音节、不挂空清单。
 *
 * 〔分工边界〕
 * - 本件只承载「音标记录 / sealed 结论 / 事件留痕 / 阈值集中」；括号配对校验、分隔符
 *   扫描与切分规则在 [PhoneticSplitter]。
 * - 词性白名单过滤在 [DictPosFilter]，释义例句抽取在 [DictExampleExtractor]，条目批次
 *   分片在 [DictSharder]，候选合并在 [DictCandidateState]；本件不引用上述既有件内部符号。
 * - 不解析字典原文二进制、不查表、不接查词链路与 ui 展示层。
 *
 * 〔锚点（W21）〕
 * 词库转储格式 `docs/数据-词库格式与索引-20261202.md:46` 记拼音为「调号标注音节、空格
 * 分隔」，`:48` 记 `en_dict.bin` 首列为音标；两处均未登记音节数上限、音标长度上限与
 * 分隔符 / 括号字符表。故三个口径为兜底定义，取值理由见 [PhoneticLimits] 各常量 KDoc；
 * 改口径只改本对象对应常量，切分器与调用方不散落魔法数。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 音标阈值与字符表集中处：音节数上限 / 音标长度上限 / 分隔符集 / 包裹括号对只在此处出现
 * 一次，改口径只改本对象，不在切分器与调用方散落魔法数（W21）。
 */
object PhoneticLimits {

    /**
     * 一条音标允许的音节数上限；切出音节数超出即整串拒绝，由上游核对脏数据或抬高上限，
     * 不在内核静默合并尾音节。
     *
     * 兜底理由：规格无条目（见本文件 KDoc 锚点）。常见英文词条音节数不超过 6；取 12
     * 覆盖复合词、长派生词与少见外来词的余量，超出按书写格式异常处理。
     */
    const val MAX_SYLLABLES: Int = 12

    /**
     * 一条音标归一前允许的字符长度上限（按 trim 后字符计）；超出即整串拒绝，不静默截断。
     *
     * 兜底理由：规格无条目。单词条 IPA / 拼音转写通常不超过 50 字符；取 80 留余量，
     * 挡住整条释义或多行文本误灌进音标段。
     */
    const val MAX_PHONETIC_LENGTH: Int = 80

    /**
     * 音节分隔符集：空格（拼音空格分隔，见 `docs/数据-词库格式与索引-20261202.md:46`）、
     * 中间圆点、英文句点、连字符；相邻两个分隔符或分隔符落在首尾均判非法。
     */
    val DELIMITERS: Set<Char> = setOf(' ', '·', '.', '-')

    /**
     * 可剥去的外层包裹括号对：左括号 → 右括号；斜杠成对包裹 IPA 写法（/kæt/）同样计入。
     * 括号只做外层配对校验与单层剥除，不参与音节切分。
     */
    val BRACKETS: Map<Char, Char> =
        mapOf(
            '(' to ')',
            '[' to ']',
            '{' to '}',
            '「' to '」',
            '《' to '》',
            '/' to '/',
        )

    /** 主重音符号（IPA ˈ）；识别其附着的音节并回报序号，符号本身保留在音节文本内。 */
    const val PRIMARY_STRESS: Char = 'ˈ'

    /** 次重音符号（IPA ˌ）；仅保留在文本内，不单独回报序号。 */
    const val SECONDARY_STRESS: Char = 'ˌ'
}

/**
 * 一条音标切分后的留痕记录：原串、归一串、音节数与主重音序号。
 *
 * @param original 入口收到的原始音标串（未剥括号、未归一）
 * @param normalized 归一后的稳定写法：剥去外层括号、音节以单个空格连接、内部顺序不变
 * @param syllableCount 音节数；单音节态为 1，已切分态与 [syllables] 长度一致
 * @param stressIndex 主重音附着音节的 0 基序号；无主重音为 `null`
 */
data class PhoneticRecord(
    val original: String,
    val normalized: String,
    val syllableCount: Int,
    val stressIndex: Int?,
)

/**
 * 切分过程事件留痕：提交 / 剥外层括号 / 归一 / 单音节 / 切分 / 重音逐条记录；
 * 成功两态都带事件清单，字段为空列表表示该类未发生。
 */
sealed interface PhoneticEvent {

    /** 音标串已进入切分器；记录归一前字符长度。 */
    data class Submitted(
        val rawLength: Int,
    ) : PhoneticEvent

    /** 剥去单层外层包裹括号；记下左右括号字符。 */
    data class OuterBracketsStripped(
        val open: Char,
        val close: Char,
    ) : PhoneticEvent

    /** 归一完成；记下降一稳定写法（供回源比对，不依赖 hash 序）。 */
    data class Normalized(
        val normalized: String,
    ) : PhoneticEvent

    /** 输入无分隔符，整串作为单音节保留；记下整串文本。 */
    data class SingleSyllable(
        val whole: String,
    ) : PhoneticEvent

    /** 按分隔符切出多个音节；记录音节数，顺序即输入顺序。 */
    data class SplitApplied(
        val syllableCount: Int,
    ) : PhoneticEvent

    /** 主重音定位到某音节；记下 0 基序号，符号仍保留在该音节文本内。 */
    data class StressMarked(
        val index: Int,
    ) : PhoneticEvent
}

/**
 * 拒绝逐条记录：定位到出问题的类别与片段，供上游核对脏数据；不猜意图、不降级成默认音节。
 */
data class PhoneticOffense(

    /** 非法类别：空串 / 超长 / 括号不配对 / 首尾分隔符 / 连续分隔符 / 零音节 / 超音节上限 / 重音悬空，见 [Kind]。 */
    val kind: Kind,

    /** 出问题的原始片段或字符；与类别无关时为 `null`。 */
    val offendingFragment: String?,

    /** 具体原因一句话，可直接回源核对。 */
    val reason: String,
) {

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    enum class Kind {

        /** 音标为空或仅空白：无音节可切分。 */
        EMPTY,

        /** 归一前整串字符数超过 [PhoneticLimits.MAX_PHONETIC_LENGTH]。 */
        TOO_LONG,

        /** 左右括号数量 / 配对不匹配。 */
        UNBALANCED_PARENS,

        /** 分隔符出现在整串首尾，切不出首尾音节。 */
        DELIMITER_AT_EDGE,

        /** 相邻两个分隔符之间没有音节。 */
        CONSECUTIVE_DELIMITERS,

        /** 归一后音节数为 0（空音节段）。 */
        ZERO_SYLLABLES,

        /** 音节数超过 [PhoneticLimits.MAX_SYLLABLES]。 */
        TOO_MANY_SYLLABLES,

        /** 重音符号悬空：未附着在任何非空音节上，或序号越界。 */
        STRESS_OUT_OF_RANGE,
    }
}

/**
 * 音标切分结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 三态互斥：
 * - [Split]：含分隔符且校验全过，产出两个及以上音节，带音节清单与主重音序号；
 * - [Single]：无分隔符的单音节，整串作为唯一音节保留，不硬切成空清单；
 * - [Rejected]：空串 / 超长 / 括号不配对 / 首尾或连续分隔符 / 零音节 / 超音节上限 /
 *   重音悬空，整串拒绝，逐条带原因。
 */
sealed interface PhoneticResult {

    /**
     * 已切分态：含分隔符且全部校验通过；输出按输入顺序稳定排列，不依赖 hash 序。
     *
     * @param record 本串留痕记录（原串 / 归一串 / 音节数 / 重音序号）
     * @param syllables 音节清单；顺序即输入顺序，[record] 的音节数与本清单长度一致
     * @param stressIndex 主重音音节 0 基序号；无主重音为 `null`
     * @param events 全过程留痕事件清单
     */
    data class Split(
        val record: PhoneticRecord,
        val syllables: List<String>,
        val stressIndex: Int?,
        val events: List<PhoneticEvent>,
    ) : PhoneticResult

    /**
     * 无分隔单音节态：整串通过校验但不含任何分隔符，整串作为唯一音节保留。
     *
     * @param record 本串留痕记录；音节数恒为 1
     * @param whole 唯一音节文本（已剥外层括号，符号保留）
     * @param events 全过程留痕事件清单（含 [PhoneticEvent.SingleSyllable]）
     */
    data class Single(
        val record: PhoneticRecord,
        val whole: String,
        val events: List<PhoneticEvent>,
    ) : PhoneticResult

    /**
     * 拒绝态：输入不合法，整串不做切分；逐条记下非法片段，交上游修正数据源。
     *
     * @param reason 整串拒绝原因概述
     * @param offenses 逐条非法记录清单（类别 / 片段 / 原因）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<PhoneticOffense>,
    ) : PhoneticResult
}
