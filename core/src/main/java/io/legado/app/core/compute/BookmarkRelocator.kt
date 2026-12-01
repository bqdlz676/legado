package io.legado.app.core.compute

/**
 * 多书签在章节重排 / 切分变化后的批量重定位契约（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：书签随目录重排、残章合并、超长章切分之后，旧的「章节序号 + 页 +
 * 偏移」会整体失配；用什么锚把书签重新钉回新拓扑，是零平台依赖的规则，可在纯 JVM
 * 下单测。本件不持有 `Paint`、不读时钟、不读全局状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）；
 * 书签持久化、目录抓取、UI 回显归接线层，本件只对新旧两份纯数据出批量重定位决策。
 *
 * 〔三级回退顺序与理由〕
 * 1. **锚文本优先**：书签保存时记下的正文片段是拓扑变化后最稳的身份线索——章节
 *    被合并 / 切分后序号会变，但片段文字仍在正文里。先在旧章节内找，找不到再按目录
 *    顺序扫其余章；命中即视为精确落点，`approximate = false`。
 * 2. **旧百分比次之**：锚文本缺失（老书签没存片段、片段被修订删改）时，退回书签存
 *    下的全书百分比，按新拓扑正文字长比例折算到章内位置；百分比丢了页内偏移，落点
 *    一律 `approximate = true`，不许伪装成精确位置。
 * 3. **章节标题第三级回退**：百分比也缺失（老书签只有章节序号）时，按旧标题在新目录
 *    里找同名 / 包含关系的章；标题同名存在歧义时取目录最先出现的一章，落点记
 *    `approximate = true`，并在备注里提示可能需要人工核对。
 * 三级都落空的书签不丢：原值原样保留在 [RelocationEntry.raw]，结果记 [Unlocated]
 * 与失效原因，由上层走提示 / 人工找回分支，禁静默丢书签、禁猜默认位置。
 *
 * 〔口径冻结〕
 * - 章节序号、页序号、页内偏移均为 **0 起始**；与 [ProgressNormalizeContract] 同口径。
 * - 百分比为闭区间 [0f, 1f]；NaN / 越界值不参与折算，落对应回退分支或失效原因。
 * - 新拓扑章节标题、正文片段在本件内只做 `trim` 与子串匹配，不做繁简 / 异体归一
 *   （归一归文本规范化层，见 [TextNormalizer]）。
 */
object BookmarkRelocator {

    /**
     * 单批重定位书签数上限（条）。
     *
     * 依据：一次性重定位整本书签时，纯函数逐章扫正文是 O(书签 × 章 × 片段)；给上限
     * 是防止畸形目录把内核计算量顶爆。超限不报错失败，截断前缀并在结果里报截断数，
     * 留给上层分批重跑。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_BOOKMARKS_PER_BATCH: Int = 500

    /**
     * 锚文本片段最短长度（字符，含本阈值才算有效片段）。
     *
     * 依据：单字 / 单标点在正文里重复率极高，当锚命中噪声大于定位价值；短于该长度的
     * 片段直接跳过锚文本级回退，退到百分比 / 标题级。阈值取阅读场景可辨识短语的最低
     * 字数（两字成词）。
     */
    const val ANCHOR_MIN_LENGTH: Int = 2

    /** 百分比合法闭区间下限：0f = 开篇。依据：归一化比例下界即全书起点。 */
    const val PERCENT_MIN: Float = 0f

    /** 百分比合法闭区间上限：1f = 全书末尾。依据：归一化比例上界即末章末位。 */
    const val PERCENT_MAX: Float = 1f

    /** 旧口径无页序号时的占位标记（仅用于回源核对，不参与计算）。 */
    private const val NO_PAGE: Int = Int.MIN_VALUE

