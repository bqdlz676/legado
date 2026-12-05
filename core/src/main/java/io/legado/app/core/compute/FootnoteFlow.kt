package io.legado.app.core.compute

/**
 * 脚注区排布与跨页续排纯 JVM 内核（零 Android / ui 依赖，只出格位与续排决策，不绘制像素）。
 *
 * 〔为什么归 core〕给定正文每处脚注标记（序号、所在行、注文行数）与每页脚注区行数上限后，
 * 「哪条注文落在哪一页脚注区、放几行、余下几行续到下一页首部、序号是否保持不变」是纯算术与
 * 边界决策；不触碰平台 `Paint` / `View`、不读皮肤字号谱系，只出每页脚注区格位序列与顺延
 * 链表，供接线层逐页消费。
 *
 * 〔分工划界〕
 *  - 与 W152 [VerticalInterlinearNote]：该件排正文内嵌的双行小字夹注（半字小注双行并排压入
 *    正文字格）；本件排页末脚注区的整行注文，二者注文形态、占位位置、续排口径均不同，禁止混用。
 *  - 与 W143 [IndentHierarchy]：该件定段落首行缩进与引文嵌套层级；本件不判段落缩进、不判
 *    引文层级，注文内行首留白归该件口径，本件只按行占位。
 *  - 与 W129 [ColumnFlowBalance]：该件做多列之间的块归属与列高拉平；本件不做分栏平衡，
 *    注文整块（或按行拆分）归入页末脚注区，不参与栏间迁移。
 *  - 与既有分页器：正文每处标记落在哪一页、锚点正文行切点由既有分页器给出；本件只消费分页器
 *    回填的 `pageIndex` / `bodyLineIndex`，不反推正文分页落点。
 *
 * 〔单位口径〕行（一行注文 = 脚注区一格位），与分页预算件同行口径，不做 px / dp / sp 换算；
 * 格位序列与注文行逐一对齐，不静默丢行、不改写注文字符。
 *
 * 〔续排口径〕
 *  - 当页脚注区放得下整条注文：整条落本页，状态 [SlotStatus.Complete]；
 *  - 放得下部分行：本页放前若干行，余下标记「续下页」，顺延到下一页脚注区首部；跨页续排
 *    保留同一序号，不重排编号；
 *  - 本页剩余容量连单条最小片段（一行）都放不下：整条顺延到下一页脚注区并登记；
 *  - 末页仍有注文顺延而无下页可落：登记为未决尾段，落 [FootnoteFlowResult.Degraded]，
 *    不静默丢弃。
 *
 * 〔边界口径〕注文为空 / 纯空白、容量 ≤ 0、标记序号重复、所在行越界、注文条数超上限、
 * 页码倒序（非单调不减）、规格上限为负，全部落 [FootnoteFlowResult.InsufficientData]。
 * 禁 `null` 兜底、禁静默降级、禁空白态。
 */
object FootnoteFlow {

    /** 每页脚注区默认可容纳注文行数：正文一页配五六条短注已足常见章回，长注走跨页续排。 */
    const val DEFAULT_CAPACITY_LINES_PER_PAGE: Int = 5

    /** 单章脚注条数默认上限：超出即规格过载，交上层拆章 / 精简注文，不在内核里静默截断。 */
    const val DEFAULT_MAX_FOOTNOTES: Int = 20

    /** 单条注文可拆分的最小片段行数：小于一行即不可再拆，整条顺延而非硬塞半行。 */
    const val MIN_FRAGMENT_LINES: Int = 1

