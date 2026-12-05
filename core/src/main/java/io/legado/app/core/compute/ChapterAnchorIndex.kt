package io.legado.app.core.compute

/**
 * 跨书章节锚点索引与跳转解析纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：把「章节标题 → 卷次 → 序号 → 稳定锚」建成可检索索引，支持按标题精确 /
 * 前缀模糊查、按锚反查位置、同书不同来源版本标题差异下的锚对齐，以及新目录增量并入既有
 * 索引（不重建全量）；这些都是给定记录表后的纯规则判定，不读时钟、不读全局状态、不持有
 * 视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。目录抓取、标题正则识别、书源切换归
 * 接线层，本件只消费已摘平的 [ChapterRecord] 列表。
 *
 * 〔与 W46 目录树的职责边界〕
 * - W46 [CatalogTreeContract]：吃扁平行表，输出层级树快照 / 可见行序列 / 折叠分页窗口，
 *   服务「层级展示」——缩进、折叠、祖先链保留、树控件渲染由它的快照支撑。
 * - 本件：服务「检索索引与锚对齐」——按标题找章、按稳定锚反查卷次序号位置、跨版本对齐
 *   同一章，不组织父子层级、不做折叠与分页。两份结构可由接线层各自挂载，互不持有对方
 *   状态；锚键空间（`a` 前缀）与树节点 id 前缀（`r` / `v`）显式分开，避免两套 id 混淆。
 *
 * 〔口径冻结〕
 * - 锚由内核按「卷次 + 序号」位置确定性生成，标题文字改动不动锚；跨版本对齐先按锚匹配，
 *   锚缺失再按（卷次, 序号）位置兜底匹配。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[ChapterAnchorResult.Indexed] /
 *   [ChapterAnchorResult.PartiallyIndexed] / [ChapterAnchorResult.Ambiguous] /
 *   [ChapterAnchorResult.InsufficientData]，四态互斥，禁 `null` 兜底、禁静默丢章、
 *   禁猜默认归属。
 */
object ChapterAnchorIndex {

    /**
     * 同名章允许并存的条数上限；超出落 [ChapterAnchorResult.Ambiguous]，由上层按卷次 /
     * 序号消歧后再跳转。
     *
     * 依据：一部典籍同标题章通常为回目重出（如「诗话」「楔子」），少量重名可由上下文区分；
     * 超过 3 条说明标题口径失真，索引层不替上层任选一条。阈值集中此处，分支内不散落魔法数。
     */
    const val MAX_SAME_TITLE: Int = 3

    /** 锚前缀：与目录树节点 id 前缀 `r`（真实行）/ `v`（补虚节点）区分，避免两套 id 空间混淆。 */
    private const val ANCHOR_PREFIX: String = "a"

    /** 未标卷记录归入的占位卷键；不写入展示标题，仅参与锚键与位置兜底匹配。 */
    private const val DEFAULT_VOLUME: String = "_"

    /**
     * 单章输入记录（不可变纯数据；构建函数只读它，不就地改任何字段）。
     *
     * @param title 章节标题原文；trim 后为空串视为缺标题残章
     * @param volume 卷次名（如「卷一」「中篇」）；`null` = 未标卷
     * @param sequence 章序号（目录内 0 起始，须非负且严格单调递增、不重复）
     */
    data class ChapterRecord(
        val title: String,
        val volume: String?,
        val sequence: Int,
    )

    /**
     * 一次目录版本（同一来源 / 同一抓取快照）。
     *
     * @param revision 版本标识（来源名或快照号）；并入索引后作为 revisions 键留痕，供
     *   跨版本标题差异回源核对
     * @param records 该版本章节记录列表，顺序即目录顺序
     */
    data class CatalogRevision(
        val revision: String,
        val records: List<ChapterRecord>,
    )

