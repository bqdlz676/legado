package io.legado.app.core.dict

/**
 * 释义例句抽取结论的状态模型与封闭集（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：词典释义正文里常混着例句，起头用「例：／例句：／例句·／→」一类引导符；
 * 展示层需要把这些例句从释义文本里逐条拆出、按出现顺序聚合，超长单句截断并回报截断位，
 * 而不是把整段释义当一段纯文本贴出去。本件只承载「例句模型 / sealed 结论 / 事件留痕 /
 * 阈值集中」，识别与截断规则在 [DictExampleExtractor]。
 *
 * 〔分工边界〕
 * - 本件只承载模型与留痕；不做词性过滤（那是 [DictPosFilter] 职责）、不做义项档位排序与
 *   义项长度 / 条数裁剪（那是 [DictSenseRanker] 职责）、不做缓存分域（那是 [DictCachePolicy]
 *   职责）；不解析字典原文二进制、不查表、不接查词链路与 ui 展示层。
 * - 上游字典件把一条词条的释义正文落成一个字符串喂给 [DictExampleExtractor] 即可；
 *   本件不引用上述既有件的内部符号。
 *
 * 〔封闭集锚点（W21 兜底）〕
 * 现有词库转储格式 `docs/数据-词库格式与索引-20261202.md:25` 记 rest 字段恒为
 * 「释义 / source / confidence」三列，规格切片与数据源索引均未登记例句引导符写法与
 * 例句条数 / 字数上限；故引导符封闭集与三个阈值均为兜底定义，取值理由见 [DictExampleLimits]。
 * 扩引导符或改上限只改本件对应枚举 / 常量，抽取器与调用方不散落魔法键。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 例句抽取阈值集中处：释义整段上限 / 例句条数上限 / 单句字数上限只在此处出现一次，
 * 改口径只改本对象，不在抽取器与调用方散落魔法数（W21）。
 */
object DictExampleLimits {

    /**
     * 释义整段允许的最大字符数；超出整批落 [DictExampleResult.Rejected]，不静默截断、
     * 不猜意图。
     *
     * 兜底理由：规格无条目。单义项长度口径见 [DictSenseRanker.MAX_SENSE_LENGTH]（200 字）；
     * 释义整段可能拼多个义项与例句行，取其 2.5 倍即 500 字覆盖古籍长训释，超出视为脏数据
     * 或多条释义被拼入同一字段，交上游核对。
     */
    const val MAX_DEFINITION_LENGTH: Int = 500

    /**
     * 存活例句条数上限；超出按出现次序截断保留前 N 条，被裁条目逐条进事件留痕并回报总数，
     * 不静默丢。
     *
     * 兜底理由：规格无条目；取值对齐 [DictSenseRanker.MAX_SENSE_COUNT]（8 条），
     * 同一词条的例句量级与义项量级相当，8 条足够展示常用用例，同时挡住极端词典一次性灌入
     * 数十条例句撑爆释义区。
     */
    const val MAX_EXAMPLE_COUNT: Int = 8

    /**
     * 单条例句允许的最大字符数；超出截断到上限并标 [DictExample.truncated]，原长与截断位
     * 进事件留痕，不静默切尾。
     *
     * 兜底理由：规格无条目；取值对齐 [DictCacheLimits.MAX_KEY_LENGTH]（60 字）与
     * [DictCandidateLimits.MAX_NAME_LENGTH]（60 字）。例句为引句 / 短语，60 字覆盖
     * 完整短句；超长片段多为训释混入或多句未分隔，截断后由展示层按需展开。
     */
    const val MAX_EXAMPLE_LENGTH: Int = 60
}

/**
 * 例句引导符封闭集：四种起头标记；`code` 为跨词典回包统一认的稳定键，`literal` 为
 * 释义正文里实际匹配的写法。
 *
 * 匹配口径：按原文写法做子串识别；`literal` 不做大小写 / 全半角折叠（归一属上游标注层
 * 职责，本件不越界）。
 */
enum class ExampleMarker(val code: String, val literal: String) {

    /** 短式冒号引导符：`例：`。 */
    EXAMPLE_COLON("example_colon", "例："),

    /** 全式冒号引导符：`例句：`。 */
    SENTENCE_COLON("sentence_colon", "例句："),

    /** 全式间隔号引导符：`例句·`。 */
    SENTENCE_DOT("sentence_dot", "例句·"),

    /** 箭头引导符：`→`。 */
    ARROW("arrow", "→");

    public companion object {

        /**
         * 引导符按原文长度降序排列，供抽取器最长优先匹配；同一起点上先认长写法，
         * 避免短前缀抢先吃掉长引导符。
         */
        fun ordered(): List<ExampleMarker> = values().sortedByDescending { it.literal.length }
    }
}

