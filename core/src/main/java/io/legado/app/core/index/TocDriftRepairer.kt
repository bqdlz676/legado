package io.legado.app.core.index

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 目录与正文错位检测与自愈裁决纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么归 core/index：目录条目快照、正文实际切分结果、既有进度锚点与用户反馈即可推出
 * 「点第 N 章落到别的章、章名对不上、缺章致后续章号全错、目录重复章名」的规则判定；本件
 * 只出裁决结构，不重扫全书、不读文件 / 网络 / 时钟、不写库、不持有视图状态，不引用平台包
 * 与视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔分工边界〕[TocFlattener] 摊平目录树、[TocPositionTracker] 在扁平表里定位当前条，两者都假设目录与正文已对齐；本件是对齐被打破之后的裁决件，不改既有索引结构。拓扑变化后的页 / 百分比算术归一归 `core.compute.ProgressNormalizeContract`，本件只迁旧进度锚点到新章号。
 *
 * 〔修复口径冻结〕修复是「映射」不是「就地改章号」：原文条目与正文段原样保留只换索引，映射表可一对多 / 多对一并出反查表；章名优先按首行前 20 字比对，不按章号硬对；进度迁移按字数比例 + 章名相似度双证，相似度不足落章首并留痕；结构崩坏不出半截映射，直接判必须重扫；空数据 / 缺字段 / 越界 / 成环 / 非法计数一律落封闭 sealed 分支，禁 `null` 兜底、禁抛运行时异常。
 */
object TocDriftRepairer {

    /** 目录与正文条数差超过此值即判结构崩坏；规格未给阈值，兜底档位（差 3 以内仍可裁决）。 */
    const val MAX_COUNT_GAP: Int = 3
    /** 章名 / 首行相似度合格下限：达到才算名字对得上；低于只靠位次或字数比例支撑。兜底阈值。 */
    const val TITLE_MATCH_MIN: Double = 0.5
    /** 章名相似度强证据下限：达到方可与字数比例并列双证；低于记 TitleOnly / RatioOnly。兜底阈值。 */
    const val STRONG_TITLE_SIMILARITY: Double = 0.7
    /** 首行参与比对的前缀字数：与派单口径「首行前 20 字」一致，超出部分不进相似度。 */
    const val FIRST_LINE_PREFIX_LEN: Int = 20

    /** 目录条目（不可变快照；本件不就地改字段）。章号 null 按位次对齐；章名 null/空白相似度记 0；偏移 null 不参与打分。 */
    data class TocEntry(val chapterNo: Int?, val title: String?, val sourceOffset: Long?)
    /** 正文实际段（不可变快照）。段号 0 起始须 ≥0；首行空白则章名比对退化为位次口径；字数 ≥0 用于偏移比例折算。 */
    data class BodySegment(val segmentNo: Int, val firstLine: String, val charCount: Int)
    /** 既有进度锚点（不可变）。章号 null 迁移落 Unavailable；偏移 null 只保章号、偏移落 0 并留痕。 */
    data class ProgressAnchor(val chapterNo: Int?, val offsetInChapter: Int?)
    /** 用户反馈「点第 N 章看到别的章」（可空）。越界章号裁决内归一；所见名字 null 表示只报错位未留线索。 */
    data class UserFeedback(val reportedChapterNo: Int, val observedTitle: String?)

    /** 错位类型六态：无错位 / 整体平移 / 中间缺章 / 重复章 / 章名不符 / 结构崩坏。 */
    enum class DriftType {
        None,
        WholeShift,
        MiddleMissing,
        DuplicateChapter,
        TitleMismatch,
        StructureCollapse,
    }

    /** 进度迁移证据强度：双证 / 仅章名 / 仅字数比例 / 落章首兜底 / 无法迁移。 */
    enum class Confidence {
        DoubleVerified,
        TitleOnly,
        RatioOnly,
        FallbackToStart,
        Unavailable,
    }