    /**
     * 索引条目（不可变快照；锚为跨版本稳定身份键）。
     *
     * @param anchor 稳定锚：`a<卷次键>-<序号>`，标题改动 / 换来源不改变锚
     * @param title 当前生效标题（最新并入版本的标题）
     * @param volume 卷次名；`null` = 未标卷
     * @param sequence 章序号（0 起始，目录内严格递增）
     * @param revisions 各版本下该章标题留痕：版本标识 -> 该版本标题；跨版本标题差异对齐
     *   据此回源，查询时任一版本标题均可命中同一条目
     */
    data class AnchorEntry(
        val anchor: String,
        val title: String,
        val volume: String?,
        val sequence: Int,
        val revisions: Map<String, String>,
    )

    /**
     * 未能并入 / 未能对齐的章留痕项。
     *
     * @param revision 来源版本标识
     * @param sequence 该版本内章序号
     * @param reason 未能并入原因（中文短句，可回源展示）
     */
    data class MissingEntry(
        val revision: String,
        val sequence: Int,
        val reason: String,
    )

    /**
     * 索引封闭四态：建成 / 部分建成 / 歧义 / 数据不足，互斥禁 `null`。
     */
    sealed interface ChapterAnchorResult {

        /**
         * 全部条目建成且无未决项；[entries] 顺序即目录顺序，[revisions] 为已并入版本
         * 标识表（按并入先后去重）。
         */
        data class Indexed(
            val entries: List<AnchorEntry>,
            val revisions: List<String>,
        ) : ChapterAnchorResult

        /**
         * 部分建成：可索引条目已入 [entries]，未能对齐 / 冲突 / 缺标题的章列入 [missing]；
         * [reason] 说明缺口性质，调用方不得把本态解释为全量建成。
         */
        data class PartiallyIndexed(
            val entries: List<AnchorEntry>,
            val missing: List<MissingEntry>,
            val reason: String,
        ) : ChapterAnchorResult

        /**
         * 歧义：同名章超阈值，或精确标题命中多条；[candidates] 并列全部候选，须上层按
         * 卷次 / 序号消歧后再跳转，禁止任选一条直接定位。
         */
        data class Ambiguous(val candidates: List<AnchorEntry>) : ChapterAnchorResult

        /**
         * 数据不足 / 输入非法：空目录、标题全空、锚重复、卷次倒序、序号非单调、既有基底
         * 不可并入等；本态不猜默认索引、不静默兜底。
         */
        data class InsufficientData(val reason: String) : ChapterAnchorResult
    }

    /**
     * 一次性建成单版本索引：校验 → 生成锚 → 同名阈值判定 → 四态收口。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次调用结果一致。
     *
     * @param revision 待建索引的目录版本；空记录表落 [ChapterAnchorResult.InsufficientData]
     */
    fun index(revision: CatalogRevision): ChapterAnchorResult {
        val inspection = inspect(revision.records, revision.revision)
        val fatal = inspection.fatal
        if (fatal != null) return fatal

        val entries = buildEntries(revision.revision, inspection.clean)
        val ambiguous = detectAmbiguity(entries)
        if (ambiguous != null) return ambiguous

        return if (inspection.missing.isNotEmpty()) {
            ChapterAnchorResult.PartiallyIndexed(
                entries = entries,
                missing = inspection.missing,
                reason = "本版本存在 ${inspection.missing.size} 条缺标题 / 未能校验章节，其余条目已入索引",
            )
        } else {
            ChapterAnchorResult.Indexed(entries = entries, revisions = listOf(revision.revision))
        }
    }

