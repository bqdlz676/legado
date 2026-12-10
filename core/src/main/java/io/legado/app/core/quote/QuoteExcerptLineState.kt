package io.legado.app.core.quote

/**
 * 摘录卡行数取舍与省略落位状态机：给定已折好的逐行文本与可见行数上限，算保留行数、省略记号
 * 落位、末行内截断计数；纯规则内核（零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「一张摘录卡在可见行数预算内露哪几行、记号标在哪一行、末行被挤掉几个码元」
 * 是不依赖阅读页、不依赖持久化的纯展示口径；本件只持有不可变模型、封闭结果族与上限常量，
 * 校验与取舍的纯函数实现见 [QuoteExcerptLineFitter]。
 *
 * 〔与既有 quote 件的分工〕
 * - [QuoteExcerptor] 按字符选区摘段、按字符软上限（120）截断；本件输入已是逐行文本，按「行预算」
 *   取舍，不剥首尾标点、不归一空白、不算字符偏移。
 * - [QuoteClipCompleter] / [QuoteWindowCutter] 按词界 / 句读补全上下文窗口并记左右省略标记；
 *   本件不扩词、不居中、不按字符跨度，只在保留行序列内决定记号落位。
 * - [QuoteShareComposer] 按字符预算拼正文 / 出处 / 署名三段；本件不拼装段序、不扣出处预留。
 * - [QuoteCardLayout] 算盒模型、折行行数与分页；本件不管画布宽、行高、盒高与分页，只给行数取舍
 *   与记号 / 截断计数。
 * - QuotePin2* 三件为回归契约测试，无生产类型；本件口径不被其钉死。
 *
 * 〔语义边界 · 六类〕
 * 下列边界各走 sealed 拒绝态或确定序，禁 `null`、禁静默降级、禁默认值兜底：
 *  1. 可见行数为零（或负）→ [QuoteExcerptLineState.RejectedVisibleLinesNonPositive]；
 *  2. 逐行文本为空列表 → [QuoteExcerptLineState.RejectedEmptyLines]；
 *  3. 行数上限超界（大于 [MAX_VISIBLE_LINES]）→ [QuoteExcerptLineState.RejectedLineCapOutOfRange]；
 *  4. 末行已恰好占满、无需省略 → [QuoteExcerptLineFit.exactFit] = true 的确定序；
 *  5. 单行字符数超上限 → 末行内截断，计数见 [QuoteExcerptLineCut.Cut] 的确定序；
 *  6. 省略记号与可见行冲突（记号为空、行宽额度放不下记号、末行已占满无记号位）→
 *     [QuoteExcerptLineState.RejectedEllipsisConflict]。
 */
object QuoteExcerptLineState {

    /**
     * 可见行数硬守卫上限：输入行数上限超过此值按脏批量拒绝，不在窗内静默截行。
     *
     * 锚点（W21）：复用 [QuoteCardLayout.MAX_BODY_LINES] 的既有卡片正文行数口径
     * （`core/src/main/java/io/legado/app/core/quote/QuoteCardLayout.kt:40`）；规格切片未另载
     * 摘录卡可见行数上限，故不另立第二档行数口径，避免同包两套行数截断并存。
     */
    const val MAX_VISIBLE_LINES: Int = QuoteCardLayout.MAX_BODY_LINES

    /**
     * 单行字符上限默认值：未给行宽额度时，单行按此码元数判行内截断。
     *
     * 锚点（W21）：沿用 [QuoteExcerptor.MAX_EXCERPT_CHARS] 的既有摘录长度先例 120 字
     * （`core/src/main/java/io/legado/app/core/quote/QuoteExcerptor.kt:30`）；规格切片只给定稿
     * 字号，未单列单行字数上限，故不另立数字。
     */
    const val DEFAULT_MAX_CHARS_PER_LINE: Int = QuoteExcerptor.MAX_EXCERPT_CHARS

