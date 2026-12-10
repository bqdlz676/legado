package io.legado.app.core.bubble

/**
 * 气泡正文「截断 ↔ 展开」状态机冻结纯 JVM 内核（A 段写码期；core 侧只落不可变状态与封闭事件，
 * 不接 UI 渲染、不触网、不读时钟、不引平台类型）。
 *
 * 〔分工划界〕上下文摘录的一次性预算标志归 [BubbleContextEnricher]；抽屉 / 贴字气泡的导航生命周期
 * 归 [BubbleSheetStint]。本件只回答「一段气泡正文在字数 / 行数双阈值下是否截断、截断落在哪种边界、
 * 展开后如何回到原文并留快照」，不做上下文富化、不做排布、不补渲染层省略号。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；空 / 纯空白 / 超长 / 不可展开各带显式原因码，
 * 禁 `null` 兜底、禁默认值静默降级；阈值集中在 [BubbleTruncationBudget]，改口径只改这里。
 */

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 截断 / 展开状态机阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕行数锚 `docs/落文-规格切片/切片-02-气泡协议.md:6`：`body: String, // 气泡内 2~3 行解释`，
 * 取上限 3 行；字数与超长拒绝线规格未给口径，按下方逐条兜底理由取值。
 */
object BubbleTruncationBudget {

    /** 气泡正文保留行数上限；锚切片-02:6「气泡内 2~3 行解释」，取上限 3 行。 */
    const val MAX_LINES: Int = 3

    /**
     * 气泡正文保留字数上限；规格未给字数口径（切片-02:6 仅给 2~3 行）。
     * 兜底：横排一行约 16 字 × 3 行 = 48 字，与既有 [BubbleContextEnricher] 摘录预算 40 字同档偏宽，
     * 留给标点与留白余量；B 段接线时若规格补字数口径，只改本常量。
     */
    const val MAX_CHARS: Int = 48

    /**
     * 超长拒绝线：正文超过此字符数不硬切，直接落 [BubbleTruncationState.Rejected] 交上层分段处理。
     * 兜底：规格未给气泡正文超长线；取 20_000 字（约一章短文量级），超出即认为不是单气泡可承载内容，
     * 不在气泡内做二次截断。
     */
    const val REJECT_ABOVE_CHARS: Int = 20_000
}

/** 截断由哪一档阈值先触发；供上层区分「撑长行」与「撑多行」两类超长。 */
enum class TriggerKind {

    /** 字数阈值先触发：单行 / 少行文本超出字数预算。 */
    CHAR_BUDGET,

    /** 行数阈值先触发：短行堆叠超出行数预算。 */
    LINE_BUDGET,
}

/** 截断落点的语义边界种类；找不到句读 / 换行边界时退到硬位置并标 [BubbleTruncationState.Truncated.hardCut]。 */
enum class BoundaryKind {

    /** 句读标点后收口（。！？；! ? ; …），保留段以标点结尾。 */
    SENTENCE_END,

    /** 换行边界收口，保留段不含被切行的换行符。 */
    LINE_BREAK,

    /** 硬位置收口：预算内找不到任何语义边界，按字符预算硬切。 */
    HARD,
}

/** 失败态原因码；空 / 纯空白 / 对不可展开态请求展开各占一档，不共用一条笼统失败。 */
enum class FailureReason {

    /** 正文为空串，连字符都没有。 */
    EMPTY,

    /** 正文为纯空白（空格 / 制表 / 换行），无有效内容。 */
    BLANK,

    /** 对拒绝态 / 失败态请求展开；该状态不持有可还原的截断快照。 */
    NOT_EXPANDABLE,
}

/** 拒绝态原因码；超长拒绝与其他边界态分开，便于上层按码分流。 */
enum class TruncationRejectReason {

    /** 正文超出超长拒绝线，拒绝硬切，交上层分段。 */
    TOO_LONG,
}

/**
 * 状态机事件；封闭分支，上层按事件驱动 [BubbleTruncator] 推进状态。
 */