    /**
     * 对一组正文脚注标记算每页脚注区格位与跨页续排决策。
     *
     * 校验顺序：序列空闸 → 规格闸（容量 / 条数上限 / 正文行数）→ 条数超限闸 → 逐条边界闸
     * （注文空白 / 序号重复 / 锚行越界 / 页码越界 / 页码倒序）→ 分页归组 → 逐页装注 →
     * 跨页顺延链表汇总。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认注文。
     *
     * @param marks 正文脚注标记序列；顺序即正文出现顺序；锚页由既有分页器回填。
     * @param config 脚注区容量 / 条数上限 / 正文行数规格；缺省走 [FootnoteConfig.Default]。
     * @return 四态互斥结果：全部排定 / 存在跨页续排 / 存在整条顺延或末页未决尾段 / 数据不足。
     */
    fun layout(
        marks: List<FootnoteMark>,
        config: FootnoteConfig = FootnoteConfig.Default,
    ): FootnoteFlowResult {
        // 序列空闸：连脚注标记都没有，脚注区格位无从对齐，不补默认注文。
        if (marks.isEmpty()) {
            return FootnoteFlowResult.InsufficientData(
                "脚注标记序列为空：脚注区缺少可排布标记，须上层先回传正文脚注标记后再排",
            )
        }
        // 规格闸：每页脚注区行数上限非正，一格位都容不下，属几何非法而非可回退项。
        if (config.capacityLinesPerPage <= 0) {
            return FootnoteFlowResult.InsufficientData(
                "每页脚注区容量为 ${config.capacityLinesPerPage} 行（≤ 0），几何非法；" +
                    "须上层回传正容量上限",
            )
        }
        // 规格闸：条数上限为负属口径错误；零表示一条注文都不允许排，同属规格非法。
        if (config.maxFootnoteCount <= 0) {
            return FootnoteFlowResult.InsufficientData(
                "注文条数上限为 ${config.maxFootnoteCount}（≤ 0），规格非法；" +
                    "须上层回传正条数上限",
            )
        }
        // 规格闸：正文总行数为负没有对应的行坐标空间，锚行越界校验无基准，入口即拒。
        if (config.totalBodyLines < 0) {
            return FootnoteFlowResult.InsufficientData(
                "正文总行数为 ${config.totalBodyLines}（负），口径非法；须上层回传非负行数",
            )
        }
        // 条数超限闸：注文条数超过上限，不裁尾、不静默丢条，交上层拆章或放宽上限。
        if (marks.size > config.maxFootnoteCount) {
            return FootnoteFlowResult.InsufficientData(
                "注文 ${marks.size} 条超过上限 ${config.maxFootnoteCount} 条；" +
                    "须上层拆章精简注文或放宽条数上限",
            )
        }

        // 逐条边界闸：注文空白、序号重复、锚行越界、页码越界、页码倒序逐条显式分支。
        val validation = validateMarks(marks, config)
        if (validation != null) {
            return FootnoteFlowResult.InsufficientData(validation)
        }

        return distribute(marks, config)
    }

    /**
     * 逐条校验：注文空白闸 → 序号重复闸 → 锚行越界闸 → 页码越界闸 → 页码倒序闸。
     * 返回 `null` 表示全部合法；否则返回第一条非法标记的中文原因（含序号 / 行号 / 页码，可直接展示核对）。
     */
    private fun validateMarks(
        marks: List<FootnoteMark>,
        config: FootnoteConfig,
    ): String? {
        val seenSeq = mutableSetOf<Int>()
        var previousPage = -1
        marks.forEachIndexed { index, mark ->
            // 注文空白闸：空串与全空白同属数据缺失，脚注区无可排字符。
            if (mark.noteText.isBlank()) {
                return "第 $index 条标记（序号 ${mark.seqNo}）注文为空或纯空白；" +
                    "须上层补有效注文后再排"
            }
            // 序号重复闸：同一序号两条注文会让读者回链指向歧义，入口即拒。
            if (!seenSeq.add(mark.seqNo)) {
                return "标记序号 ${mark.seqNo} 重复：第 $index 条与先前条目同号；" +
                    "须上层消歧后重排序号"
            }
            // 锚行越界闸：所在行落在正文行坐标空间之外，回链落点不存在。
            if (mark.bodyLineIndex < 0 || mark.bodyLineIndex >= config.totalBodyLines) {
                return "标记序号 ${mark.seqNo} 所在行 ${mark.bodyLineIndex} 越界" +
                    "（正文共 ${config.totalBodyLines} 行）；须上层回填有效锚行"
            }
            // 页码越界闸：锚页为负没有对应物理页，同属坐标非法。
            if (mark.pageIndex < 0) {
                return "标记序号 ${mark.seqNo} 锚页 ${mark.pageIndex} 为负（越界）；" +
                    "须上层回填有效页码"
            }
            // 页码倒序闸：标记须按正文页序单调不减；回退页序会让脚注区装配顺序错乱。
            if (mark.pageIndex < previousPage) {
                return "标记序号 ${mark.seqNo} 锚页 ${mark.pageIndex} 倒序于前页 " +
                    "$previousPage；须上层按正文页序重排标记序列"
            }
            previousPage = mark.pageIndex
        }
        return null
    }