    /**
     * 增量并入：把新版本目录折进既有索引，既有条目的锚与留痕标题保留，不重建全量索引。
     *
     * 并入规则：先按锚匹配，锚缺失再按（卷次, 序号）位置兜底；锚一致且卷次 / 序号不冲突
     * 即对齐为同一条目，两个版本的标题都记入 `revisions`；同锚但卷次或序号不一致判合并
     * 冲突，冲突章列入 [ChapterAnchorResult.PartiallyIndexed.missing]，不覆盖既有条目。
     *
     * @param existing 既有索引；`null` 表示首建，等同 [index]；仅接受 Indexed / PartiallyIndexed
     *   作为并入基底，歧义 / 数据不足态拒绝并入并返回原因
     * @param incoming 待并入的目录版本
     */
    fun merge(
        existing: ChapterAnchorResult?,
        incoming: CatalogRevision,
    ): ChapterAnchorResult {
        if (existing == null) return index(incoming)

        val baseEntries: List<AnchorEntry>
        val baseMissing: List<MissingEntry>
        val baseRevisions: List<String>
        when (existing) {
            is ChapterAnchorResult.Indexed -> {
                baseEntries = existing.entries
                baseMissing = emptyList()
                baseRevisions = existing.revisions
            }
            is ChapterAnchorResult.PartiallyIndexed -> {
                baseEntries = existing.entries
                baseMissing = existing.missing
                baseRevisions = baseEntries.flatMap { it.revisions.keys }.distinct()
            }
            is ChapterAnchorResult.Ambiguous ->
                return ChapterAnchorResult.InsufficientData("既有索引处于歧义态，须先消歧再并入")
            is ChapterAnchorResult.InsufficientData ->
                return ChapterAnchorResult.InsufficientData("既有索引处于数据不足态（${existing.reason}），不可作为并入基底")
        }

        val inspection = inspect(incoming.records, incoming.revision)
        val fatal = inspection.fatal
        if (fatal != null) return fatal

        val merged = mutableListOf<AnchorEntry>()
        val byAnchor = mutableMapOf<String, AnchorEntry>()
        baseEntries.forEach { entry ->
            merged.add(entry)
            byAnchor[entry.anchor] = entry
        }

        val missing = mutableListOf<MissingEntry>().apply { addAll(baseMissing) }
        var conflictCount = 0

        inspection.clean.forEach { record ->
            val anchor = makeAnchor(record)
            val old = byAnchor[anchor] ?: matchByPosition(baseEntries, record)
            if (old == null) {
                // 新章：直接追加，锚由位置确定性生成。
                val entry = AnchorEntry(
                    anchor = anchor,
                    title = record.title.trim(),
                    volume = record.volume,
                    sequence = record.sequence,
                    revisions = mapOf(incoming.revision to record.title.trim()),
                )
                merged.add(entry)
                byAnchor[anchor] = entry
            } else if (old.volume != record.volume || old.sequence != record.sequence) {
                // 合并冲突：同锚 / 同位置但卷次或序号对不上，不覆盖既有条目，并列留痕。
                conflictCount += 1
                missing.add(
                    MissingEntry(
                        revision = incoming.revision,
                        sequence = record.sequence,
                        reason = "锚 $anchor 与既有条目卷次 / 序号不一致（既有：卷=${old.volume} 序号=${old.sequence}；" +
                            "并入：卷=${record.volume} 序号=${record.sequence}），冲突未并入",
                    ),
                )
            } else {
                // 跨版本对齐：标题可能不同，两个版本标题都留痕，生效标题取最新并入版本。
                val aligned = old.copy(
                    title = record.title.trim(),
                    revisions = old.revisions + (incoming.revision to record.title.trim()),
                )
                val idx = merged.indexOf(old)
                merged[idx] = aligned
                byAnchor[anchor] = aligned
            }
        }
        missing.addAll(inspection.missing)

        val revisions = (baseRevisions + incoming.revision).distinct()
        return if (missing.isNotEmpty()) {
            ChapterAnchorResult.PartiallyIndexed(
                entries = merged,
                missing = missing,
                reason = "并入后有 ${missing.size} 条未决（含 $conflictCount 条合并冲突），既有条目未被覆盖",
            )
        } else {
            ChapterAnchorResult.Indexed(entries = merged, revisions = revisions)
        }
    }

    /**
     * 按标题精确查：命中唯一章返回单条 [ChapterAnchorResult.Indexed]；命中多条返回
     * [ChapterAnchorResult.Ambiguous] 并列候选；无命中返回 [ChapterAnchorResult.InsufficientData]。
     * 匹配口径：当前标题或任一版本留痕标题 trim 后全等。
     */
    fun findByTitle(result: ChapterAnchorResult, title: String): ChapterAnchorResult {
        val query = title.trim()
        if (query.isEmpty()) {
            return ChapterAnchorResult.InsufficientData("查询标题为空，无法按标题精确查")
        }
        val hits = entriesOf(result).filter { entry ->
            entry.title == query || entry.revisions.values.any { it == query }
        }
        return wrapLookup(hits)
    }

