package io.legado.app.core.compute

/**
 * 阅读进度与翻折记忆：按「章锚 + 章内百分比 + 版式指纹」三元组记忆进度，版式变化后把
 * 同一处文字重新定位（纯规则内核，纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：续读位置的回忆、字号 / 横竖 / 行距 / 分页档变化后的落点折算、多端进度
 * 按时间戳合并、同书最近几次打开的去重留痕，都是给定纯数据后的规则判定；本件不读时钟、
 * 不读全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。持久化落库、多端同步协议、时钟取时、
 * UI 回显归接线层，本件只对已摘平的 [ProgressRecord] 列表出封闭决策。
 *
 * 〔与 W49 书签、W66 章节锚点索引的分工〕
 * - W49 [BookmarkRelocator]：服务**用户显式标记**——用户主动钉下的书签在目录重排 /
 *   残章合并 / 超长章切分后的批量重定位；书签是用户主动行为，可多条、可命名。
 * - W66 [ChapterAnchorIndex]：服务**目录检索与锚对齐**——按标题 / 前缀 / 稳定锚找章、
 *   跨版本对齐同一章，输出可检索的目录索引；它回答「这是哪一章」，不回答「读到章内何处」。
 * - 本件：服务**隐式阅读进度与跨版式重定位**——用户未做任何显式标记，内核默默记住上次
 *   读到哪；字号变大 / 横竖切换 / 行距或分页档调整之后，凭章锚把同一处文字重新钉回新
 *   分页拓扑；章锚失配时退回章内百分比并显式标记近似。三件互不持有对方状态：本件只消费
 *   W66 产出的章锚字符串，不反查目录树；不显式生成可命名书签。
 *
 * 〔口径冻结〕
 * - 章锚为 W66 口径的稳定锚字符串；空串 / 空白视为章锚缺失，直接落拒绝分支，不用序号兜底。
 * - 章内百分比为闭区间 [0f, 1f]：0f = 章首，1f = 章末；NaN / 越界值中 NaN 拒绝，
 *   越界值夹取到边界并在结果备注里写明夹取方向。
 * - 版式指纹四字段（字号 / 横竖 / 行距 / 分页档）全等才算同版式；任一不同即触发重定位。
 * - 时间戳由调用方按时钟取好传入（epoch 毫秒，非负）；内核自身不读时钟，保证纯函数确定性。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[RecallOutcome] 四态互斥，禁 `null` 兜底、
 *   禁静默取章首、禁猜默认位置；合并 / 近期留痕同样各自收口到封闭结果。
 */
object ReadingProgressMemo {

    /** 章内百分比合法闭区间下限：0f = 章首（归一化比例下界即章节起点）。 */
    const val PERCENT_MIN: Float = 0f

    /** 章内百分比合法闭区间上限：1f = 章末（归一化比例上界即章节末位）。 */
    const val PERCENT_MAX: Float = 1f

    /**
     * 同一本书近期留痕条数上限（条）。依据：续读只关心最近几次打开，三条足够覆盖来回回看
     * 路径；再多只是内存与序列化负担。阈值集中此处，分支内不散落魔法数。
     */
    const val MAX_RECENT_PER_BOOK: Int = 3

    /**
     * 同一本书参与合并的进度记录条数上限（条）。依据：脏数据灌上千条时逐条排序 / 分组会顶爆
     * 内核计算量；超限整批拒绝，由上层先清旧档再并入。阈值集中此处定义。
     */
    const val MAX_RECORDS_PER_BOOK: Int = 20

    /** 页面朝向：竖排 / 横排。依据：横竖切换会整体改变分页拓扑，属版式指纹的一档。 */
    enum class PageOrientation {
        /** 竖排（从上到下）。 */
        Vertical,

        /** 横排（从左到右）。 */
        Horizontal,
    }

    /**
     * 版式指纹：标识一次分页拓扑的版式设定；四字段全等才视为同版式。
     *
     * @param fontSize 字号（pt/sp 口径由接线层归一）；须 > 0，NaN / ≤ 0 属指纹非法
     * @param orientation 页面朝向，见 [PageOrientation]
     * @param lineSpacing 行距系数；须 ≥ 0，NaN / 负数属指纹非法
     * @param paginationTier 分页档（如紧凑 / 标准 / 宽松档的序号）；须 ≥ 0
     */
    data class LayoutFingerprint(
        val fontSize: Float,
        val orientation: PageOrientation,
        val lineSpacing: Float,
        val paginationTier: Int,
    )