sealed class BubbleTruncationEvent {

    /**
     * 首次截断请求：对一段正文按字数 / 行数预算出初始状态。
     *
     * @param text 待截断正文；空串 / 纯空白 / 超长分别落失败态与拒绝态。
     * @param charBudget 字数保留上限；≤ 0 按 [BubbleTruncationBudget.MAX_CHARS] 收口。
     * @param lineBudget 行数保留上限；≤ 0 按 [BubbleTruncationBudget.MAX_LINES] 收口。
     */
    data class Truncate(
        val text: String,
        val charBudget: Int = BubbleTruncationBudget.MAX_CHARS,
        val lineBudget: Int = BubbleTruncationBudget.MAX_LINES,
    ) : BubbleTruncationEvent()

    /** 展开事件：已截断态回到完整文本并保留截断快照；对已展开态重复展开幂等。 */
    object Expand : BubbleTruncationEvent()

    /** 收回事件：已展开态回到原截断快照；非展开态原样返回。 */
    object Collapse : BubbleTruncationEvent()
}

/**
 * 截断 / 展开状态机结论（sealed 五分支；四个边界态各带非空原因码或定位信息，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽五分支，不允许把任一结论读成默认空串或空占位。
 */
sealed class BubbleTruncationState {

    /** 完整态：文本在字数 / 行数双阈值内，无需截断，[fullText] 即上屏原文。 */
    data class Intact(
        val fullText: String,
    ) : BubbleTruncationState()

    /**
     * 已截断态：保留段 + 原文本快照 + 保留字数 + 省略号落点 + 边界种类。
     *
     * @param originalText 截断前完整原文；展开时据此还原，不做二次加工。
     * @param retainedText 上屏保留段；省略号由渲染层在 [ellipsisAt] 处补，本件不塞省略号字符。
     * @param keptChars 保留字数，恒等于 [retainedText.length]，供上层核对预算口径。
     * @param ellipsisAt 省略号在保留段中的插入位置（恒为保留段长度，追加在段尾）。
     * @param cutOffset 截断点在 [originalText] 中的偏移（含），即保留段末字符的下一位置。
     * @param trigger 先触发的阈值档（字数 / 行数）。
     * @param boundary 截断落点边界种类。
     * @param hardCut true = 找不到语义边界退到硬位置；false = 落在句读或换行边界。
     */
    data class Truncated(
        val originalText: String,
        val retainedText: String,
        val keptChars: Int,
        val ellipsisAt: Int,
        val cutOffset: Int,
        val trigger: TriggerKind,
        val boundary: BoundaryKind,
        val hardCut: Boolean,
    ) : BubbleTruncationState()

    /**
     * 已展开态：回到完整文本，[snapshot] 保留原截断快照供收回，展开不丢弃截断上下文。
     *
     * @param fullText 展开后的完整原文，与快照 [Truncated.originalText] 逐字一致。
     * @param snapshot 展开前的截断态快照；收回事件据此还原。
     */
    data class Expanded(
        val fullText: String,
        val snapshot: Truncated,
    ) : BubbleTruncationState()

    /**
     * 超长拒绝态：正文超出超长拒绝线，本件不硬切，交上层分段处理。
     *
     * @param reason 拒绝原因码，当前仅 [TruncationRejectReason.TOO_LONG]。
     * @param detail 非空定位说明，带实际长度与拒绝线，供上层留痕。
     * @param length 正文实际字符数。
     */
    data class Rejected(
        val reason: TruncationRejectReason,
        val detail: String,
        val length: Int,
    ) : BubbleTruncationState()

    /**
     * 失败态：空 / 纯空白 / 不可展开；[detail] 非空带定位，不拿空串冒充正常结论。
     *
     * @param reason 失败原因码。
     * @param detail 非空定位说明，带字符数或原失败态原因。
     */
    data class Failed(
        val reason: FailureReason,
        val detail: String,
    ) : BubbleTruncationState()
}