/**
 * 单条例句模型：识别成功后落在释义文本中的一条用例。
 *
 * @param index 例句序号，从 1 起，按在释义中的出现次序编号；输出升序稳定排列
 * @param text 例句文本；已去首尾空白；超 [DictExampleLimits.MAX_EXAMPLE_LENGTH] 时为截断后的前缀
 * @param marker 本句起头的引导符（封闭集内），供回源比对写法
 * @param truncated `true` 表示正文超单句字数上限被截断；`false` 为原文未截
 * @param markerOffset 引导符在原释义中的下标（字符序），供回源定位；与序号互不替代
 */
data class DictExample(
    val index: Int,
    val text: String,
    val marker: ExampleMarker,
    val truncated: Boolean,
    val markerOffset: Int,
)

/**
 * 抽取过程事件留痕：提交 / 抽出 / 单句截断 / 超条数裁剪 / 空白例句逐条记录；
 * 成功态带事件清单，字段为空列表表示该类未发生。
 */
sealed interface DictExampleEvent {

    /** 释义已进入抽取器；记录整段长度与识别到的引导符命中数（裁剪前）。 */
    data class Submitted(
        val definitionLength: Int,
        val markerHits: Int,
    ) : DictExampleEvent

    /** 一条例句被抽出；记下序号、引导符与归一后文本，供回源比对。 */
    data class Extracted(
        val index: Int,
        val marker: ExampleMarker,
        val text: String,
    ) : DictExampleEvent

    /** 一条例句超单句字数上限被截断；记序号、原长与保留长度，截断位可回源。 */
    data class SingleTruncated(
        val index: Int,
        val originalLength: Int,
        val keptLength: Int,
    ) : DictExampleEvent

    /** 例句条数超上限：按出现次序裁掉靠后条目；记命中总数与保留条数，不静默丢。 */
    data class CountOverflow(
        val totalFound: Int,
        val keptCount: Int,
    ) : DictExampleEvent

    /** 引导符后为空白文本（空串 / 纯空白）；整批拒绝前逐条留痕，记下序号、引导符与原文。 */
    data class BlankExample(
        val index: Int,
        val marker: ExampleMarker,
        val rawText: String,
    ) : DictExampleEvent
}

/**
 * 拒绝逐条记录：定位到出问题的序号 / 引导符，供上游核对脏数据；不猜意图、不降级成默认例句。
 */
data class ExampleOffense(

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    val kind: Kind,

    /** 出问题的例句序号（从 1 起）；类别与例句无关时为 `null`。 */
    val index: Int?,

    /** 出问题的引导符；类别与引导符无关时为 `null`。 */
    val marker: ExampleMarker?,

    /** 具体原因一句话，可直接回源核对。 */
    val reason: String,
) {

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    enum class Kind {

        /** 释义为空：`null` / 空串 / 全空白，无文本可抽例句。 */
        EMPTY_DEFINITION,

        /** 释义整段超 [DictExampleLimits.MAX_DEFINITION_LENGTH] 上限。 */
        DEFINITION_TOO_LONG,

        /** 引导符后归一后为空白：空串 / 纯空白例句。 */
        BLANK_EXAMPLE,
    }
}

/**
 * 例句抽取结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 三态互斥：
 * - [Extracted]：至少抽出一条存活例句；带例句数、总字数、条数裁剪与截断留痕；
 * - [NoExample]：释义非空且未超上限，但全文无引导符；带原因，不挂空清单让展示层自行猜；
 * - [Rejected]：释义为空 / 释义超上限 / 例句空串，整批拒绝，逐条带原因。
 */
sealed interface DictExampleResult {

    /**
     * 已抽取态：至少一条存活例句；输出按出现次序升序稳定排列，不依赖 hash 序。
     *
     * @param examples 抽出的例句清单；顺序即展示顺序，序号从 1 起
     * @param keptCount 保留例句条数，与 [examples] 长度一致
     * @param totalFound 裁剪前识别到的引导符命中总数；超条数时 ≥ [keptCount]
     * @param totalChars 存活例句文本总字数（保留条目长度之和）
     * @param overflowCount 超条数上限被裁掉的例句条数；未超上限为 0
     * @param events 全过程留痕事件清单（含截断 / 超条数留痕）
     */
    data class Extracted(
        val examples: List<DictExample>,
        val keptCount: Int,
        val totalFound: Int,
        val totalChars: Int,
        val overflowCount: Int,
        val events: List<DictExampleEvent>,
    ) : DictExampleResult

    /**
     * 无例句态：释义非空、未超上限，但全文未出现封闭集内引导符。
     *
     * @param reason 无例句原因一句话，供上层提示「本条无引用用例」
     * @param events 全过程留痕事件清单
     */
    data class NoExample(
        val reason: String,
        val events: List<DictExampleEvent>,
    ) : DictExampleResult

    /**
     * 拒绝态：输入不合法，整批不做抽取；逐条记下非法记录，交上游修正数据源。
     *
     * @param reason 整批拒绝原因概述
     * @param offenses 逐条非法记录清单（类别 / 序号 / 引导符 / 原因）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<ExampleOffense>,
    ) : DictExampleResult
}