    /**
     * 单条阅读进度记录（不可变纯数据；判定函数只读它，不就地改任何字段）。
     *
     * @param bookId 书籍稳定标识；空白属非法记录
     * @param chapterAnchor 章锚（W66 稳定锚字符串）；空白属章锚缺失，拒绝入库
     * @param chapterPercent 章内百分比 [0f, 1f]；越界在回忆 / 合并时夹取，NaN 拒绝
     * @param layout 记录保存时的版式指纹；字段非法属指纹缺失，拒绝入库
     * @param timestamp 保存时间戳（epoch 毫秒，非负）；同批内重复时间戳属口径冲突，拒绝
     * @param origin 来源端标识（设备名 / 端号）；多端合并时旧端位置据此留痕，可空
     */
    data class ProgressRecord(
        val bookId: String,
        val chapterAnchor: String,
        val chapterPercent: Float,
        val layout: LayoutFingerprint,
        val timestamp: Long,
        val origin: String?,
    )

    /**
     * 回忆进度封闭四态：原版式精确回忆 / 跨版式重定位 / 锚失配降级百分比 / 数据不足，
     * 互斥禁 `null`。
     */
    sealed interface RecallOutcome {

        /**
         * 原版式精确回忆：章锚在当前目录仍命中，且保存时版式指纹与当前版式全等。
         *
         * @param progress 回忆出的进度记录（百分比已按闭区间夹取）
         * @param layout 命中所依据的当前版式指纹
         */
        data class Recalled(
            val progress: ProgressRecord,
            val layout: LayoutFingerprint,
        ) : RecallOutcome

        /**
         * 跨版式重定位：章锚仍命中当前目录，但版式指纹有变化（字号 / 朝向 / 行距 / 分页档任一
         * 不同）；百分比原样带到新版式，落点近似，由上层提示「版式已变，位置按同处文字重钉」。
         *
         * @param progress 重定位后的进度记录（百分比沿用旧记录）
         * @param oldLayout 旧记录保存时的版式指纹
         * @param newLayout 当前版式指纹
         * @param reason 重定位原因（哪一档版式变了，中文短句，可回源展示）
         */
        data class Rebased(
            val progress: ProgressRecord,
            val oldLayout: LayoutFingerprint,
            val newLayout: LayoutFingerprint,
            val reason: String,
        ) : RecallOutcome

        /**
         * 章锚失配降级：章锚在当前目录锚集合里找不到（目录重排 / 来源换版 / 锚被修订），退回
         * 章内百分比定位；落点一律近似，不许伪装成精确位置。
         *
         * @param progress 降级后的进度记录（百分比沿用旧记录，章锚原样保留待回源核对）
         * @param reason 降级原因（含失配锚与可用锚口径说明）
         */
        data class Degraded(
            val progress: ProgressRecord,
            val reason: String,
        ) : RecallOutcome

        /** 数据不足 / 输入非法：历史为空、本书无记录、章锚空、指纹非法、NaN、时间戳重复等；不猜默认位置。 */
        data class InsufficientData(val reason: String) : RecallOutcome
    }

    /**
     * 多端合并封闭结果：合并成功（最新为生效进度，旧端位置保留）/ 数据不足或冲突拒绝。
     */
    sealed interface MergeOutcome {

        /**
         * 合并成功：每本书取时间戳最新一条为生效进度，其余旧端记录原样保留在 [retained]，
         * 冲突不丢。
         *
         * @param active 各书生效进度（bookId -> 最新记录）
         * @param retained 未被选为生效的旧端记录（按时间戳降序，供回显「其它端读到哪」）
         * @param duplicates 与前条全等被去重丢弃的条数
         */
        data class Merged(
            val active: Map<String, ProgressRecord>,
            val retained: List<ProgressRecord>,
            val duplicates: Int,
        ) : MergeOutcome

        /** 合并被拒：时间戳重复 / 单书超上限 / 记录字段非法等；原因见 [reason]。 */
        data class InsufficientData(val reason: String) : MergeOutcome
    }

    /**
     * 同书近期留痕封闭结果：取最近三条并去重 / 数据不足。
     */
    sealed interface RecentOutcome {

        /**
         * 近期留痕成功：[records] 按时间戳降序，条数不超过 [MAX_RECENT_PER_BOOK]。
         *
         * @param records 最近三条（去重后）
         * @param duplicates 全等重复被去重丢弃的条数
         */
        data class Recent(
            val records: List<ProgressRecord>,
            val duplicates: Int,
        ) : RecentOutcome

        /** 近期留痕被拒：书号空 / 历史为空 / 本书无记录等；原因见 [reason]。 */
        data class InsufficientData(val reason: String) : RecentOutcome
    }