    /** 修复动作有序清单条目；顺序即建议执行顺序，接线层按序落索引修复。 */
    sealed interface RepairAction {
        /** 旧章号 → 新章号列表重映射；原文条目不动只换索引。 */
        data class RemapChapter(val oldNo: Int, val newNos: List<Int>) : RepairAction
        /** 正文多出段：目录无对应条目，建议移出目录索引（不删正文原文）。 */
        data class DropExtraSegment(val segmentNo: Int) : RepairAction
        /** 目录重复章名合并：多条旧章号并入同一新章号（多对一）。 */
        data class MergeDuplicateToc(val oldNos: List<Int>, val mergedNewNo: Int) : RepairAction
        /** 目录一条被正文切成多段：旧章号拆到多个新章号（一对多）。 */
        data class SplitTocEntry(val oldNo: Int, val newNos: List<Int>) : RepairAction
        /** 进度锚点相似度不足，落到目标章章首并留痕。 */
        data class AnchorFallbackToStart(val chapterNo: Int, val reason: String) : RepairAction
        /** 规则可对齐但歧义不足以下定论，须用户确认后再落映射。 */
        data class RequestUserConfirm(val reason: String) : RepairAction
        /** 结构不可自愈，须全量重扫目录 / 正文。 */
        data class RequestFullRescan(val reason: String) : RepairAction
    }

    /** 迁移后进度锚点。新章号 null = 无可落目标；偏移 null = 只保章号；FallbackToStart 时偏移固定 0 并在 note 留痕。 */
    data class MigratedAnchor(val chapterNo: Int?, val offsetInChapter: Int?, val confidence: Confidence, val note: String)

    /** 裁决封闭结论五态互斥：可自愈 / 需用户确认 / 必须重扫 / 数据不足 / 不可受理；禁 `null`。 */
    sealed interface TocDriftVerdict {
        /** 可自愈：规则给出完整映射与迁移落点，接线层可直接落索引修复。 */
        data class SelfHealable(
            val driftType: DriftType, val actions: List<RepairAction>, val mapping: Map<Int, List<Int>>,
            val reverseMapping: Map<Int, List<Int>>, val migrated: MigratedAnchor, val notes: List<String>,
        ) : TocDriftVerdict
        /** 需用户确认：位次 / 字数可对齐，但章名弱证据或重复歧义，映射须用户点头后生效。 */
        data class NeedsUserConfirm(
            val driftType: DriftType, val actions: List<RepairAction>, val mapping: Map<Int, List<Int>>,
            val reverseMapping: Map<Int, List<Int>>, val migrated: MigratedAnchor, val notes: List<String>,
        ) : TocDriftVerdict
        /** 必须重扫：结构崩坏 / 映射成环；不出半截映射，reason 记触发原因。 */
        data class MustRescan(val reason: String, val notes: List<String>) : TocDriftVerdict
        /** 数据不足：目录空、正文空或有效证据过少；上层走空态 / 等待补数分支。 */
        data class InsufficientData(val reason: String, val notes: List<String>) : TocDriftVerdict
        /** 不可受理：输入非法（负章号 / 负字数 / 负段号），规则下找不到安全归属。 */
        data class Unacceptable(val reason: String, val notes: List<String>) : TocDriftVerdict
    }

    /** 对齐结果：一条目录条目对到的正文段下标与打分；未命中段号 = -1。 */
    private data class Match(val segmentNo: Int, val score: Double, val titleScore: Double)

    /** 裁决门面：空态 / 非法拦截 → 归一打分 → 对齐 → 分类 → 映射与迁移 → 封闭结论。 */
    fun adjudicate(toc: List<TocEntry>, body: List<BodySegment>, anchor: ProgressAnchor?, feedback: UserFeedback?): TocDriftVerdict {
        guardInputs(toc, body)?.let { return it }

        val notes = mutableListOf<String>()
        val normTitles = toc.map { normalize(it.title) }
        val normLines = body.map { normalizeLine(it.firstLine) }
        val matches = align(normTitles, normLines)
        val gap = toc.size - body.size
        val duplicate = hasDuplicateTitle(normTitles)
        val cycle = detectsCycle(matches)

        if (abs(gap) > MAX_COUNT_GAP || cycle) {
            val reason = if (cycle) "映射成环：旧章号与新章号互相映射，索引无法安全重排"
            else "目录 ${toc.size} 条与正文 ${body.size} 段条数差 $gap 超过容差 $MAX_COUNT_GAP，结构崩坏"
            return TocDriftVerdict.MustRescan(reason, listOf("结构崩坏不出半截映射，须全量重扫"))
        }

        val driftType = classify(matches, gap, duplicate, normTitles, feedback, notes)
        val mapping = buildMapping(toc, matches, normTitles)
        val reverse = buildReverse(mapping)
        val migrated = migrateAnchor(anchor, toc, body, matches, mapping, notes)
        val actions = buildActions(body, matches, mapping, driftType, notes, migrated)

        val needsConfirm = driftType == DriftType.TitleMismatch ||
            (driftType == DriftType.DuplicateChapter && duplicateAmbiguous(matches)) ||
            feedbackContradiction(feedback, normTitles, matches)
        val confirmAction = RepairAction.RequestUserConfirm("章名弱证据或重复歧义，映射方案须用户确认后生效")
        if (needsConfirm) return TocDriftVerdict.NeedsUserConfirm(driftType, actions + confirmAction, mapping, reverse, migrated, notes)
        return TocDriftVerdict.SelfHealable(driftType, actions, mapping, reverse, migrated, notes)
    }