    /**
     * 待重定位书签（不可变纯数据；判定函数只读它，不就地改任何字段）。
     *
     * @param chapterIndex 旧拓扑 0 起始章节序号；脏数据为负数，失效条目回源时照原值保留
     * @param pageIndex 旧拓扑页序号（章内，0 起始）；无旧页序号时为 [NO_PAGE]
     * @param offset 旧页内字符下标（0 起始）；仅回源保留，重定位以锚文本 / 百分比为准
     * @param anchorText 书签保存时记下的正文片段；`null` / 空白 = 老书签未存片段
     * @param titleHint 旧章节标题原文；`null` / 空白 = 无标题线索
     * @param percent 旧进度存下的全书百分比 [0f, 1f]；`null` = 老书签只存章节序号
     */
    data class BookmarkRecord(
        val chapterIndex: Int,
        val pageIndex: Int,
        val offset: Int,
        val anchorText: String? = null,
        val titleHint: String? = null,
        val percent: Float? = null,
    )

    /**
     * 新拓扑目录条目（不可变纯数据；重定位只读取标题与正文，不就地改动）。
     *
     * @param title 章节标题原文（`trim` 后参与标题匹配）
     * @param body 章节正文（不含标题）；锚文本子串匹配与百分比折算都在这份正文上做
     */
    data class ChapterTarget(
        val title: String,
        val body: String,
    )

    /** 单条书签的命中口径：锚文本命中 / 百分比回退 / 标题回退 / 无法定位。 */
    enum class RelocateMode {
        /** 锚文本片段在新正文里命中（精确落点，非近似）。 */
        AnchorMatch,

        /** 锚文本不可用，按旧百分比折算到新拓扑（近似落点）。 */
        PercentFallback,

        /** 锚文本与百分比都不可用，按旧标题在新目录找同名章（近似落点）。 */
        TitleFallback,

        /** 三级回退均未命中；原值保留待人工找回，不解释为「已定位到某处」。 */
        Unlocated,
    }

    /**
     * 单条书签重定位结果：原值原样保留 + 命中口径 + 新落点 + 近似标记 + 备注。
     *
     * @param raw 原始书签记录（失效时也不丢，供上层回显「原值 + 失效原因」）
     * @param mode 命中口径，见 [RelocateMode]
     * @param chapterIndex 新拓扑章节序号；[mode] 为 [RelocateMode.Unlocated] 时为 null
     * @param pageIndex 新落点页序号；纯内核只给章内起点页 0，页级分页归接线层
     * @param offset 新落点章内字符下标；失效时为 null
     * @param approximate true = 百分比 / 标题回退的近似落点；false = 锚文本精确命中
     * @param note 口径说明或失效原因（中文短句，可直接展示给用户核对）
     */
    data class RelocationEntry(
        val raw: BookmarkRecord,
        val mode: RelocateMode,
        val chapterIndex: Int?,
        val pageIndex: Int,
        val offset: Int?,
        val approximate: Boolean,
        val note: String,
    )

    /**
     * 批量重定位三类计数：成功（锚文本精确命中）/ 近似（百分比 + 标题回退）/ 失效。
     *
     * @param success 锚文本精确命中条数
     * @param approximate 百分比或标题回退的近似落点头数
     * @param failed 三级回退均未命中、保留原值的条数
     */
    data class RelocationCounts(
        val success: Int,
        val approximate: Int,
        val failed: Int,
    ) {
        /** 本批实际处理条数（去重、截断之后）；三类之和，供回源核对不漏不重。 */
        val total: Int get() = success + approximate + failed
    }

    /**
     * 批量重定位封闭结果：全部定位 / 部分定位 / 无书签 / 数据不足 四态互斥，禁 `null`。
     */
    sealed interface RelocationOutcome {

        /**
         * 全部书签均已定位（含近似落点），无失效条目。
         *
         * @param results 逐条重定位结果，顺序与去重后的输入一致
         * @param counts 三类计数
         * @param truncated 因批量上限被截断丢弃的条数（0 = 未截断）
         * @param duplicates 与前条记录完全相同、被去重丢弃的条数
         */
        data class Relocated(
            val results: List<RelocationEntry>,
            val counts: RelocationCounts,
            val truncated: Int = 0,
            val duplicates: Int = 0,
        ) : RelocationOutcome