    /**
     * 分页归组装注：先按锚页升序归组，逐页先装上页顺延来的注文（页脚注区首部），再装本页锚定
     * 标记；装不下按行拆分顺延，最小片段不足则整条顺延。末页仍有未决尾段登记进顺延链表。
     */
    private fun distribute(
        marks: List<FootnoteMark>,
        config: FootnoteConfig,
    ): FootnoteFlowResult {
        val groups = marks.groupBy { it.pageIndex }.toSortedMap()
        val pageIndexList = groups.keys.toList()
        val capacity = config.capacityLinesPerPage

        val pages = mutableListOf<FootnotePageLayout>()
        val carried = mutableListOf<CarriedEntry>()
        // 跨页顺延待办：上页未排完的注文，下一页首部先装；保留同一序号与锚行归属。
        var pending: MutableList<PendingNote> = mutableListOf()
        var splitContinued = false
        var wholeDeferred = false

        groups.forEach { (pageIndex, anchored) ->
            val nextPage = pageIndexList.getOrNull(pageIndexList.indexOf(pageIndex) + 1)
            val slots = mutableListOf<FootnoteSlot>()
            var used = 0

            // 第一步：装上页顺延来的注文，落在本页脚注区首部。
            val carryIterator = pending.iterator()
            while (carryIterator.hasNext()) {
                val note = carryIterator.next()
                val room = capacity - used
                when {
                    // 剩余行数放得下：续排段接全，状态记续排落位。
                    note.remaining.size <= room -> {
                        slots += slotContinued(note, note.remaining, note.previousPage)
                        used += note.remaining.size
                        carryIterator.remove()
                    }
                    // 放得下最小片段：本页放前若干行，余下续到下一页首部，序号不变。
                    room >= MIN_FRAGMENT_LINES -> {
                        val fit = note.remaining.take(room)
                        val rest = note.remaining.drop(room)
                        slots += slotContinued(
                            note = note,
                            lines = fit,
                            previousPage = note.previousPage,
                            nextPartPage = nextPage,
                        )
                        note.remaining = rest
                        used = capacity
                        splitContinued = true
                        carried += CarriedEntry(
                            seqNo = note.seqNo,
                            anchorPage = note.anchorPage,
                            destinationPage = nextPage,
                            remainingLineCount = rest.size,
                            kind = DeferralKind.SplitRemainder,
                            reason = "序号 ${note.seqNo} 续排余 ${rest.size} 行顺延到下一页首部",
                        )
                    }
                    // 连一行最小片段都放不下：整条留在待办，顺到再下一页；后续待办同口径不再试。
                    else -> break
                }
            }

            // 第二步：装本页锚定标记，按标记原序逐条入位。
            anchored.forEach { mark ->
                val lines = noteLines(mark.noteText)
                val room = capacity - used
                when {
                    // 整条放得下：整条落本页脚注区。
                    used + lines.size <= capacity -> {
                        slots += FootnoteSlot(
                            seqNo = mark.seqNo,
                            anchorLineIndex = mark.bodyLineIndex,
                            lines = lines,
                            status = SlotStatus.Complete,
                            previousPartPage = null,
                            nextPartPage = null,
                        )
                        used += lines.size
                    }
                    // 放得下部分行：首段落本页，余下拆分续下页；跨页续排保留同一序号。
                    room >= MIN_FRAGMENT_LINES -> {
                        val fit = lines.take(room)
                        val rest = lines.drop(room)
                        slots += FootnoteSlot(
                            seqNo = mark.seqNo,
                            anchorLineIndex = mark.bodyLineIndex,
                            lines = fit,
                            status = SlotStatus.SplitFirst,
                            previousPartPage = null,
                            nextPartPage = nextPage,
                        )
                        pending += PendingNote(
                            seqNo = mark.seqNo,
                            anchorPage = mark.pageIndex,
                            anchorLine = mark.bodyLineIndex,
                            remaining = rest,
                            previousPage = mark.pageIndex,
                        )
                        splitContinued = true
                        carried += CarriedEntry(
                            seqNo = mark.seqNo,
                            anchorPage = mark.pageIndex,
                            destinationPage = nextPage,
                            remainingLineCount = rest.size,
                            kind = DeferralKind.SplitRemainder,
                            reason = "序号 ${mark.seqNo} 首段落本页，余 ${rest.size} 行续下页首部",
                        )
                    }
                    // 最小片段不足：整条顺延到下一页并登记，不在本页硬塞半行。
                    else -> {
                        pending += PendingNote(
                            seqNo = mark.seqNo,
                            anchorPage = mark.pageIndex,
                            anchorLine = mark.bodyLineIndex,
                            remaining = lines,
                            previousPage = mark.pageIndex,
                        )
                        wholeDeferred = true
                        carried += CarriedEntry(
                            seqNo = mark.seqNo,
                            anchorPage = mark.pageIndex,
                            destinationPage = nextPage,
                            remainingLineCount = lines.size,
                            kind = DeferralKind.WholeDeferred,
                            reason = "序号 ${mark.seqNo} 本页脚注区已满，整条 ${lines.size} 行顺延下一页",
                        )
                    }
                }
            }

            pages += FootnotePageLayout(
                pageIndex = pageIndex,
                capacityLines = capacity,
                usedLines = used,
                slots = slots,
                pendingCarriedCount = pending.size,
            )
        }

        // 末页收口：仍有顺延待办即无下页可落，登记为未决尾段，交上层扩页 / 精简注文。
        pending.forEach { note ->
            carried += CarriedEntry(
                seqNo = note.seqNo,
                anchorPage = note.anchorPage,
                destinationPage = null,
                remainingLineCount = note.remaining.size,
                kind = DeferralKind.UnresolvedTail,
                reason = "序号 ${note.seqNo} 末页仍余 ${note.remaining.size} 行，无下页可续；" +
                    "须上层扩页或精简注文",
            )
        }

        return when {
            pending.isNotEmpty() || wholeDeferred -> FootnoteFlowResult.Degraded(
                pages = pages,
                carried = carried,
                reason = when {
                    pending.isNotEmpty() ->
                        "末页仍有 ${pending.size} 条注文顺延未决；整条顺延 " +
                            "${carried.count { it.kind == DeferralKind.WholeDeferred }} 条，" +
                            "未决尾段 ${pending.size} 条"
                    else ->
                        "存在整条顺延注文 ${carried.count { it.kind == DeferralKind.WholeDeferred }} 条；" +
                            "已全部落入后续页脚注区"
                },
            )
            splitContinued -> FootnoteFlowResult.Continued(
                pages = pages,
                carried = carried,
                reason = "存在跨页拆分续排 ${carried.count { it.kind == DeferralKind.SplitRemainder }} 条；" +
                    "续排段保留原序号，落下一页脚注区首部",
            )
            else -> FootnoteFlowResult.Laid(pages = pages, carried = carried)
        }
    }