    /** 入参合法性闸：空表 → 数据不足；负号 / 非法计数 → 不可受理。 */
    private fun guardInputs(toc: List<TocEntry>, body: List<BodySegment>): TocDriftVerdict? {
        if (toc.isEmpty()) return TocDriftVerdict.InsufficientData("目录条目为空：无章号 / 章名 / 偏移可参与对齐", emptyList())
        if (body.isEmpty()) return TocDriftVerdict.InsufficientData("正文段列表为空：无首行与字数可核对目录", emptyList())
        toc.firstOrNull { it.chapterNo != null && it.chapterNo < 0 }?.let {
            return TocDriftVerdict.Unacceptable("目录章号 ${it.chapterNo} 为负数，章号口径非法", emptyList())
        }
        body.firstOrNull { it.segmentNo < 0 || it.charCount < 0 }?.let {
            return TocDriftVerdict.Unacceptable("正文段 ${it.segmentNo} 段号或字数非法（段号=${it.segmentNo}，字数=${it.charCount}）", emptyList())
        }
        return null
    }

    /** 归一目录章名：去章次前缀（第 N 章 / 卷 / 回…）、空白与标点。 */
    private fun normalize(title: String?): String {
        if (title.isNullOrBlank()) return ""
        return PUNCT_REPLACE.replace(CHAPTER_PREFIX.replace(title.trim(), ""), "")
    }

    /** 归一正文首行：截前 20 字后走与章名同一套去噪口径。 */
    private fun normalizeLine(firstLine: String): String {
        if (firstLine.isBlank()) return ""
        return PUNCT_REPLACE.replace(CHAPTER_PREFIX.replace(firstLine.trim().take(FIRST_LINE_PREFIX_LEN), ""), "")
    }

    private val CHAPTER_PREFIX = Regex("""^\s*(?:第\s*[0-9０-９零一二三四五六七八九十百千两]+\s*[章节卷集册部]|[0-9０-９零一二三四五六七八九十百千两]+\s*[章节卷集册部])\s*""")
    private val PUNCT_REPLACE = Regex("""[\s，。！？、：；“”‘’《》〈〉「」『』·…—\-_（）()\[\]【】]+""")

    /** 双向打分对齐：章名相似度权重 0.7、位次邻近度 0.3；先按各条目最佳得分降序锁定，
     * 章名命中强的条目优先占位，避免无章名证据的条目先抢走同名目标段；恒等同位次命中走快路。 */
    private fun align(titles: List<String>, lines: List<String>): List<Match> {
        val n = titles.size
        val m = lines.size
        val taken = mutableSetOf<Int>()
        // 已命中过同名章名的条目：同名重复的后续条目不再强配到无关正文段，
        // 留给映射层并入首条同名目标段（多对一）。
        val matchedTitles = mutableSetOf<String>()
        val best = Array(n) { Match(-1, 0.0, 0.0) }

        fun rowBest(i: Int): Double {
            var bs = -1.0
            for (j in lines.indices) {
                val titleScore = similarity(titles[i], lines[j])
                val positionScore = 1.0 - abs(i - j).toDouble() / max(n, m)
                bs = max(bs, titleScore * 0.7 + positionScore * 0.3)
            }
            return bs
        }

        val order = titles.indices.sortedByDescending { rowBest(it) }
        for (i in order) {
            if (i < m && titles[i] == lines[i]) {
                best[i] = Match(i, 1.0, 1.0)
                taken += i
                if (titles[i].isNotEmpty()) matchedTitles += titles[i]
                continue
            }
            if (titles[i].isNotEmpty() && titles[i] in matchedTitles) {
                continue
            }
            var bestJ = -1
            var bestScore = -1.0
            var bestTitle = 0.0
            for (j in lines.indices) {
                if (j in taken) continue
                val titleScore = similarity(titles[i], lines[j])
                val positionScore = 1.0 - abs(i - j).toDouble() / max(n, m)
                val score = titleScore * 0.7 + positionScore * 0.3
                if (score > bestScore) { bestScore = score; bestJ = j; bestTitle = titleScore }
            }
            if (bestJ >= 0) {
                best[i] = Match(bestJ, bestScore, bestTitle)
                taken += bestJ
                if (titles[i].isNotEmpty()) matchedTitles += titles[i]
            }
        }
        return best.toList()
    }