    /**
     * 回忆入口：取本书时间戳最新一条，按「原版式全等 → 章锚命中重定位 → 锚失配降级百分比」
     * 顺序出封闭结果。
     *
     * 校验顺序：书号闸 → 当前版式闸 → 历史空闸 → 本书记录闸 → 逐条字段校验 → 时间戳重复闸
     * → 取最新 → 锚命中判定 → 版式比对。本函数纯：不读时钟、不抛运行时异常、不就地改动
     * 入参列表；同输入两次调用结果一致。
     *
     * @param history 全部进度记录（多端混排，顺序不限）
     * @param bookId 要回忆的书籍稳定标识
     * @param currentLayout 当前版式指纹；字段非法落 [RecallOutcome.InsufficientData]
     * @param availableAnchors 当前目录可用章锚集合（W66 产出）；空集合时任何锚都判失配
     */
    fun recall(
        history: List<ProgressRecord>,
        bookId: String,
        currentLayout: LayoutFingerprint,
        availableAnchors: Set<String>,
    ): RecallOutcome {
        val book = bookId.trim()
        if (book.isEmpty()) {
            return RecallOutcome.InsufficientData("书号为空，无法回忆阅读进度")
        }
        if (!isLayoutValid(currentLayout)) {
            return RecallOutcome.InsufficientData("当前版式指纹缺失或非法（字号 / 行距 / 分页档越界）")
        }
        if (history.isEmpty()) {
            return RecallOutcome.InsufficientData("进度历史为空，无记录可回忆")
        }

        val mineRaw = history.filter { it.bookId.trim() == book }
        if (mineRaw.isEmpty()) {
            return RecallOutcome.InsufficientData("本书「$book」无任何进度记录")
        }

        mineRaw.forEachIndexed { index, record ->
            validateRecord(record)?.let { reason ->
                return RecallOutcome.InsufficientData("第 $index 条记录非法：$reason")
            }
        }

        // 全等重复（重传 / 重复打开留痕）先去重，不按时间戳冲突拒绝；保留首次出现位置。
        val mine = dedup(mineRaw)

        val duplicateTimestamps = mine.groupBy { it.timestamp }.filterValues { it.size > 1 }
        if (duplicateTimestamps.isNotEmpty()) {
            return RecallOutcome.InsufficientData(
                "本书存在重复时间戳 ${duplicateTimestamps.keys.joinToString("、")}，新旧口径无法排序，拒绝回忆",
            )
        }

        val latest = mine.maxByOrNull { it.timestamp }!!
        val percent = clampPercent(latest.chapterPercent)
        val normalized = latest.copy(chapterPercent = percent)

        if (latest.chapterAnchor.trim() !in availableAnchors) {
            return RecallOutcome.Degraded(
                progress = normalized,
                reason = "章锚「${latest.chapterAnchor}」在当前目录锚集合中失配，降级按章内百分比 $percent 定位（近似落点）",
            )
        }

        return if (latest.layout == currentLayout) {
            RecallOutcome.Recalled(progress = normalized, layout = currentLayout)
        } else {
            RecallOutcome.Rebased(
                progress = normalized,
                oldLayout = latest.layout,
                newLayout = currentLayout,
                reason = layoutDiffReason(latest.layout, currentLayout),
            )
        }
    }

    /**
     * 多端合并入口：既有记录并入新到记录，按书分组取时间戳最新为生效进度，旧端位置原样
     * 保留；全等重复去重，时间戳重复 / 单书超上限整批拒绝。
     *
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     *
     * @param existing 既有进度记录（可空表表示首建）
     * @param incoming 本次新到的进度记录（多端混排）
     */
    fun merge(
        existing: List<ProgressRecord>,
        incoming: List<ProgressRecord>,
    ): MergeOutcome {
        val combined = existing + incoming
        if (combined.isEmpty()) {
            return MergeOutcome.InsufficientData("待合并记录为空，无进度可并入")
        }

        combined.forEachIndexed { index, record ->
            validateRecord(record)?.let { reason ->
                return MergeOutcome.InsufficientData("第 $index 条记录非法：$reason")
            }
        }

        // 全等重复（重传 / 重复打开留痕）先去重，不按时间戳冲突拒绝；保留首次出现位置。
        val deduped = dedup(combined)
        val duplicates = combined.size - deduped.size

        val duplicateTimestamps = deduped.groupBy { it.timestamp }.filterValues { it.size > 1 }
        if (duplicateTimestamps.isNotEmpty()) {
            return MergeOutcome.InsufficientData(
                "存在重复时间戳 ${duplicateTimestamps.keys.joinToString("、")}，多端新旧无法排序，冲突不并入",
            )
        }

        val byBook = deduped.groupBy { it.bookId.trim() }
        byBook.forEach { (book, records) ->
            if (records.size > MAX_RECORDS_PER_BOOK) {
                return MergeOutcome.InsufficientData(
                    "书「$book」进度 ${records.size} 条超上限 $MAX_RECORDS_PER_BOOK，须先清旧档再并入",
                )
            }
        }

        val active = mutableMapOf<String, ProgressRecord>()
        val retained = mutableListOf<ProgressRecord>()
        byBook.forEach { (book, records) ->
            val ordered = records.sortedByDescending { it.timestamp }
            active[book] = ordered.first()
            retained.addAll(ordered.drop(1))
        }

        return MergeOutcome.Merged(
            active = active,
            retained = retained.sortedByDescending { it.timestamp },
            duplicates = duplicates,
        )
    }