    /**
     * 按标题前缀模糊查：当前标题以查询词开头（trim 后，区分大小写）的全部条目；无命中返回
     * [ChapterAnchorResult.InsufficientData]。前缀查不做歧义并列——多条前缀命中属正常
     * 浏览结果，由调用方按列表呈现。
     */
    fun findByPrefix(result: ChapterAnchorResult, prefix: String): ChapterAnchorResult {
        val query = prefix.trim()
        if (query.isEmpty()) {
            return ChapterAnchorResult.InsufficientData("查询前缀为空，无法做前缀模糊查")
        }
        val hits = entriesOf(result).filter { it.title.startsWith(query) }
        return if (hits.isEmpty()) {
            ChapterAnchorResult.InsufficientData("前缀「$query」无命中章节")
        } else {
            ChapterAnchorResult.Indexed(entries = hits, revisions = revisionsOf(hits))
        }
    }

    /**
     * 按稳定锚反查位置：锚全等命中唯一章返回单条 [ChapterAnchorResult.Indexed]；无命中
     * 返回 [ChapterAnchorResult.InsufficientData]。锚是跨版本稳定身份键，换来源后仍可反查。
     */
    fun resolveAnchor(result: ChapterAnchorResult, anchor: String): ChapterAnchorResult {
        val query = anchor.trim()
        if (query.isEmpty()) {
            return ChapterAnchorResult.InsufficientData("查询锚为空，无法按锚反查")
        }
        val hits = entriesOf(result).filter { it.anchor == query }
        return wrapLookup(hits)
    }

    /** 提取各态下可检索的条目表；数据不足态无可检索条目，返回空表由查询分支显式收口。 */
    private fun entriesOf(result: ChapterAnchorResult): List<AnchorEntry> = when (result) {
        is ChapterAnchorResult.Indexed -> result.entries
        is ChapterAnchorResult.PartiallyIndexed -> result.entries
        is ChapterAnchorResult.Ambiguous -> result.candidates
        is ChapterAnchorResult.InsufficientData -> emptyList()
    }

    /** 查询收口：0 命中 → 数据不足；1 条 → 单条 Indexed；多条 → Ambiguous 并列候选。 */
    private fun wrapLookup(hits: List<AnchorEntry>): ChapterAnchorResult {
        return when {
            hits.isEmpty() -> ChapterAnchorResult.InsufficientData("无命中章节")
            hits.size == 1 -> ChapterAnchorResult.Indexed(entries = hits, revisions = revisionsOf(hits))
            else -> ChapterAnchorResult.Ambiguous(candidates = hits)
        }
    }

    /** 条目的版本留痕表（去重、保序），供查询结果回源。 */
    private fun revisionsOf(entries: List<AnchorEntry>): List<String> =
        entries.flatMap { it.revisions.keys }.distinct()

    /** 致命拒绝中间态：fatal 非空时 clean / missing 不使用，收口到 InsufficientData。 */
    private fun reject(reason: String): Inspection =
        Inspection(clean = emptyList(), missing = emptyList(), fatal = ChapterAnchorResult.InsufficientData(reason))