        /**
         * 部分书签定位成功，其余失效保留原值；上层须对失效条目走提示 / 人工找回。
         *
         * @param results 逐条结果（含失效条目，原值不丢）
         * @param counts 三类计数
         * @param reason 部分定位的总体说明（含失效条数、截断 / 去重报数）
         * @param truncated 因批量上限被截断丢弃的条数
         * @param duplicates 被去重丢弃的条数
         */
        data class PartiallyRelocated(
            val results: List<RelocationEntry>,
            val counts: RelocationCounts,
            val reason: String,
            val truncated: Int = 0,
            val duplicates: Int = 0,
        ) : RelocationOutcome

        /** 输入书签列表为空（或去重后为空）：无可定位对象，不猜默认位置。 */
        data object NoBookmarks : RelocationOutcome

        /**
         * 数据不足：新拓扑章节数为 0 / 全章正文为空，拓扑不可用；待目录补齐后可重试。
         */
        data class InsufficientData(val reason: String) : RelocationOutcome
    }

    /**
     * 批量重定位入口：逐条按「锚文本 → 百分比 → 标题」三级回退出落点，整批出封闭结果。
     *
     * 校验顺序：新拓扑完整性 → 空书签闸 → 重复书签去重 → 批量上限截断 → 逐条重定位 →
     * 三类计数汇总。本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表。
     *
     * @param bookmarks 待重定位书签列表；顺序保留，去重保序
     * @param chapters 新拓扑目录（标题 + 正文）；空列表 / 全空正文落 [InsufficientData]
     */
    fun relocate(
        bookmarks: List<BookmarkRecord>,
        chapters: List<ChapterTarget>,
    ): RelocationOutcome {
        validateChapters(chapters)?.let { return it }

        if (bookmarks.isEmpty()) {
            return RelocationOutcome.NoBookmarks
        }

        // 重复书签去重：data class 全等（章节 / 页 / 偏移 / 锚 / 标题 / 百分比全同）视为
        // 同一条；保留首次出现位置，后续重复件只计 [duplicates]，不重复占定位名额。
        val deduped = mutableListOf<BookmarkRecord>()
        val seen = HashSet<BookmarkRecord>()
        for (bookmark in bookmarks) {
            if (seen.add(bookmark)) {
                deduped.add(bookmark)
            }
        }
        val duplicates = bookmarks.size - deduped.size

        if (deduped.isEmpty()) {
            return RelocationOutcome.NoBookmarks
        }

        // 批量上限截断：超出部分不参与本批重定位，报数留给上层分批重跑；禁静默吞掉。
        val truncated: Int
        val working: List<BookmarkRecord>
        if (deduped.size > MAX_BOOKMARKS_PER_BATCH) {
            truncated = deduped.size - MAX_BOOKMARKS_PER_BATCH
            working = deduped.take(MAX_BOOKMARKS_PER_BATCH)
        } else {
            truncated = 0
            working = deduped
        }

        val totalBodyLength = chapters.sumOf { it.body.length }
        val results = working.map { relocateOne(it, chapters, totalBodyLength) }

        val success = results.count { it.mode == RelocateMode.AnchorMatch }
        val approximate = results.count {
            it.mode == RelocateMode.PercentFallback || it.mode == RelocateMode.TitleFallback
        }
        val failed = results.count { it.mode == RelocateMode.Unlocated }
        val counts = RelocationCounts(success = success, approximate = approximate, failed = failed)

        val metaNote = buildMetaNote(duplicates, truncated)
        if (failed == 0) {
            return RelocationOutcome.Relocated(
                results = results,
                counts = counts,
                truncated = truncated,
                duplicates = duplicates,
            )
        }
        return RelocationOutcome.PartiallyRelocated(
            results = results,
            counts = counts,
            reason = "共 $failed 条书签三级回退均未命中，原值保留待人工找回$metaNote",
            truncated = truncated,
            duplicates = duplicates,
        )
    }

    /** 新拓扑完整性闸：章节数为 0、全章正文为空均属拓扑缺失，返回 [InsufficientData]。 */
    private fun validateChapters(chapters: List<ChapterTarget>): RelocationOutcome.InsufficientData? {
        if (chapters.isEmpty()) {
            return RelocationOutcome.InsufficientData("新拓扑章节数为 0，无目录可重定位书签")
        }
        if (chapters.all { it.body.isEmpty() }) {
            return RelocationOutcome.InsufficientData(
                "新拓扑全部章节正文为空，锚文本与百分比折算均无落点",
            )
        }
        return null
    }

