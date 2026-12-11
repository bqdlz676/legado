package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 气泡文本脚注标记识别与配对的阈值集中处；上层只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md:6` 只给气泡正文「2~3 行解释」的篇幅口径，
 * 全篇未给扫描文本长度上限、脚注注号编号上限与并列引用条数上限；`docs/落文-原文/` 各篇亦无
 * 脚注标记形态与编号条目。本件三项阈值均为兜底，取值对齐同仓既有先例，理由见各常量 KDoc；
 * B 段接线若规格补脚注口径，只改本对象一处。
 */
object FootnoteBudget {

    /**
     * 单次解析文本的字符长度上限（按码元计，非字节）。
     * 兜底理由：规格切片未给扫描文本线；对齐同域先例 `core/bubble/QuantitySpanState.kt:21`
     * `MAX_TEXT_LENGTH = 4096`，覆盖一段短气泡正文并拦超长串拖成长尾；core 内核不读章文全量，
     * 超长串交上层分段后再扫。
     */
    const val MAX_TEXT_LENGTH: Int = 4096

    /**
     * 脚注注号（识别后的归一整数）上限；注号超过即落拒绝，不在内核压缩编号。
     * 兜底理由：规格未给注号编号线；对齐同仓脚注编号先例
     * `core/quote/QuoteFootnoteState.kt:26` `MAX_FOOTNOTE_NUMBER = 999`（三位十进制上标可表达
     * 上限），跨件不另立数字；超出交上层拆章 / 精简注文。
     */
    const val MAX_NOTE_NUMBER: Int = 999

    /**
     * 单次解析回报的引用点条数上限；超出后截断回报集，[BubbleFootnoteState.Paired.totalCitations]
     * 仍记真实总数。
     * 兜底理由：气泡正文仅 2~3 行（切片-02:6），并列脚注引用稀疏；对齐同域先例
     * `core/bubble/QuantitySpanState.kt:28` `MAX_HITS = 32`，留足并列余量，防长摘录撑爆上层清单；
     * 截断只裁回报集，不改识别规则。
     */
    const val MAX_CITATIONS: Int = 32
}

/** 脚注标记形式封闭集：半角 / 全角方括号、圈号、上标数字；未知形式不入结果，不猜归属。 */
enum class FootnoteForm {

    /** 方括号注号：`[1]` / `［12］`，括号内为阿拉伯数字（半角 / 全角）。 */
    BRACKET,

    /** 圈号：①–⑳、㉑–㉟ 等带圈数字，按圈位归一为整数注号。 */
    CIRCLED,

    /** 上标数字：⁰¹²³⁴⁵⁶⁷⁸⁹ 组成的上标数字串，按位解码为整数注号。 */
    SUPERSCRIPT,
}

/**
 * 气泡正文内一处脚注引用点（不可变纯数据；跨度为 0 起始半开 `[start, end)`，与 Kotlin
 * `substring(start, end)` 一致；原文片段留痕，不做改写）。
 *
 * @param start 片段起点下标（含）；恒 ≥ 0。
 * @param end 片段止点下标（不含）；恒 > [start]。
 * @param noteNumber 归一注号（1 起整数）；与定义按同号配对。
 * @param form 标记形式，取自 [FootnoteForm]。
 * @param raw 原文片段（含括号 / 圈号 / 上标原字），留痕回源与高亮切片。
 */
data class FootnoteCitation(
    val start: Int,
    val end: Int,
    val noteNumber: Int,
    val form: FootnoteForm,
    val raw: String,
)

/**
 * 文末一条脚注定义（不可变纯数据；注号与正文分离，正文为定义行标记之后的留痕文本）。
 *
 * @param noteNumber 归一注号（1 起整数）；与正文引用点按同号配对。
 * @param body 定义正文（标记之后的行内文本，首尾空白已裁；不含标记本身）。
 * @param raw 定义整行原文，留痕回源是哪一条定义。
 * @param start 定义行起点下标（含）。
 * @param end 定义行止点下标（不含）。
 */
data class FootnoteDefinition(
    val noteNumber: Int,
    val body: String,
    val raw: String,
    val start: Int,
    val end: Int,
)

/**
 * 一个注号的配对结果：同一注号的多处引用共用同一条定义（多引用一注），引用清单按下标升序。
 *
 * @param noteNumber 归一注号。
 * @param definition 配对到的脚注定义；缺失定义的引用不进本结构，落孤立清单。
 * @param citations 同注号引用点清单，按起点下标升序稳定排列。
 */
data class FootnotePairing(
    val noteNumber: Int,
    val definition: FootnoteDefinition,
    val citations: List<FootnoteCitation>,
)

/** 拒绝态原因码：空文本 / 文本超长 / 注号超上限 / 定义重复分档，便于上层按码分流，不共用笼统失败。 */
enum class FootnoteRejectReason {

    /** 空串 / 纯空白输入，无可解析对象。 */
    EMPTY_TEXT,

    /** 码元数超过 [FootnoteBudget.MAX_TEXT_LENGTH]，拒绝解析，交上层分段。 */
    TEXT_TOO_LONG,

    /** 识别出的注号超过 [FootnoteBudget.MAX_NOTE_NUMBER]，编号口径非法。 */
    NOTE_NUMBER_TOO_LARGE,

    /** 同一注号在定义区出现两次及以上；[BubbleFootnoteState.Rejected.duplicateNumbers] 列出重复注号。 */
    DUPLICATE_DEFINITION,
}

/** 脚注解析状态机事件；封闭分支，上层按事件驱动 [BubbleFootnoteParser] 推进判定。 */
sealed class BubbleFootnoteEvent {

    /**
     * 一次解析请求：给出待解析气泡文本；引用点识别与定义配对在裁决入口内完成，事件只携带输入。
     *
     * @param text 待解析文本；空 / 纯空白 / 超长 / 注号越限 / 定义重复分别落拒绝态。
     */
    data class Parse(val text: String) : BubbleFootnoteEvent()
}

/**
 * 气泡脚注引用解析密封结论（sealed 三分支；边界态各带非空原因与留痕信息，禁 `null` 兜底、
 * 禁静默丢弃）。
 *
 * 上层 `when(state)` 须穷尽三分支：无脚注与拒绝必须留原因；定义缺失的引用进孤立清单并计数，
 * 不允许静默丢弃；截断只裁回报集，[Paired.totalCitations] 不随截断缩水。
 */
sealed class BubbleFootnoteState {

    /**
     * 已配对：正文内存在脚注引用点，且至少一处与文末定义按注号配成。
     *
     * @param pairings 配对清单，按注号升序稳定排列；同注号多引用共用同一 [FootnotePairing]。
     * @param orphans 定义缺失的引用点清单，按起点下标升序；不静默丢弃，逐条留痕。
     * @param orphanCount 孤立引用数；恒等于 [orphans.size]。
     * @param totalCitations 真实引用点总数；未截断时等于配对引用与孤立引用条数之和，截断时大于回报集条数。
     */
    data class Paired(
        val pairings: List<FootnotePairing>,
        val orphans: List<FootnoteCitation>,
        val orphanCount: Int,
        val totalCitations: Int,
    ) : BubbleFootnoteState()

    /**
     * 无脚注：文本合法但识别不到任何脚注标记（既无引用点也无定义）。
     *
     * @param reason 无脚注原因留痕；非空。
     */
    data class NoFootnote(val reason: String) : BubbleFootnoteState()

    /**
     * 拒绝：空文本 / 文本超长 / 注号超上限 / 定义重复；不补默认结论、不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param message 拒绝说明留痕；非空，带实际长度或越限口径。
     * @param duplicateNumbers 重复注号清单（仅 [FootnoteRejectReason.DUPLICATE_DEFINITION] 携带），
     *   按注号升序去重；其余原因恒为空表。
     * @param length 输入文本实际码元数，供上层核对拒绝线。
     */
    data class Rejected(
        val reason: FootnoteRejectReason,
        val message: String,
        val duplicateNumbers: List<Int> = emptyList(),
        val length: Int,
    ) : BubbleFootnoteState()
}