    /** 续排段格位：序号 / 锚行归属沿用原注文，标注来源页与是否仍续下页。 */
    private fun slotContinued(
        note: PendingNote,
        lines: List<String>,
        previousPage: Int,
        nextPartPage: Int? = null,
    ): FootnoteSlot = FootnoteSlot(
        seqNo = note.seqNo,
        anchorLineIndex = note.anchorLine,
        lines = lines,
        status = SlotStatus.Continued,
        previousPartPage = previousPage,
        nextPartPage = nextPartPage,
    )

    /** 注文拆行：按换行符逐行切开；注文空白已在入口闸拦截，此处行序列非空。 */
    private fun noteLines(text: String): List<String> = text.split("\n")

    /** 跨页顺延待办内部中转：保留原注文剩余行与锚行归属，续排时序号不重排。 */
    private data class PendingNote(
        val seqNo: Int,
        val anchorPage: Int,
        val anchorLine: Int,
        var remaining: List<String>,
        val previousPage: Int,
    )
}

/**
 * 正文脚注标记（不可变纯数据；判定函数只读它）。
 *
 * @param seqNo 标记序号，跨页续排保持不变；重复序号入口闸拒绝。
 * @param pageIndex 锚定页码，既有分页器回填，须单调不减；负 / 倒序入口闸拒绝。
 * @param bodyLineIndex 锚定所在正文行（0 起）；越界入口闸拒绝。
 * @param noteText 注文原文，按换行符拆行；空 / 纯空白入口闸拒绝，字符不改写。
 */