    /** 单条书签重定位：按三级回退顺序逐条试，前一级命中即返回，不再向下折算。 */
    private fun relocateOne(
        bookmark: BookmarkRecord,
        chapters: List<ChapterTarget>,
        totalBodyLength: Int,
    ): RelocationEntry {
        locateByAnchor(bookmark, chapters)?.let { return it }
        locateByPercent(bookmark, chapters, totalBodyLength)?.let { return it }
        locateByTitle(bookmark, chapters)?.let { return it }
        return unlocated(bookmark)
    }

    /** 第一级：锚文本子串命中。先在旧章节内找（减少跨章误命中），再按目录顺序扫其余章。 */
    private fun locateByAnchor(
        bookmark: BookmarkRecord,
        chapters: List<ChapterTarget>,
    ): RelocationEntry? {
        val anchor = bookmark.anchorText?.trim().orEmpty()
        if (anchor.length < ANCHOR_MIN_LENGTH) {
            return null
        }

        val oldChapter = bookmark.chapterIndex
        if (oldChapter in chapters.indices) {
            val hitAt = chapters[oldChapter].body.indexOf(anchor)
            if (hitAt >= 0) {
                return entry(
                    bookmark = bookmark,
                    mode = RelocateMode.AnchorMatch,
                    chapterIndex = oldChapter,
                    offset = hitAt,
                    approximate = false,
                    note = "锚文本「$anchor」在原第 $oldChapter 章正文首次命中",
                )
            }
        }

        chapters.forEachIndexed { index, chapter ->
            val hitAt = chapter.body.indexOf(anchor)
            if (hitAt >= 0) {
                val chapterShift = if (oldChapter in chapters.indices && oldChapter != index) {
                    "；由旧第 $oldChapter 章迁入新第 $index 章"
                } else {
                    ""
                }
                return entry(
                    bookmark = bookmark,
                    mode = RelocateMode.AnchorMatch,
                    chapterIndex = index,
                    offset = hitAt,
                    approximate = false,
                    note = "锚文本「$anchor」在新第 $index 章正文首次命中$chapterShift",
                )
            }
        }
        return null
    }

    /** 第二级：旧百分比按新拓扑正文字长比例折算；NaN / 越界 / 总长度为 0 均不可用。 */
    private fun locateByPercent(
        bookmark: BookmarkRecord,
        chapters: List<ChapterTarget>,
        totalBodyLength: Int,
    ): RelocationEntry? {
        val percent = bookmark.percent
        if (percent == null || percent.isNaN() || percent < PERCENT_MIN || percent > PERCENT_MAX) {
            return null
        }
        if (totalBodyLength <= 0) {
            return null
        }

        val globalOffset = (percent * totalBodyLength).toInt()
            .coerceIn(0, totalBodyLength - 1)
        var accumulated = 0
        chapters.forEachIndexed { index, chapter ->
            val chapterLength = chapter.body.length
            if (globalOffset < accumulated + chapterLength) {
                return entry(
                    bookmark = bookmark,
                    mode = RelocateMode.PercentFallback,
                    chapterIndex = index,
                    offset = globalOffset - accumulated,
                    approximate = true,
                    note = "锚文本不可用，按旧百分比 $percent 折算到新第 $index 章（近似落点，非精确位置）",
                )
            }
            accumulated += chapterLength
        }
        // 理论不可达：globalOffset 已 coerceIn 到 [0, totalLength-1]；兜底落末章首字符。
        val last = chapters.size - 1
        return entry(
            bookmark = bookmark,
            mode = RelocateMode.PercentFallback,
            chapterIndex = last,
            offset = 0,
            approximate = true,
            note = "锚文本不可用，按旧百分比 $percent 折算到末章（近似落点，非精确位置）",
        )
    }