    /** 章名 / 首行相似度：全等 1.0；包含 0.8；否则字符集合交并比；空串对空串记 0。 */
    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length >= 2 && (a in b || b in a)) return 0.8
        val union = a.toSet().union(b.toSet()).size
        return if (union == 0) 0.0 else a.toSet().intersect(b.toSet()).size.toDouble() / union
    }

    /** 重复章名检测：归一后非空章名出现多于一次即记重复。 */
    private fun hasDuplicateTitle(titles: List<String>): Boolean {
        val seen = mutableSetOf<String>()
        return titles.filter { it.isNotEmpty() }.any { !seen.add(it) }
    }

    /** 映射成环检测：旧→新互指二元环（i→j 且 j→i，j≠i）才记环；环不可自愈，直接判必须重扫。
     * 恒等自映射（旧 i → 新 i）是固定点，属位次对齐，不计环；整体平移形成的有向轮换
     * （0→1→2→3→0）不是互指二元环，属 WholeShift，不走重扫。 */
    private fun detectsCycle(matches: List<Match>): Boolean {
        val firstTarget = matches.mapIndexedNotNull { i, m -> if (m.segmentNo >= 0) i to m.segmentNo else null }.toMap()
        for ((i, j) in firstTarget) {
            if (j != i && firstTarget[j] == i) return true
        }
        return false
    }

    /** 错位分类顺序固定：重复章 → 中间缺章 → 整体平移 → 章名不符 → 无错位（崩坏门面已拦）。 */
    private fun classify(matches: List<Match>, gap: Int, duplicate: Boolean, titles: List<String>, feedback: UserFeedback?, notes: MutableList<String>): DriftType {
        if (duplicate) return DriftType.DuplicateChapter

        val unmatchedToc = matches.count { it.segmentNo == -1 }
        if (gap in 1..MAX_COUNT_GAP && unmatchedToc > 0) {
            notes += "目录较正文多 $gap 条，$unmatchedToc 条目录在正文找不到对应段，判中间缺章"
            return DriftType.MiddleMissing
        }

        val shift = constantShift(matches)
        if (shift != 0 && matches.size > 1) {
            notes += "目录与正文整体平移 $shift 位，位次对齐但章号前后错位"
            return DriftType.WholeShift
        }

        val medianTitle = medianTitleScore(matches, titles)
        if (medianTitle < TITLE_MATCH_MIN) {
            notes += "位次对齐但章名 / 首行相似度中位数 ${"%.2f".format(medianTitle)} 低于下限 $TITLE_MATCH_MIN，判章名不符"
            return DriftType.TitleMismatch
        }

        if (feedback != null && feedback.reportedChapterNo in titles.indices) {
            val observed = normalize(feedback.observedTitle)
            if (observed.isNotEmpty() && similarity(titles[feedback.reportedChapterNo], observed) < TITLE_MATCH_MIN) {
                notes += "用户反馈第 ${feedback.reportedChapterNo} 章所见章名与目录不符，判章名不符"
                return DriftType.TitleMismatch
            }
        }
        return DriftType.None
    }

    /** 常量平移：统计 j - i 众数偏移；众数占比过半且非 0 记整体平移，否则返回 0。 */
    private fun constantShift(matches: List<Match>): Int {
        val counted = matches.withIndex().filter { it.value.segmentNo >= 0 }
        if (counted.size < 2) return 0
        val byOffset = counted.groupingBy { (i, m) -> m.segmentNo - i }.eachCount()
        val (offset, count) = byOffset.maxByOrNull { it.value } ?: return 0
        return if (offset != 0 && count * 2 >= counted.size) offset else 0
    }

    /** 已命中且章名非空条目的章名相似度中位数；章名为空条目按位次兜底不计入证据；无有效章名条目返回 0。 */
    private fun medianTitleScore(matches: List<Match>, titles: List<String>): Double {
        val scores = matches.mapIndexedNotNull { i, m ->
            if (titles[i].isNotEmpty() && m.segmentNo >= 0) m.titleScore else null
        }.sorted()
        if (scores.isEmpty()) return 0.0
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2
    }

    /** 修后映射表：旧章号 → 新章号列表；同名重复的未命中条目并入已命中同名条目目标段（多对一）；其余未命中映射为空列表。 */
    private fun buildMapping(toc: List<TocEntry>, matches: List<Match>, normTitles: List<String>): Map<Int, List<Int>> {
        val targetByTitle = mutableMapOf<String, Int>()
        matches.forEachIndexed { i, m -> if (m.segmentNo >= 0) targetByTitle.putIfAbsent(normTitles[i], m.segmentNo) }
        val mapping = mutableMapOf<Int, List<Int>>()
        toc.indices.forEach { i ->
            val oldNo = toc[i].chapterNo ?: i
            val shared = targetByTitle[normTitles[i]]
            mapping[oldNo] = when {
                normTitles[i].isNotEmpty() && shared != null -> listOf(shared)
                matches[i].segmentNo >= 0 -> listOf(matches[i].segmentNo)
                else -> emptyList()
            }
        }
        return mapping
    }

    /** 反查表：新章号 → 旧章号列表；多对一时同一新章号收多条旧章号。 */
    private fun buildReverse(mapping: Map<Int, List<Int>>): Map<Int, List<Int>> {
        val reverse = mutableMapOf<Int, MutableList<Int>>()
        mapping.forEach { (old, targets) -> targets.forEach { new -> reverse.getOrPut(new) { mutableListOf() } += old } }
        return reverse.mapValues { it.value.toList() }
    }

    /** 有序修复动作：重映射 → 合并重复 / 拆分一对多 → 丢弃多余正文段 → 进度兜底动作。 */
    private fun buildActions(
        body: List<BodySegment>, matches: List<Match>,
        mapping: Map<Int, List<Int>>, driftType: DriftType, notes: MutableList<String>, migrated: MigratedAnchor,
    ): List<RepairAction> {
        val actions = mutableListOf<RepairAction>()
        mapping.forEach { (old, targets) ->
            when {
                targets.size > 1 -> actions += RepairAction.SplitTocEntry(old, targets)
                targets.size == 1 -> actions += RepairAction.RemapChapter(old, targets)
                else -> notes += "旧章号 $old 在正文无对应段，映射为空列表，保留条目待重扫核对"
            }
        }
        buildReverse(mapping).forEach { (new, olds) ->
            if (olds.size > 1) actions += RepairAction.MergeDuplicateToc(olds, new)
        }
        val matchedBody = matches.map { it.segmentNo }.filter { it >= 0 }.toSet()
        body.forEach { segment ->
            if (segment.segmentNo !in matchedBody) {
                actions += RepairAction.DropExtraSegment(segment.segmentNo)
                notes += "正文段 ${segment.segmentNo}（首行「${segment.firstLine.take(FIRST_LINE_PREFIX_LEN)}」）无目录条目对应，建议移出目录索引"
            }
        }
        if (migrated.confidence == Confidence.FallbackToStart && migrated.chapterNo != null) {
            actions += RepairAction.AnchorFallbackToStart(migrated.chapterNo, migrated.note)
        }
        if (driftType == DriftType.MiddleMissing) notes += "中间缺章：映射只把现存条目对到现存段，缺章位置由上层重扫补齐"
        return actions
    }

    /** 重复歧义：多条旧章号挤同一新章号且章名相似度都不足强证据，须用户确认。 */
    private fun duplicateAmbiguous(matches: List<Match>): Boolean {
        val byTarget = matches.filter { it.segmentNo >= 0 }.groupBy { it.segmentNo }
        return byTarget.values.any { group -> group.size > 1 && group.all { it.titleScore < STRONG_TITLE_SIMILARITY } }
    }

    /** 用户反馈与目录章名矛盾：反馈章号所见名字与目录记录对不上，佐证章名不符。 */
    private fun feedbackContradiction(feedback: UserFeedback?, titles: List<String>, matches: List<Match>): Boolean {
        if (feedback == null || feedback.reportedChapterNo !in titles.indices) return false
        val observed = normalize(feedback.observedTitle)
        if (observed.isEmpty()) return false
        return similarity(titles[feedback.reportedChapterNo], observed) < TITLE_MATCH_MIN &&
            matches[feedback.reportedChapterNo].titleScore < TITLE_MATCH_MIN
    }

    /** 进度锚点迁移：旧章号查映射 → 单目标按字数比例折算偏移并按章名强度定证据；多目标取章名最高分，弱证据落章首；缺失 / 越界 / 无目标落 Unavailable 或兜底留痕。 */
    private fun migrateAnchor(
        anchor: ProgressAnchor?, toc: List<TocEntry>, body: List<BodySegment>,
        matches: List<Match>, mapping: Map<Int, List<Int>>, notes: MutableList<String>,
    ): MigratedAnchor {
        if (anchor == null || anchor.chapterNo == null) {
            return MigratedAnchor(null, null, Confidence.Unavailable, "进度锚点未提供章号，无法迁移")
        }
        val oldNo = anchor.chapterNo
        val tocIndex = toc.indexOfFirst { it.chapterNo == oldNo }
        val index = if (tocIndex >= 0) tocIndex else oldNo
        if (index !in toc.indices) return MigratedAnchor(null, null, Confidence.Unavailable, "进度锚点章号 $oldNo 越界：目录共 ${toc.size} 条")

        val targets = mapping[oldNo] ?: emptyList()
        if (targets.isEmpty()) {
            notes += "旧章号 $oldNo 无正文目标，进度锚点落章首兜底待重扫核对"
            return MigratedAnchor(0, 0, Confidence.FallbackToStart, "旧章号 $oldNo 无映射目标，落到首章章首并留痕")
        }

        val oldSegment = matches[index].segmentNo
        val oldChars = if (oldSegment >= 0) body[oldSegment].charCount else 0
        val rawOffset = anchor.offsetInChapter

        if (targets.size == 1) {
            val newNo = targets.first()
            val newChars = body[newNo].charCount
            val titleScore = matches[index].titleScore
            val newOffset = proportionOffset(rawOffset, oldChars, newChars)
            val confidence = when {
                titleScore >= STRONG_TITLE_SIMILARITY && oldChars > 0 && newChars > 0 -> Confidence.DoubleVerified
                titleScore >= TITLE_MATCH_MIN -> Confidence.TitleOnly
                oldChars > 0 -> Confidence.RatioOnly
                else -> Confidence.FallbackToStart
            }
            val note = when (confidence) {
                Confidence.DoubleVerified -> "章名相似度 ${"%.2f".format(titleScore)} 与字数比例双证，偏移按字数比例折算"
                Confidence.TitleOnly -> "章名相似度 ${"%.2f".format(titleScore)} 达标，旧章字数缺失，偏移按章名证据落位"
                Confidence.RatioOnly -> "章名证据不足，偏移按旧/新章字数比例折算"
                Confidence.FallbackToStart -> "新旧章字数均不足，偏移落章首并留痕"
                Confidence.Unavailable -> "无可迁移目标"
            }
            if (confidence == Confidence.FallbackToStart) notes += "旧章号 $oldNo 迁移证据不足，落到新章 $newNo 章首"
            return MigratedAnchor(newNo, newOffset, confidence, note)
        }

        val bestTarget = targets.maxBy { t -> matches[index].titleScore }
        val bestScore = matches[index].titleScore
        if (bestScore < TITLE_MATCH_MIN) {
            notes += "旧章号 $oldNo 一对多候选且章名相似度 ${"%.2f".format(bestScore)} 不足，落到候选章 $bestTarget 章首"
            return MigratedAnchor(bestTarget, 0, Confidence.FallbackToStart, "一对多歧义且章名弱证据，落章 $bestTarget 章首并留痕")
        }
        val newChars = body[bestTarget].charCount
        val newOffset = proportionOffset(rawOffset, oldChars, newChars)
        return MigratedAnchor(bestTarget, newOffset, Confidence.TitleOnly, "一对多候选按章名相似度取最高 $bestTarget，偏移按字数比例折算")
    }

    /** 章内偏移比例折算：旧字数 / 新字数任一为 0 或偏移缺失 → 落 0；结果夹在 [0, newChars]。 */
    private fun proportionOffset(rawOffset: Int?, oldChars: Int, newChars: Int): Int? {
        if (rawOffset == null) return null
        if (oldChars <= 0 || newChars <= 0) return 0
        return (rawOffset.toDouble() / oldChars * newChars).roundToInt().coerceIn(0, newChars)
    }
}