    /**
     * 行数取舍封闭结果：已落位 / 五类拒绝互斥，禁 `null`。
     */
    sealed interface QuoteExcerptLineOutcome {

        /** 已落位：输入口径合法，保留行序列、记号落位与截断计数已按行预算算完。 */
        data class Fitted(val fit: QuoteExcerptLineFit) : QuoteExcerptLineOutcome

        /** 拒绝态 1：逐行文本为空列表，无行可取舍。 */
        data class RejectedEmptyLines(val reason: String) : QuoteExcerptLineOutcome

        /** 拒绝态 2：可见行数上限非正（零或负），可见行口径非法。 */
        data class RejectedVisibleLinesNonPositive(
            val reason: String,
            val visibleLineCap: Int,
        ) : QuoteExcerptLineOutcome

        /** 拒绝态 3：可见行数上限超硬守卫，不在窗内静默截行。 */
        data class RejectedLineCapOutOfRange(
            val reason: String,
            val requested: Int,
            val limit: Int,
        ) : QuoteExcerptLineOutcome

        /** 拒绝态 4：单行字符上限给定且非正（零或负），行宽口径非法。 */
        data class RejectedCharCapNonPositive(
            val reason: String,
            val charCap: Int,
        ) : QuoteExcerptLineOutcome

        /** 拒绝态 5：省略记号与可见行冲突——记号为空、行宽额度放不下记号、或末行已占满无记号位。 */
        data class RejectedEllipsisConflict(val reason: String) : QuoteExcerptLineOutcome
    }
}

/**
 * 落位快照（不可变；上层渲染层逐行消费，拿不到内核可变状态）。
 *
 * @property totalLines 输入逐行文本总行数（拒绝态外原样保留）
 * @property keptLines 保留行成品序列；行内截断与记号追加后的最终文本，行序与输入一致
 * @property keptCount 保留行数；恒等于 [keptLines] 长度
 * @property omittedLineCount 被行数预算省略掉的整行数；全显时为 0
 * @property ellipsis 省略记号落位；无记号时为 [QuoteExcerptEllipsisPlacement.None]
 * @property lastLineCut 末保留行的行内截断计数；未截断为 [QuoteExcerptLineCut.None]
 * @property exactFit 恰好占满：无整行省略、无行内截断、无记号；true 时前三项均为零 / None
 */
data class QuoteExcerptLineFit(
    val totalLines: Int,
    val keptLines: List<String>,
    val keptCount: Int,
    val omittedLineCount: Int,
    val ellipsis: QuoteExcerptEllipsisPlacement,
    val lastLineCut: QuoteExcerptLineCut,
    val exactFit: Boolean,
)

/** 省略记号落位：无记号 / 追加在某保留行末位，封闭两态。 */
sealed interface QuoteExcerptEllipsisPlacement {

    /** 无省略记号：全部行可见，或无需提示省略。 */
    object None : QuoteExcerptEllipsisPlacement

    /**
     * 记号追加在第 [lineIndex]（0 起始）保留行末位；其后 [omittedLinesAfter] 整行被省略。
     */
    data class AppendedToKeptLine(
        val lineIndex: Int,
        val omittedLinesAfter: Int,
    ) : QuoteExcerptEllipsisPlacement
}

/** 末行内截断计数：未截断 / 截断后保留与挤掉的码元数，封闭两态。 */
sealed interface QuoteExcerptLineCut {

    /** 末保留行未做行内截断。 */
    object None : QuoteExcerptLineCut

    /**
     * 末保留行被行内截断。
     *
     * @property retainedChars 截断后保留的码元数（不含记号）
     * @property droppedChars 被挤掉的码元数；恒等于原行长 − [retainedChars]
     * @property ellipsisAppended 截断行末位是否已追加省略记号；true 时行数预算记号不重复追加
     */
    data class Cut(
        val retainedChars: Int,
        val droppedChars: Int,
        val ellipsisAppended: Boolean,
    ) : QuoteExcerptLineCut
}
