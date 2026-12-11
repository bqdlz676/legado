package io.legado.app.core.quote

/**
 * 引文脚注编号状态机的模型与封闭状态族：登记条目（编号 / 引文键 / 片段摘要 / 引用次数）、
 * 五态互斥结论、输入事件与删除结果。
 *
 * 为什么存在：WB09 [QuoteExcerptor] 只摘用户选区、WB38 [QuoteWindowCutter] 只裁命中周边
 * 上下文窗口；本件管「同一引文在正文里被多次引用时合并到同一编号、新引文编号从 1 递增、
 * 删除条目后编号退役不复用」。本件不持有平台类型、不读时钟与全局状态，core 零
 * `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔编号口径〕
 * - 编号从 1 起递增，同键复用既有编号；新键分配下一个未退役号，禁跳号。
 * - 删除某条后其余编号不变；被删编号退役，后续新键不从退役号补位，避免正文既有引用错位。
 * - 查重以归一后的引文键为准：去空白 + 大小写折叠 + 全角数字 / 字母归半角，规则见
 *   [QuoteFootnoteIndexer]。
 */

/**
 * 编号上限：单章可分配的最大脚注编号；在册条目达到该值后新键落 [FootnoteState.Capped]。
 *
 * 兜底取值：规格切片（`docs/落文-规格切片/切片-09-阅读页竖排.md`、`切片-25-卡片设计规格.md`）
 * 只给定稿字号与卡片几何，未给脚注编号条数上限；取 999 为三位十进制上标可表达上限，
 * 超出交上层拆章 / 精简引文，不在内核静默截断。
 */
const val MAX_FOOTNOTE_NUMBER: Int = 999

/**
 * 引文键归一后长度上限：超过即整键拒绝登记，不做前缀截断。
 *
 * 取值依据：对齐 `core/compute/SearchHitRanker.kt:58` `SHORT_DOC_REF_LENGTH = 400` 的
 * 引用片段长度先例；规格未单列引文键长，跨件口径不另立数字。
 */
const val MAX_FOOTNOTE_KEY_LENGTH: Int = 400

/**
 * 单条引文脚注登记快照（不可变纯数据；编号器只产出只读副本，调用方不得就地改动）。
 *
 * @property number 脚注编号（从 1 递增；删除后编号退役不复用）
 * @property normalizedKey 归一后的引文键，查重与回查都按它比对
 * @property excerptSummary 原文片段摘要（首登写入，重复引用合并时不覆盖）
 * @property referenceCount 被引用次数；首登为 1，同键再次登记累加
 */
data class QuoteFootnoteEntry(
    val number: Int,
    val normalizedKey: String,
    val excerptSummary: String,
    val referenceCount: Int,
)

/**
 * 拒绝原因码：封闭枚举，区分空键 / 键超长 / 编号溢出，禁裸字符串兜底、禁把畸形键与溢出混进
 * 同一分支。
 */
enum class FootnoteRejectReason {

    /** 空键：归一后为空串或全空白，无引文可登记。 */
    EMPTY_KEY,

    /** 键超长：归一后长度超过 [MAX_FOOTNOTE_KEY_LENGTH]，整键拒绝不截断。 */
    KEY_TOO_LONG,

    /** 编号溢出：待分配编号超过 [MAX_FOOTNOTE_NUMBER]（防御分支，上限闸先行拦截）。 */
    NUMBER_OVERFLOW,
}

/**
 * 引文脚注编号封闭状态族：空 / 已编号 / 重复合并 / 上限截断 / 拒绝 五态互斥，禁 `null`
 * 字段、禁抛异常、禁静默降级、禁空白态；同输入两次推进逐字段一致。
 */
sealed interface FootnoteState {

    /** 空态：尚无在册条目，编号器刚初始化。 */
    object Empty : FootnoteState

    /**
     * 已编号：新键首次登记并分配编号。
     *
     * @property entry 本次落位的条目快照
     * @property maxNumber 当前在册条目里的最大编号
     */
    data class Numbered(
        val entry: QuoteFootnoteEntry,
        val maxNumber: Int,
    ) : FootnoteState

    /**
     * 重复引用合并：归一后命中既有键，复用原编号并累加引用次数；摘要保留首登版本。
     *
     * @property entry 更新后的条目快照（次数已累加）
     * @property existingNumber 复用的既有编号
     * @property newCount 本次累加后的总次数
     */
    data class Merged(
        val entry: QuoteFootnoteEntry,
        val existingNumber: Int,
        val newCount: Int,
    ) : FootnoteState

    /**
     * 上限截断：在册条目已满 [MAX_FOOTNOTE_NUMBER]，本次新键不登记、不分配编号。
     *
     * @property limit 编号上限
     * @property rejectedKey 被截断的原始引文键（未归一原文，留痕核对用）
     * @property currentCount 截断时在册条目数
     */
    data class Capped(
        val limit: Int,
        val rejectedKey: String,
        val currentCount: Int,
    ) : FootnoteState

    /**
     * 拒绝：空键 / 键超长 / 编号溢出；[reasonCode] 为封闭原因码，[reason] 为人话留痕，
     * 待补齐后可重试。
     */
    data class Rejected(
        val reasonCode: FootnoteRejectReason,
        val reason: String,
    ) : FootnoteState
}

/**
 * 删除结果封闭族：编号已退役 / 键未命中；退役编号后续不复用。
 */
sealed interface FootnoteRemoval {

    /** 已删除：[number] 编号退役，后续新键不从该号起补。 */
    data class Removed(val number: Int) : FootnoteRemoval

    /** 未命中：归一后键不在登记表中，登记表内容不变。 */
    data class NotFound(val key: String) : FootnoteRemoval
}

/**
 * 编号器输入事件：登记 / 删除；事件本身不可变、不携带可变状态，保证同一事件序列两次推进
 * 结果确定。
 */
sealed interface FootnoteEvent {

    /** 登记一条引文：[key] 引文键，[excerptSummary] 原文片段摘要。 */
    data class Add(
        val key: String,
        val excerptSummary: String,
    ) : FootnoteEvent

    /** 删除一条引文：按归一后的键退役编号。 */
    data class Remove(val key: String) : FootnoteEvent
}