    /**
     * 输入校验与清洗：返回干净记录、缺标题留痕与致命拒绝态。
     *
     * 校验顺序（前置闸命中即收口，不继续向下折算）：空表 → 标题全空 → 序号非法 / 非单调
     * → 卷次倒序 → 锚重复；单条缺标题不致命，剔入 missing，其余条目照常建索引。
     */
    private fun inspect(records: List<ChapterRecord>, revisionLabel: String): Inspection {
        if (records.isEmpty()) return reject("目录为空，无章节可建锚点索引")

        if (records.all { it.title.isBlank() }) {
            return reject("标题全空，全部章节缺标题字段，无法建锚点索引")
        }

        // 序号闸：负数非法；须严格单调递增，重复 / 倒退属序号口径失真。
        records.forEachIndexed { index, record ->
            if (record.sequence < 0) {
                return reject("第 $index 条序号为负（${record.sequence}），序号口径非法")
            }
            if (index > 0 && record.sequence <= records[index - 1].sequence) {
                return reject("第 $index 条序号 ${record.sequence} 未严格递增（前条 ${records[index - 1].sequence}），序号非单调")
            }
        }

        // 卷次闸：卷次按首次出现顺序建档；已建档卷次在更晚位置重新出现，判卷次倒序。
        val volumeOrder = mutableListOf<String>()
        records.forEachIndexed { index, record ->
            val volume = record.volume ?: DEFAULT_VOLUME
            if (volume in volumeOrder && volumeOrder.last() != volume) {
                return reject("第 $index 条卷次「${record.volume}」倒序：先于当前卷次出现，卷次链条不可回退")
            }
            if (volume !in volumeOrder) volumeOrder.add(volume)
        }

        // 锚重复闸：同卷次同序号生成同一锚，两条记录撞锚说明位置口径冲突，整版拒绝。
        val anchors = mutableSetOf<String>()
        records.forEachIndexed { index, record ->
            val anchor = makeAnchor(record)
            if (anchor in anchors) {
                return reject("第 $index 条锚 $anchor 重复：同卷次同序号已存在前条，锚身份键不可撞")
            }
            anchors.add(anchor)
        }

        val clean = mutableListOf<ChapterRecord>()
        val missing = mutableListOf<MissingEntry>()
        records.forEach { record ->
            if (record.title.isBlank()) {
                missing.add(MissingEntry(revision = revisionLabel, sequence = record.sequence, reason = "标题空白，缺标题字段，未入索引"))
            } else {
                clean.add(record)
            }
        }
        return Inspection(clean = clean, missing = missing, fatal = null)
    }

    /** 按版本记录生成条目：锚由位置确定性生成，revisions 先记本版本标题。 */
    private fun buildEntries(revision: String, records: List<ChapterRecord>): List<AnchorEntry> =
        records.map { record ->
            val title = record.title.trim()
            AnchorEntry(
                anchor = makeAnchor(record),
                title = title,
                volume = record.volume,
                sequence = record.sequence,
                revisions = mapOf(revision to title),
            )
        }

    /** 同名阈值判定：任一 trim 后标题出现次数超过 [MAX_SAME_TITLE]，返回歧义态并列全部候选。 */
    private fun detectAmbiguity(entries: List<AnchorEntry>): ChapterAnchorResult.Ambiguous? {
        val groups = entries.groupBy { it.title }
        val overThreshold = groups.filter { (_, list) -> list.size > MAX_SAME_TITLE }
        if (overThreshold.isEmpty()) return null
        val candidates = overThreshold.values.flatten()
        return ChapterAnchorResult.Ambiguous(candidates = candidates)
    }

    /**
     * 位置兜底匹配：锚未命中时，按序号同位在既有条目中找同槽位章；卷次 / 序号是否一致
     * 交由合并冲突分支判定——同位但卷次不符即判合并冲突并列留痕，不当新章追加。
     */
    private fun matchByPosition(
        base: List<AnchorEntry>,
        record: ChapterRecord,
    ): AnchorEntry? = base.firstOrNull { it.sequence == record.sequence }

    /** 稳定锚生成：`a<卷次键>-<序号>`；卷次键对未标卷用占位卷，保证锚非空且位置确定。 */
    private fun makeAnchor(record: ChapterRecord): String {
        val volumeKey = record.volume ?: DEFAULT_VOLUME
        return "$ANCHOR_PREFIX$volumeKey-${record.sequence}"
    }

    /** 校验中间产物：干净记录、缺标题留痕、致命拒绝态（三者互斥，fatal 非空时 clean 不使用）。 */
    private data class Inspection(
        val clean: List<ChapterRecord>,
        val missing: List<MissingEntry>,
        val fatal: ChapterAnchorResult.InsufficientData?,
    )
}
