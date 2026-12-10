package io.legado.app.core.quote

/**
 * 引文摘取结果模型：承载用户选区从正文中摘出的片段、字符偏移、跨段 / 截断标记与出处信息。
 *
 * 为什么存在：摘取规则内核 [QuoteExcerptor] 只产出不可变纯数据；本文件把「摘成什么样」的
 * 结构体与封闭结果族固定下来，供接线层拿去落批注、喂分享卡或导出。本件不持有平台类型、
 * 不读时钟与全局状态，core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import。
 *
 * 〔偏移口径〕一律为字符偏移（0 起始，半开区间 [start, end)），与章节正文字符序列对齐，
 * 不按字节偏移；跨段时各分段保留自身在原正文的起止偏移，分段之间不合并、不补省略号。
 */

/**
 * 出处信息：引文回源定位用；身份字段由调用方给定，本件不补造书名 / 章名，缺身份走
 * [ExcerptResult.Rejected] 显式拒绝。
 *
 * @property bookTitle 书名；空白视为出处身份缺失，不予摘取
 * @property chapterTitle 章标题；无章标题可传空串，按章节序号回源
 * @property chapterIndex 章节序号（0 起始）；不确定时由调用方约定负值口径
 * @property locator 附加定位人话（段号 / 锚点等）；无附加定位传空串
 */
data class QuoteSourceInfo(
    val bookTitle: String,
    val chapterTitle: String,
    val chapterIndex: Int,
    val locator: String = "",
)

/**
 * 摘取出的一个分段；跨段选区保留多段，段序与原文一致，不把相邻段合并成一段。
 *
 * @property text 归一后的本段片段（首尾空白 / 包裹标点已剥离，内部空白已归一）
 * @property start 本段在原正文的起始字符偏移（含）
 * @property end 本段在原正文的结束字符偏移（不含）
 */
data class ExcerptSegment(
    val text: String,
    val start: Int,
    val end: Int,
)

/**
 * 摘取成功后的不可变引文快照；决策数据全部只读，调用方不得就地改动。
 *
 * @property segments 分段序列；单段时长度为 1，跨段时长度 > 1
 * @property plainText 分段以换行连接的归一直文本，供展示 / 去重使用
 * @property selectionStart 原始选区起点（含，未剥离前的偏移）
 * @property selectionEnd 原始选区终点（不含，未剥离前的偏移）
 * @property crossParagraph 选区是否跨过段落边界（换行 `\n` / `\r` / `\r\n`）
 * @property truncated 引文是否因超上限被截断；true 时摘出片段短于原始选区，不做静默截断
 * @property source 出处信息，随结果原样回带
 */
data class QuoteExcerpt(
    val segments: List<ExcerptSegment>,
    val plainText: String,
    val selectionStart: Int,
    val selectionEnd: Int,
    val crossParagraph: Boolean,
    val truncated: Boolean,
    val source: QuoteSourceInfo,
)

/**
 * 拒绝原因码：封闭枚举，[ExcerptResult.Rejected] 据此区分不可受理类别，禁裸字符串兜底、
 * 禁把几何非法与越界混进同一分支。
 */
enum class ReasonCode {
    /** 出处身份不全：书名等回源字段为空白，引文无法定位回原书。 */
    SOURCE_INCOMPLETE,

    /** 选区边界几何非法：起点 / 终点为负，或终点早于起点（区别于落在正文长度之外的越界）。 */
    INVALID_BOUNDS,
}

/**
 * 摘取封闭结果族：成功态 [Excerpted] 之外，超长 / 空选区 / 越界 / 不可受理各有封闭分支，
 * 禁 `null` 字段、禁抛异常、禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface ExcerptResult {

    /** 摘取成功：[excerpt] 为归一后的引文快照，截断与跨段标记见其字段。 */
    data class Excerpted(val excerpt: QuoteExcerpt) : ExcerptResult

    /**
     * 选区原始长度超过硬守卫上限，整段拒绝、不做前缀截断；[requested] 为原始选区字数，
     * [limit] 为硬守卫上限，[reason] 留痕畸形输入上下文。
     */
    data class TooLong(
        val requested: Int,
        val limit: Int,
        val reason: String,
    ) : ExcerptResult

    /** 空选区：起点等于终点，或剥离空白 / 包裹标点后片段为空，无引文可摘。 */
    object EmptySelection : ExcerptResult

    /** 越界：选区起点 / 终点落在正文长度之外；不静默裁剪到正文长度以内。 */
    data class OutOfRange(
        val start: Int,
        val end: Int,
        val textLength: Int,
    ) : ExcerptResult

    /** 不可受理：[reasonCode] 为封闭原因码，[reason] 为人话留痕，待补齐后可重试。 */
    data class Rejected(
        val reasonCode: ReasonCode,
        val reason: String,
    ) : ExcerptResult
}