data class FootnoteMark(
    val seqNo: Int,
    val pageIndex: Int,
    val bodyLineIndex: Int,
    val noteText: String,
)

/**
 * 脚注区排布规格（不可变纯数据；判定函数只读它）。
 *
 * @param capacityLinesPerPage 每页脚注区可容注文行数上限；非正数属几何非法。
 * @param maxFootnoteCount 单章注文条数上限；非正数属规格非法，超出落 `InsufficientData`。
 * @param totalBodyLines 正文总行数（锚行越界校验基准）；负值属口径错误。
 */
data class FootnoteConfig(
    val capacityLinesPerPage: Int,
    val maxFootnoteCount: Int,
    val totalBodyLines: Int,
) {
    companion object {
        /** 基线规格：每页五行、二十条上限、正文一百行（测试 / 样例基线；真实行数由上层注入）。 */
        val Default: FootnoteConfig = FootnoteConfig(
            capacityLinesPerPage = FootnoteFlow.DEFAULT_CAPACITY_LINES_PER_PAGE,
            maxFootnoteCount = FootnoteFlow.DEFAULT_MAX_FOOTNOTES,
            totalBodyLines = 100,
        )
    }
}

/** 格位续排状态：整条落本页 / 首段落本页余续下页 / 续排自上页。 */
enum class SlotStatus {
    /** 整条注文在本页脚注区排定，无跨页段落。 */
    Complete,

    /** 注文首段在本页，余下行数续下页首部；序号保留不变。 */
    SplitFirst,

    /** 本页续排自上页的注文段；可能再接续下页（见 [FootnoteSlot.nextPartPage]）。 */
    Continued,
}

/** 顺延链表条目种类：按行拆分的余段 / 整条顺延 / 末页未决尾段。 */
enum class DeferralKind {
    /** 注文按行拆分后留在本页之后的余段，顺延到下一页首部。 */
    SplitRemainder,

    /** 本页容量连最小片段都放不下，整条注文顺延到下一页并登记。 */
    WholeDeferred,

    /** 末页仍有顺延注文而无下页可落；交上层扩页或精简注文，不静默丢弃。 */
    UnresolvedTail,
}

/**
 * 单页脚注区格位决策（不可变纯数据；页下标与锚页一致）。
 *
 * @param pendingCarriedCount 页末仍顺延未排的注文条数；末页非零时即未决尾段。
 */
