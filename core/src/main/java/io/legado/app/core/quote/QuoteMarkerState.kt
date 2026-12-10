package io.legado.app.core.quote

/**
 * 同一文档内引文角标编号分配与重复引用合并状态机的模型、封闭状态族与输入事件。
 *
 * 为什么存在：一段分享卡 / 批注正文里，同一来源的引文可能在多处被再次引用；角标若每次
 * 出现都另起新号，读者无法把重复指向同一出处。本件把「按出现序升序编号、同一来源键复用
 * 首编号并累计复用次数、编号到上限后后续来源未编号并计数、畸形输入封闭拒绝」的结构体固定
 * 下来，分配规则内核归 [QuoteMarkerAssigner]。本件不持有平台类型、不读时钟与全局状态，
 * core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔编号口径〕
 * - 编号从 1 起按出现序（[QuoteMarkerQuote.order]）升序分配，禁跳号、禁重号。
 * - 同一来源键（去首尾空白后逐字相同）复用首登编号；首登复用次数为 1，再次出现累加。
 * - 归一规则仅去首尾空白；大小写 / 全半角折叠归文本规范化层，本件不另做折叠（口径同
 *   [QuoteDedupState]）。
 * - 任何残缺 / 非法输入（空引文集、来源键空白 / 超长、出现序重复、编号上限非正、引文数
 *   超硬上限）一律落封闭 [MarkerState.Rejected] 分支；禁 `null` 兜底、禁抛异常、禁静默
 *   降级、禁空白态。
 */

/**
 * 编号硬上限：单次分配可在册的最大不同来源编号；出现条目数超过该值整批拒绝为
 * [MarkerRejectReason.EXCERPT_OVER_LIMIT]。
 *
 * 兜底取值（W21：已全目录 grep `docs/落文-规格切片/` 与 `docs/落文-原文/落文-原文-04-
 * 八项新功能.md`，无引文角标编号条数条文）：取 999，对齐同包 [MAX_FOOTNOTE_NUMBER]
 * 的三位十进制上标可表达上限口径，跨件不另立数字；超出交上层拆章 / 精简引文，不在内核
 * 静默截断。
 */
const val MAX_MARKER_NUMBER: Int = 999

/**
 * 来源键长度上限（去首尾空白后码元数）：超过即整条拒绝登记，不做前缀截断。
 *
 * 兜底取值（W21：规格未单列来源键长）：取 400，对齐同包 [MAX_FOOTNOTE_KEY_LENGTH] 的
 * 引文键长先例；规格无条目，跨件口径不另立数字。
 */
const val MAX_MARKER_SOURCE_KEY_LENGTH: Int = 400

/**
 * 单条引文角标输入：一条正文中的引文出现记录；身份字段由调用方给定，本件不补造出处页。
 *
 * @property sourceKey 来源键；去首尾空白后空白视为身份缺失，整条拒绝
 * @property location 出处页（书名 / 章节 / 进度等定位串，调用方口径）；不参与查重与编号
 * @property order 出现序（同一文档内从 0 或 1 起始的先后序号）；重复即拒绝，编号按它归一
 */
data class QuoteMarkerQuote(
    val sourceKey: String,
    val location: String,
    val order: Int,
)

/**
 * 编号登记快照（不可变纯数据；分配器只产出只读副本，调用方不得就地改动）。
 *
 * @property number 角标编号（从 1 递增；同一来源首登分配，后续出现复用本号）
 * @property sourceKey 归一（去首尾空白）后的来源键，查重与回查都按它比对
 * @property reuseCount 复用次数；首登为 1，同来源再次出现累加
 */
data class MarkerNumberRecord(
    val number: Int,
    val sourceKey: String,
    val reuseCount: Int,
)

/**
 * 拒绝原因码：封闭枚举，区分空集 / 上限非正 / 引文数超硬上限 / 来源键空白 / 键超长 /
 * 出现序重复，禁裸字符串兜底、禁把畸形身份与非法序号混进同一分支。
 */
enum class MarkerRejectReason {

    /** 引文集为空：无任何引文出现记录，无可编号对象。 */
    EMPTY_COLLECTION,

    /** 编号上限非正：传入的分配上限 ≤ 0，无法作为编号上界。 */
    NON_POSITIVE_LIMIT,

    /** 引文数超上限：出现条目数超过 [MAX_MARKER_NUMBER] 硬上限，整批拒绝不截断。 */
    EXCERPT_OVER_LIMIT,

    /** 来源键空白：去首尾空白后为空串，无引文可回源。 */
    BLANK_SOURCE_KEY,

    /** 来源键超长：归一后长度超过 [MAX_MARKER_SOURCE_KEY_LENGTH]，整条拒绝不截断。 */
    KEY_TOO_LONG,

    /** 出现序重复：两条记录携带同一 [QuoteMarkerQuote.order]，先后次序无法唯一确定。 */
    DUPLICATE_ORDER,
}

/**
 * 角标编号封闭状态族：已编号 / 已耗满 / 拒绝 三态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次分配逐字段一致。
 */
sealed interface MarkerState {

    /**
     * 已编号：全部合法出现都落了编号；[records] 为编号清单，[totalReuseCount] 为重复
     * 出现总次数（各条目 reuseCount 减 1 之和）。
     *
     * @property records 编号登记快照，按编号升序稳定输出
     * @property totalReuseCount 重复引用总次数；无复用为 0
     */
    data class Numbered(
        val records: List<MarkerNumberRecord>,
        val totalReuseCount: Int,
    ) : MarkerState

    /**
     * 已耗满：不同来源数达到编号上限 [limit]，后续新来源未编号；已在册来源的再次出现仍
     * 复用既有编号。耗满不静默：[unnumberedCount] 留痕未编号出现条数。
     *
     * @property records 已在册编号登记快照，按编号升序稳定输出
     * @property unnumberedCount 未编号出现条数（未拿到编号的新来源出现次数）
     * @property limit 本次分配使用的编号上限
     */
    data class Exhausted(
        val records: List<MarkerNumberRecord>,
        val unnumberedCount: Int,
        val limit: Int,
    ) : MarkerState

    /**
     * 拒绝：空集 / 上限非正 / 超硬上限 / 来源键空白 / 键超长 / 出现序重复；[reasonCode]
     * 为封闭原因码，[reason] 为人话留痕，[rejectedKey] 为触发拒绝的原始来源键（空集 /
     * 序号类原因留空串），[rejectedOrder] 为触发拒绝的出现序（其余原因留 `null`）。
     */
    data class Rejected(
        val reasonCode: MarkerRejectReason,
        val reason: String,
        val rejectedKey: String,
        val rejectedOrder: Int?,
    ) : MarkerState
}

/** 角标编号分配输入事件：提交一批引文出现记录供编号；事件本身不可变、不携带可变状态。 */
sealed interface MarkerEvent {

    /**
     * 提交一批引文出现记录；[quotes] 顺序任意，分配器内部按 [QuoteMarkerQuote.order]
     * 归一；[limit] 为本批编号上限，非正落 [MarkerRejectReason.NON_POSITIVE_LIMIT]。
     */
    data class Submit(
        val quotes: List<QuoteMarkerQuote>,
        val limit: Int = MAX_MARKER_NUMBER,
    ) : MarkerEvent
}