    /**
     * 同书近期留痕：取本书时间戳最近的 [MAX_RECENT_PER_BOOK] 条，全等重复去重；更早记录
     * 不进留痕表（上限即近期窗口口径，不另报截断）。
     *
     * @param history 全部进度记录
     * @param bookId 目标书籍稳定标识
     */
    fun recent(history: List<ProgressRecord>, bookId: String): RecentOutcome {
        val book = bookId.trim()
        if (book.isEmpty()) {
            return RecentOutcome.InsufficientData("书号为空，无法取近期留痕")
        }
        if (history.isEmpty()) {
            return RecentOutcome.InsufficientData("进度历史为空，无近期留痕可取")
        }

        val mine = history.filter { it.bookId.trim() == book }
        if (mine.isEmpty()) {
            return RecentOutcome.InsufficientData("本书「$book」无任何进度记录")
        }

        val deduped = dedup(mine)
        val duplicates = mine.size - deduped.size

        val ordered = deduped.sortedByDescending { it.timestamp }
        return RecentOutcome.Recent(
            records = ordered.take(MAX_RECENT_PER_BOOK),
            duplicates = duplicates,
        )
    }

    /** 全等去重：书号 / 锚 / 百分比 / 版式 / 时间戳 / 端六字段全同视为同一条，保留首次出现位置。 */
    private fun dedup(records: List<ProgressRecord>): List<ProgressRecord> {
        val out = mutableListOf<ProgressRecord>()
        val seen = HashSet<ProgressRecord>()
        for (record in records) {
            if (seen.add(record)) {
                out.add(record)
            }
        }
        return out
    }

    /**
     * 单条记录字段校验：合法返回 `null`，非法返回中文原因短句。
     *
     * 校验顺序：书号 → 章锚 → 百分比 NaN → 时间戳非负 → 版式指纹。百分比越界不在此拒绝，
     * 由回忆 / 合并出口夹取；NaN 无可夹取方向，直接拒绝。
     */
    private fun validateRecord(record: ProgressRecord): String? {
        if (record.bookId.trim().isEmpty()) {
            return "书号为空"
        }
        if (record.chapterAnchor.trim().isEmpty()) {
            return "章锚为空，缺章节身份线索"
        }
        if (record.chapterPercent.isNaN()) {
            return "章内百分比为 NaN，无可夹取方向"
        }
        if (record.timestamp < 0) {
            return "时间戳 ${record.timestamp} 为负，epoch 毫秒口径非法"
        }
        if (!isLayoutValid(record.layout)) {
            return "版式指纹缺失或非法（字号 / 行距 / 分页档越界）"
        }
        return null
    }

    /** 版式指纹合法性：字号 > 0、行距 ≥ 0、分页档 ≥ 0，三者均非 NaN。 */
    private fun isLayoutValid(layout: LayoutFingerprint): Boolean {
        if (layout.fontSize.isNaN() || layout.fontSize <= 0f) return false
        if (layout.lineSpacing.isNaN() || layout.lineSpacing < 0f) return false
        if (layout.paginationTier < 0) return false
        return true
    }

    /** 百分比夹取到闭区间 [PERCENT_MIN, PERCENT_MAX]；NaN 不进本函数（上游已拒绝）。 */
    private fun clampPercent(percent: Float): Float =
        percent.coerceIn(PERCENT_MIN, PERCENT_MAX)

    /** 版式差异原因：逐档比对，列出哪几档变了；全同不应调用本函数。 */
    private fun layoutDiffReason(old: LayoutFingerprint, new: LayoutFingerprint): String {
        val changes = mutableListOf<String>()
        if (old.fontSize != new.fontSize) {
            changes += "字号 ${old.fontSize} → ${new.fontSize}"
        }
        if (old.orientation != new.orientation) {
            changes += "朝向 ${old.orientation} → ${new.orientation}"
        }
        if (old.lineSpacing != new.lineSpacing) {
            changes += "行距 ${old.lineSpacing} → ${new.lineSpacing}"
        }
        if (old.paginationTier != new.paginationTier) {
            changes += "分页档 ${old.paginationTier} → ${new.paginationTier}"
        }
        return "版式变化（" + changes.joinToString("，") + "），按同章锚重新定位到新版式"
    }
}