data class FootnotePageLayout(
    val pageIndex: Int,
    val capacityLines: Int,
    val usedLines: Int,
    val slots: List<FootnoteSlot>,
    val pendingCarriedCount: Int,
)

/**
 * 单条注文在某页脚注区的格位（不可变纯数据）。
 *
 * @param previousPartPage 续排段来源页；首段与整条为 `null`。
 * @param nextPartPage 本段后续段落所在页；末段与整条为 `null`。
 */
data class FootnoteSlot(
    val seqNo: Int,
    val anchorLineIndex: Int,
    val lines: List<String>,
    val status: SlotStatus,
    val previousPartPage: Int?,
    val nextPartPage: Int?,
)

/**
 * 跨页顺延链表条目（不可变纯数据；与格位序列同序对齐）。
 *
 * @param destinationPage 顺延去向页；末页无下页可落记 `null`。
 * @param remainingLineCount 顺延剩余行数。
 * @param kind 顺延种类（拆余段 / 整条顺延 / 未决尾段）。
 * @param reason 顺延成因与处置要求（中文短句，含序号与行数，可直接展示核对）。
 */
data class CarriedEntry(
    val seqNo: Int,
    val anchorPage: Int,
    val destinationPage: Int?,
    val remainingLineCount: Int,
    val kind: DeferralKind,
    val reason: String,
)

/**
 * 脚注续排封闭结果：全部排定 / 存在跨页续排 / 存在顺延或未决尾段 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：注文小字字号、墨色、分隔线与回链描边由后置皮肤 / 接线层按决策类型取值。
 */
sealed class FootnoteFlowResult {

    /** 逐页脚注区格位序列（页序升序）；数据不足态为空表。 */
    abstract val pages: List<FootnotePageLayout>

    /** 跨页 / 顺延链表；数据不足态为空表。 */
    abstract val carried: List<CarriedEntry>

    /**
     * 全部排定：所有注文整条落入锚页脚注区，无拆分续排、无整条顺延。
     *
     * @param pages 逐页脚注区格位序列（页序升序）。
     * @param carried 顺延链表；本态恒为空表。
     */
    data class Laid(
        override val pages: List<FootnotePageLayout>,
        override val carried: List<CarriedEntry>,
    ) : FootnoteFlowResult()

    /**
     * 存在跨页续排：注文按行拆分，余段顺延到下一页脚注区首部；续排段保留原序号。
     *
     * @param pages 逐页脚注区格位序列。
     * @param carried 跨页顺延链表（拆余段条目）。
     * @param reason 续排条数与口径（中文短句，可直接展示核对）。
     */
    data class Continued(
        override val pages: List<FootnotePageLayout>,
        override val carried: List<CarriedEntry>,
        val reason: String,
    ) : FootnoteFlowResult()

    /**
     * 存在顺延 / 未决尾段：容量不足最小片段致整条顺延，或末页仍有注文无下页可落；
     * 上层应扩页 / 精简注文后再排，不得把未决尾段静默丢弃。
     *
     * @param pages 逐页脚注区格位序列（已落位部分如实记录）。
     * @param reason 顺延 / 未决成因与条数（中文短句，含数值，可直接展示核对）。
     */
    data class Degraded(
        override val pages: List<FootnotePageLayout>,
        override val carried: List<CarriedEntry> = emptyList(),
        val reason: String,
    ) : FootnoteFlowResult()

    /**
     * 数据不足 / 规格非法：空序列、容量非正、条数上限非正、正文行数为负、条数超限、
     * 注文空白、序号重复、锚行越界、页码越界或倒序；上层须先补数据 / 修规格再排，
     * 不得猜默认值兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : FootnoteFlowResult() {
        override val pages: List<FootnotePageLayout> get() = emptyList()
        override val carried: List<CarriedEntry> get() = emptyList()
    }
}