    /** 第三级：旧标题在新目录找同名章；先精确相等，再子串包含；同名歧义取目录最先出现章。 */
    private fun locateByTitle(
        bookmark: BookmarkRecord,
        chapters: List<ChapterTarget>,
    ): RelocationEntry? {
        val title = bookmark.titleHint?.trim().orEmpty()
        if (title.isEmpty()) {
            return null
        }

        val exactIndex = chapters.indexOfFirst { it.title.trim() == title }
        if (exactIndex >= 0) {
            return entry(
                bookmark = bookmark,
                mode = RelocateMode.TitleFallback,
                chapterIndex = exactIndex,
                offset = 0,
                approximate = true,
                note = "百分比不可用，旧标题「$title」与新第 $exactIndex 章同名（近似落点，章首起定位）",
            )
        }

        val containsIndex = chapters.indexOfFirst { it.title.trim().contains(title) }
        if (containsIndex >= 0) {
            return entry(
                bookmark = bookmark,
                mode = RelocateMode.TitleFallback,
                chapterIndex = containsIndex,
                offset = 0,
                approximate = true,
                note = "百分比不可用，旧标题「$title」被新第 $containsIndex 章标题包含（近似落点，章首起定位，建议人工核对）",
            )
        }
        return null
    }

    /** 失效条目：原值原样保留，失效原因按「锚 / 百分比 / 标题」三级分别缺什么写清楚。 */
    private fun unlocated(bookmark: BookmarkRecord): RelocationEntry {
        val reasons = mutableListOf<String>()

        val anchor = bookmark.anchorText?.trim().orEmpty()
        if (anchor.isEmpty()) {
            reasons += "锚文本为空"
        } else if (anchor.length < ANCHOR_MIN_LENGTH) {
            reasons += "锚文本「$anchor」短于 $ANCHOR_MIN_LENGTH 字，片段噪声过大未采用"
        } else {
            reasons += "锚文本「$anchor」在新正文中未找到"
        }

        val percent = bookmark.percent
        when {
            percent == null -> reasons += "无旧百分比"
            percent.isNaN() -> reasons += "旧百分比为 NaN"
            percent < PERCENT_MIN || percent > PERCENT_MAX -> reasons += "旧百分比 $percent 越出 [$PERCENT_MIN, $PERCENT_MAX]"
            else -> reasons += "百分比折算未落到可用章节"
        }

        val title = bookmark.titleHint?.trim().orEmpty()
        if (title.isEmpty()) {
            reasons += "无旧章节标题"
        } else {
            reasons += "旧标题「$title」在新目录无同名 / 包含章"
        }

        if (bookmark.chapterIndex < 0) {
            reasons += "旧章节序号 ${bookmark.chapterIndex} 为负，属越界脏数据"
        }

        return RelocationEntry(
            raw = bookmark,
            mode = RelocateMode.Unlocated,
            chapterIndex = null,
            pageIndex = NO_PAGE,
            offset = null,
            approximate = false,
            note = "三级回退均未命中：" + reasons.joinToString("；") + "；原值已保留，待人工找回",
        )
    }

    /** 构造命中条目；页级分页归接线层，内核统一给章内起点页 0。 */
    private fun entry(
        bookmark: BookmarkRecord,
        mode: RelocateMode,
        chapterIndex: Int,
        offset: Int,
        approximate: Boolean,
        note: String,
    ): RelocationEntry = RelocationEntry(
        raw = bookmark,
        mode = mode,
        chapterIndex = chapterIndex,
        pageIndex = 0,
        offset = offset,
        approximate = approximate,
        note = note,
    )

    /** 汇总去重 / 截断报数到总体备注；两项都为 0 时不附加空括号。 */
    private fun buildMetaNote(duplicates: Int, truncated: Int): String {
        val parts = mutableListOf<String>()
        if (duplicates > 0) {
            parts += "去重丢弃 $duplicates 条重复书签"
        }
        if (truncated > 0) {
            parts += "超出批量上限截断 $truncated 条，待分批重跑"
        }
        if (parts.isEmpty()) {
            return ""
        }
        return "；" + parts.joinToString("，")
    }
}
