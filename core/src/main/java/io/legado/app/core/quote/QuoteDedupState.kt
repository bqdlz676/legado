package io.legado.app.core.quote

/**
 * 重复摘录去重与合并状态机的模型、封闭状态族与输入事件。
 *
 * 为什么存在：同一本书同一章里，用户可能对同一段文字反复划词，或摘出「长句 / 短句」
 * 两条互为包含的摘录；导出与卡片列表若原样平铺，同一出处会重复占位。本件把「判等键、
 * 保留条目、来源次数与来源留痕、三态结论」的结构体固定下来，去重合并规则内核归
 * [QuoteDeduplicator]。本件不持有平台类型、不读时钟与全局状态，core 零
 * `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔口径冻结〕
 * - 判等范围：同书 id + 同章下标 + 归一文本完全相同才算重复；跨书、跨章不合并。
 * - 包含合并：同书同章内短串被长串归一文本包含时，保留长串并累计来源次数；
 *   短串短于 [MIN_COMPARABLE_LENGTH] 不做包含判定，防单字噪声误合。
 * - 归一规则：连续空白折叠为单个半角空格、去首尾空白；空白字符集合见
 *   [DEDUP_WHITESPACE_CHARS]。不归一大小写、不做繁简 / 全半角折叠（归一归文本规范化层）。
 * - 任何残缺 / 非法输入（文本空白、书 id 空白、章下标负值）一律落封闭
 *   [DedupState.Rejected] 分支；禁 `null` 兜底、禁抛异常、禁静默降级、禁空白态。
 */

/**
 * 归一剔除 / 折叠的空白集合：半角空格 / 制表 / 换行 / 回车 / 全角空格 / 不换行空格。
 *
 * 与同包 [QuoteFootnoteIndexer] 的空白集合同表；新增空白种类只改此处，不在分支散落。
 */
internal val DEDUP_WHITESPACE_CHARS: Set<Char> = setOf(
    ' ', '\t', '\n', '\r', '\u3000', '\u00A0',
)

/**
 * 摘录最短可比长度（归一后码元数，含本值才参与包含判定）。
 *
 * 兜底取值（W21：规格切片与八项新功能原文均无摘录包含判定最短长度条目，已全目录 grep
 * `docs/落文-规格切片/` 与 `docs/落文-原文/落文-原文-04-八项新功能.md` 确认）：单字 /
 * 极短片段在任意长句里几乎必然出现，包含判定噪声过大；对齐既有先例
 * `core/annotate/AnnotationAnchor.kt:41` `EXCERPT_MIN_LENGTH = 2` 的锚片段最短有效
 * 长度口径，跨件不另立数字。
 */
const val MIN_COMPARABLE_LENGTH: Int = 2

/**
 * 摘录记录：一条已摘出的引文快照；身份字段由调用方给定，本件不补造书名 / 章名。
 *
 * @property id 摘录唯一标识；同输入内稳定，用于来源留痕与并列兜底
 * @property bookId 书 id；空白视为身份缺失，整条拒绝
 * @property chapterIndex 章下标（0 起始）；负值视为非法，整条拒绝
 * @property text 摘录原文；纯空白视为空摘录，整条拒绝
 * @property timestamp 摘录时间戳（调用方时钟口径，毫秒）；完全相同去重时保留最新者
 */
data class QuoteExcerptRecord(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val text: String,
    val timestamp: Long,
)

/**
 * 去重合并后的保留条目：保留原摘录快照，累计来源次数与来源 id 清单；合并禁丢来源信息。
 *
 * @property record 保留下来的摘录快照（完全相同去重取最新时间戳；包含合并保留长串）
 * @property sourceCount 来源次数；合并进来的重复 / 被包含条目数累计，单条为 1
 * @property sourceIds 全部来源摘录 id，按输入先后保序；保留条目自身 id 在内
 */
data class DedupedExcerpt(
    val record: QuoteExcerptRecord,
    val sourceCount: Int,
    val sourceIds: List<String>,
)

/**
 * 拒绝原因码：封闭枚举，区分文本空白 / 书 id 空白 / 章下标负值，禁裸字符串兜底、
 * 禁把畸形身份与非法下标混进同一分支。
 */
enum class DedupRejectReason {

    /** 文本空白：归一后为空串或全空白，无摘录可去重。 */
    BLANK_TEXT,

    /** 书 id 空白：身份缺失，摘录无法回源到具体书。 */
    BLANK_BOOK_ID,

    /** 章下标负值：章节定位非法，不静默按 0 或末章兜底。 */
    NEGATIVE_CHAPTER_INDEX,
}

/**
 * 去重封闭状态族：已去重 / 无需去重 / 拒绝 三态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface DedupState {

    /**
     * 已去重：发生过完全相同去重或包含关系合并；[retained] 为保留条目序列。
     *
     * @property retained 保留条目，按章下标、归一文本升序稳定输出
     * @property retainedCount 保留条数（= [retained].size）
     * @property removedCount 移除条数；与保留条数之和守恒，等于合法输入条数
     */
    data class Deduplicated(
        val retained: List<DedupedExcerpt>,
        val retainedCount: Int,
        val removedCount: Int,
    ) : DedupState

    /**
     * 无需去重：输入无完全相同、无包含关系，原样保留；[retained] 为排序后的原条目。
     *
     * @property retained 原样保留的条目序列；单条 / 空输入均落本态
     */
    data class NoDuplicates(val retained: List<DedupedExcerpt>) : DedupState

    /**
     * 拒绝：文本空白 / 书 id 空白 / 章下标负值；[reasonCode] 为封闭原因码，
     * [reason] 为人话留痕，[rejectedId] 为触发拒绝的摘录 id，待补齐后可重试。
     */
    data class Rejected(
        val reasonCode: DedupRejectReason,
        val reason: String,
        val rejectedId: String,
    ) : DedupState
}

/** 去重器输入事件：提交一批摘录供去重合并；事件本身不可变、不携带可变状态。 */
sealed interface DedupEvent {

    /**
     * 提交一批摘录；[excerpts] 顺序即输入先后，输出稳定性与来源留痕顺序以此为准。
     */
    data class Submit(val excerpts: List<QuoteExcerptRecord>) : DedupEvent
}
