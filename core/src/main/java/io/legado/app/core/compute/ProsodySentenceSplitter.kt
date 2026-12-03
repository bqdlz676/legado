package io.legado.app.core.compute

import kotlin.ranges.IntRange

/**
 * 古文断句与韵律标注内核（纯 JVM、确定性规则；零模型、零平台依赖、零外部韵书文件）。
 *
 * 为什么归 core：句读层级（句 ＞ 读 ＞ 顿）、「曰 / 云 / 言」后起句、对仗双句配对、
 * 四六骈句节奏切分、句末同韵字粗判聚簇，都是给定原文后的字符级规则判定；不接分词 /
 * 韵律模型，不读皮肤与字号，不引韵书数据文件。本件只出「断在哪一字、断在哪一层、哪两句
 * 成对、哪两个句末字粗判同韵」的决策数据，供分页 / 渲染接线层消费；实际墨色、行间停顿
 * 宽度、句读符号补绘、注音槽位归后置层，本件不出坐标、不出视觉样式。
 *
 * 〔下标口径〕断点下标与原文逐字对齐（0 起）：既有标点断点取标点本体下标；推断断点取
 * 「锚点字之后一位」。注音 / 夹注区间（自动括注 + 上层传入 spans）内硬保护：任何断点
 * 不得落入其中，括注文字不参与对仗 / 韵脚计数。
 *
 * 〔边界口径〕空正文 / 纯空白走 [ProsodyResult.InsufficientData]；无汉字可切（字符全为
 * 标点 / 空白）走 [ProsodyResult.Rejected]；规则部分未完成（骈句单边未配对、韵脚候选
 * 少于两句）走 [ProsodyResult.PartialSplit]；全规则完成走 [ProsodyResult.Split]。
 * 禁 `null` 兜底、禁静默降级、禁空白态；未收入内置字集的句末字判为归组未知，不猜韵。
 *
 * 〔衔接点〕
 * - 与 [AnnotationRubyLayout]：夹注括号区间由本件硬保护；注音落位、字号、基线抬升归注音件。
 * - 渲染接线：断点 → 行间停顿、韵律高亮、句读符号补绘由接线层另单消费，本件只给决策。
 */
object ProsodySentenceSplitter {

    // ---- 标点与动词常量表（口径集中此处，分支内不散落魔法字符） ----

    /** 句末停顿标点：句读层级最高（句）。依据：古文句读「句号」类，语气完足。 */
    private val SENTENCE_PUNCTUATION: Set<Char> = setOf('。', '！', '？')

    /** 句中停顿标点：层级次于句（读）；冒号提顿语气同读级。依据：古文「读号」类。 */
    private val READ_PUNCTUATION: Set<Char> = setOf('，', '；', '：')

    /** 词语间顿歇标点：层级最低（顿）。依据：古文「顿号」类，并列短词之间。 */
    private val PAUSE_PUNCTUATION: Set<Char> = setOf('、')

    /** 起句动词：其后直接引出新句 / 引语，按读级补一处推断断点。 */
    private val SPEECH_VERBS: Set<Char> = setOf('曰', '云', '言')

    /** 括注开括号 → 闭括号：括注整体视为夹注保护区间，内部不可切开。 */
    private val BRACKET_PAIRS: Map<Char, Char> = mapOf(
        '（' to '）', '(' to ')', '〔' to '〕', '［' to '］',
        '【' to '】', '『' to '』', '「' to '」', '《' to '》', '〈' to '〉',
    )

    /**
     * 粗韵组内置常量表：每组只收代表性常用字，不引外部韵书文件；未收入字集的句末字
     * 判为归组未知。精度为粗判（按字形归组，不审平仄、不辨反切），后续扩表只改本表，
     * 不动管线。
     */
    private val RHYME_GROUPS: List<Pair<String, Set<Char>>> = listOf(
        "东钟" to setOf('东', '同', '空', '风', '中', '红', '公', '穹', '终'),
        "江阳" to setOf('江', '阳', '长', '光', '霜', '乡', '方', '堂', '忘', '凉'),
        "支微" to setOf('诗', '时', '期', '飞', '归', '衣', '稀', '违', '微'),
        "鱼虞" to setOf('书', '居', '湖', '隅', '途', '孤', '吾', '枯', '珠'),
        "佳灰" to setOf('来', '开', '埃', '台', '哀', '才', '苔'),
        "真文" to setOf('人', '春', '身', '尘', '邻', '新', '津'),
        "元寒" to setOf('山', '间', '关', '还', '难', '安', '残', '寒'),
        "萧肴" to setOf('高', '遥', '潮', '桥', '凋', '消', '霄'),
        "歌戈" to setOf('歌', '河', '多', '波', '罗', '和', '峨'),
        "麻" to setOf('家', '花', '霞', '涯', '纱', '茶', '斜', '瓜', '鸦'),
        "庚青" to setOf('星', '青', '庭', '冥', '灵', '声', '明', '情'),
        "尤侯" to setOf('秋', '楼', '愁', '流', '头', '舟', '悠', '游', '洲', '逑'),
        "侵覃" to setOf('深', '林', '心', '音', '金', '簪'),
        "盐咸" to setOf('檐', '帘', '尖', '纤', '甜', '沾'),
    )

    /**
     * 对仗成对的最短字数：低于此字数不构成对仗句对，避免散字 / 单字误配。
     * 依据：对仗以成句为单位，两字以下属词缀，不参与句对判定。
     */
    const val MIN_COUPLET_LENGTH: Int = 2

    /** 骈句候选形制字数：四字 / 六字为骈文常制；单边无等长邻句时记未配对。 */
    private val COUPLET_CANDIDATE_LENGTHS: Set<Int> = setOf(4, 6)

    /** 句末韵脚候选最少句数：少于两句不成聚簇，落韵脚稀疏分支。 */
    private const val MIN_RHYME_FINALS: Int = 2

    /** 四六节奏单元交替长度：先四字、再三六交替，在长联内补顿级断点。 */
    private val RHYTHM_UNIT_LENGTHS: List<Int> = listOf(4, 6)

    /**
     * 对一段古文出断句点与句读等级。
     *
     * 校验顺序：空正文闸 → 纯空白闸 → 无汉字闸 → 保护区间合并 → 既有标点定级 →
     * 起句动词推断断点 → 分句 → 四六节奏补顿 → 对仗配对 / 单边登记 → 句末字韵脚聚簇 →
     * 四态收口。任一非法维度落封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级。
     *
     * @param text 待切分古文段落；空串 / 纯空白返回 [ProsodyResult.InsufficientData]。
     * @param protectedSpans 上层已知的注音 / 夹注区间（含端点，原文下标）；与自动识别的
     *   括注区间取并集；越界区间按原文长度收敛，空区间忽略。
     * @return 四态互斥结果：[ProsodyResult.Split] / [ProsodyResult.PartialSplit] /
     *   [ProsodyResult.Rejected] / [ProsodyResult.InsufficientData]。
     */
    fun split(text: String, protectedSpans: List<IntRange> = emptyList()): ProsodyResult {
        // 空正文闸：连字符都没有，信号整体缺失，不补默认句读。
        if (text.isEmpty()) {
            return ProsodyResult.InsufficientData(
                "正文为空：断句缺少可切字符，须上层回传段落正文",
            )
        }
        // 纯空白闸：仅有空白符与空正文同属数据缺失；标点 / 汉字判定需要可见字符。
        if (text.all { it.isWhitespace() }) {
            return ProsodyResult.InsufficientData(
                "正文为纯空白：无可断汉字，须上层回传段落正文",
            )
        }
        // 无汉字闸：字符全为标点 / 空白，没有可切分的正文，本件不凭空补句读。
        if (text.none(::isCjkHanzi)) {
            return ProsodyResult.Rejected(
                "字符全为标点 / 空白：没有可切分的汉字，须上层回传含正文的段落",
            )
        }

        val mergedSpans = mergeSpans(
            protectedSpans.mapNotNull { it.clamp(text.length) } + bracketSpans(text),
        )

        val marks = mutableListOf<ProsoMark>()

        // 既有标点定级：句 / 读 / 顿三级；保护区间内的标点不产出断点（夹注内部不切开）。
        text.forEachIndexed { index, ch ->
            if (inProtected(index, mergedSpans)) return@forEachIndexed
            val level = when {
                ch in SENTENCE_PUNCTUATION -> ProsoLevel.SENTENCE
                ch in READ_PUNCTUATION -> ProsoLevel.READ
                ch in PAUSE_PUNCTUATION -> ProsoLevel.PAUSE
                else -> return@forEachIndexed
            }
            marks += ProsoMark(index, level, ProsoSource.EXISTING_PUNCTUATION, ch)
        }

        // 起句动词：曰 / 云 / 言之后补读级推断断点；动词自身与后一位均须在保护区间外。
        text.forEachIndexed { index, ch ->
            if (ch !in SPEECH_VERBS) return@forEachIndexed
            if (inProtected(index, mergedSpans)) return@forEachIndexed
            val after = index + 1
            if (after >= text.length || inProtected(after, mergedSpans)) return@forEachIndexed
            marks += ProsoMark(after, ProsoLevel.READ, ProsoSource.SPEECH_VERB, ch)
        }

        // 分句边界：既有标点与起句动词断点构成句读边界；节奏顿级断点不另开句对。
        val boundaries = marks
            .filter { it.source != ProsoSource.RHYTHMIC_PAUSE }
            .sortedBy { it.index }
        val clauses = splitClauses(text, boundaries)

        // 四六节奏：长联内按四 / 六交替补顿级断点；保护区间内的边界跳过。
        clauses.forEach { clause ->
            addRhythmPauses(text, clause, mergedSpans, marks)
        }

        val pairs = mutableListOf<CoupletPair>()
        val loneCouplets = mutableListOf<UnresolvedUnit>()
        pairClauses(text, clauses, pairs, loneCouplets)

        // 韵脚只取句级收束的句末字；读级短停后的字不入韵脚候选，避免半句误押。
        val finals = clauses.mapNotNull { clause ->
            if (!clause.endsSentence) return@mapNotNull null
            lastHanzi(text, clause)
        }

        val rhymeSparse = finals.size < MIN_RHYME_FINALS
        val clusters = if (rhymeSparse) emptyList() else buildRhymeClusters(finals)

        val unresolved = mutableListOf<UnresolvedUnit>()
        unresolved += loneCouplets
        if (rhymeSparse) {
            unresolved += UnresolvedUnit(
                kind = UnresolvedKind.RHYME_SPARSE,
                start = 0,
                endExclusive = text.length,
                detail = "句末字仅 ${finals.size} 个（少于 $MIN_RHYME_FINALS），不足以聚簇韵脚；待上层补同篇句读",
            )
        }

        val dedupedMarks = deduplicate(marks)
        return if (unresolved.isEmpty()) {
            ProsodyResult.Split(dedupedMarks, pairs, clusters)
        } else {
            ProsodyResult.PartialSplit(
                marks = dedupedMarks,
                unresolved = unresolved,
                reason = composeReason(unresolved),
            )
        }
    }

    // ---- 内部实现 ----

    /** CJK 统一表意文字判定：只认汉字，标点 / 空白 / 拉丁字母不计入句长与韵脚。 */
    private fun isCjkHanzi(ch: Char): Boolean = ch.code in 0x4E00..0x9FFF

    /** 区间收敛：越界下标按原文长度夹取；空区间返回 null 交由合并环节丢弃。 */
    private fun IntRange.clamp(length: Int): IntRange? {
        if (length <= 0) return null
        val lo = first.coerceIn(0, length - 1)
        val hi = last.coerceIn(0, length - 1)
        return if (lo <= hi) IntRange(lo, hi) else null
    }

    /** 断点是否落在任一保护区间内（含端点）；保护区间内硬保护，不可切开。 */
    private fun inProtected(index: Int, spans: List<IntRange>): Boolean =
        spans.any { index in it }

    /** 自动识别成对括注：开括号到闭括号整体入保护区间；未闭合括号不产生区间。 */
    private fun bracketSpans(text: String): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        val stack = mutableListOf<Pair<Char, Int>>()
        text.forEachIndexed { index, ch ->
            if (ch in BRACKET_PAIRS) {
                stack += ch to index
            } else {
                val open = stack.lastOrNull()?.first
                if (open != null && BRACKET_PAIRS[open] == ch) {
                    val start = stack.removeLast().second
                    spans += IntRange(start, index)
                }
            }
        }
        return spans
    }

    /** 保护区间合并：相邻 / 重叠区间并成一段，避免嵌套括注重复判定。 */
    private fun mergeSpans(spans: List<IntRange>): List<IntRange> {
        val valid = spans.filter { it.first >= 0 && it.last >= it.first }
            .sortedBy { it.first }
        val out = mutableListOf<IntRange>()
        for (span in valid) {
            val last = out.lastOrNull()
            if (last != null && span.first <= last.last + 1) {
                out[out.lastIndex] = IntRange(last.first, maxOf(last.last, span.last))
            } else {
                out += span
            }
        }
        return out
    }

    /**
     * 按边界断点分句：标点边界之前为一句，下一句从标点后一位起；尾句收到文末。
     * [Clause.endsSentence] 标记该句是否以句级标点收束（韵脚只取句末字，不取读级短停）。
     */
    private fun splitClauses(text: String, boundaries: List<ProsoMark>): List<Clause> {
        val clauses = mutableListOf<Clause>()
        var start = 0
        for (boundary in boundaries) {
            if (boundary.index > start) {
                clauses += Clause(start, boundary.index, boundary.level == ProsoLevel.SENTENCE)
            }
            start = boundary.index + 1
        }
        if (start < text.length) clauses += Clause(start, text.length, true)
        return clauses
    }

    /** 区间内汉字个数：句长只计汉字，标点 / 括号不计入对仗长度比较。 */
    private fun hanziCount(text: String, clause: Clause): Int =
        (clause.start until clause.endExclusive).count { isCjkHanzi(text[it]) }

    /** 区间内最后一个汉字及其下标；无汉字返回 null（夹注空句不参与韵脚）。 */
    private fun lastHanzi(text: String, clause: Clause): RhymeFinal? {
        for (index in clause.endExclusive - 1 downTo clause.start) {
            if (isCjkHanzi(text[index])) return RhymeFinal(text[index], index)
        }
        return null
    }

    /**
     * 四六节奏补顿：收集句内汉字下标，按 4、6 交替在单元边界补顿级断点；
     * 边界落在保护区间内、或与既有断点同位时跳过，不重复出点。
     */
    private fun addRhythmPauses(
        text: String,
        clause: Clause,
        protectedSpans: List<IntRange>,
        sink: MutableList<ProsoMark>,
    ) {
        val hanziIndices = (clause.start until clause.endExclusive)
            .filter { isCjkHanzi(text[it]) }
        if (hanziIndices.size < RHYTHM_UNIT_LENGTHS.first()) return

        var cursor = 0
        var slot = 0
        while (cursor < hanziIndices.size) {
            val unitLength = RHYTHM_UNIT_LENGTHS[slot % RHYTHM_UNIT_LENGTHS.size]
            val next = cursor + unitLength
            if (next >= hanziIndices.size) break
            val boundary = hanziIndices[next]
            if (!inProtected(boundary, protectedSpans) &&
                sink.none { it.index == boundary }
            ) {
                sink += ProsoMark(boundary, ProsoLevel.PAUSE, ProsoSource.RHYTHMIC_PAUSE, null)
            }
            cursor = next
            slot += 1
        }
    }

    /**
     * 相邻句对仗配对：等长且不短于 [MIN_COUPLET_LENGTH] 成对；四字 / 六字形制单边
     * 未见等长邻句时登记未配对，留上层补对，不消歧、不硬配。
     */
    private fun pairClauses(
        text: String,
        clauses: List<Clause>,
        pairs: MutableList<CoupletPair>,
        loneCouplets: MutableList<UnresolvedUnit>,
    ) {
        var index = 0
        while (index + 1 < clauses.size) {
            val left = clauses[index]
            val right = clauses[index + 1]
            val leftLength = hanziCount(text, left)
            val rightLength = hanziCount(text, right)
            if (leftLength >= MIN_COUPLET_LENGTH && leftLength == rightLength) {
                pairs += CoupletPair(
                    leftStart = left.start,
                    leftEndExclusive = left.endExclusive,
                    rightStart = right.start,
                    rightEndExclusive = right.endExclusive,
                    clauseLength = leftLength,
                )
                index += 2
            } else {
                if (leftLength in COUPLET_CANDIDATE_LENGTHS) {
                    loneCouplets += UnresolvedUnit(
                        kind = UnresolvedKind.LONE_COUPLET,
                        start = left.start,
                        endExclusive = left.endExclusive,
                        detail = "四字 / 六字骈句（$leftLength 字）未见等长邻句配对",
                    )
                }
                index += 1
            }
        }
        // 尾句单边登记：循环结束后剩下的一句若为骈句形制，同样记未配对。
        val last = clauses.lastOrNull()
        if (last != null) {
            val lastLength = hanziCount(text, last)
            if (lastLength in COUPLET_CANDIDATE_LENGTHS &&
                pairs.none { it.rightEndExclusive == last.endExclusive }
            ) {
                loneCouplets += UnresolvedUnit(
                    kind = UnresolvedKind.LONE_COUPLET,
                    start = last.start,
                    endExclusive = last.endExclusive,
                    detail = "四字 / 六字骈句（$lastLength 字）尾句单边，未见等长邻句配对",
                )
            }
        }
    }

    /** 韵脚聚簇：已知归组的句末字按粗韵组归并；组内不足两句不入簇，未知字不猜韵。 */
    private fun buildRhymeClusters(finals: List<RhymeFinal>): List<RhymeCluster> {
        val known = finals.mapNotNull { final ->
            val group = rhymeGroupOf(final.char)
            if (group != null) group to final else null
        }
        return known.groupBy { it.first }
            .filterValues { it.size >= MIN_RHYME_FINALS }
            .map { (groupKey, entries) ->
                RhymeCluster(groupKey, entries.map { it.second })
            }
    }

    /** 句末字查内置粗韵组；未收入字集返回 null（归组未知，不猜韵）。 */
    private fun rhymeGroupOf(ch: Char): String? {
        for ((name, set) in RHYME_GROUPS) {
            if (ch in set) return name
        }
        return null
    }

    /** 同位断点去重：同一下标只留层级最高者（句 ＞ 读 ＞ 顿），既有标点优先于推断。 */
    private fun deduplicate(marks: List<ProsoMark>): List<ProsoMark> {
        val best = mutableMapOf<Int, ProsoMark>()
        for (mark in marks) {
            val current = best[mark.index]
            if (current == null || rank(mark.level) > rank(current.level)) {
                best[mark.index] = mark
            }
        }
        return best.values.sortedBy { it.index }
    }

    /** 句读层级序数：数值越大层级越高，去重与断言同口径。 */
    private fun rank(level: ProsoLevel): Int = when (level) {
        ProsoLevel.SENTENCE -> 3
        ProsoLevel.READ -> 2
        ProsoLevel.PAUSE -> 1
    }

    /** 未完成规则原因汇总：按条目拼接中文短句，可直接核对，不留空原因。 */
    private fun composeReason(unresolved: List<UnresolvedUnit>): String {
        val kinds = unresolved.joinToString("；") { it.detail }
        return "部分规则未完成：$kinds"
    }

    /** 分句区间（不可变；下标对齐原文，endExclusive 为排他上界）。 */
    private data class Clause(
        val start: Int,
        val endExclusive: Int,
        val endsSentence: Boolean,
    )
}

/**
 * 句读层级：句 ＞ 读 ＞ 顿。
 * [SENTENCE] 句末完足（。！？）；[READ] 句中提顿（，；：）；[PAUSE] 词间顿歇（、及节奏补顿）。
 */
enum class ProsoLevel { SENTENCE, READ, PAUSE }

/**
 * 断点来源：既有标点 / 起句动词推断 / 四六节奏补顿 / 对仗边界。
 * 来源分层便于接线层区分「原文已有句读」与「内核推断句读」，高亮权重可分别取值。
 */
enum class ProsoSource { EXISTING_PUNCTUATION, SPEECH_VERB, RHYTHMIC_PAUSE, COUPLET }

/** 未完成规则类别：单边骈句未配对 / 韵脚候选稀疏。 */
enum class UnresolvedKind { LONE_COUPLET, RHYME_SPARSE }

/**
 * 单个断句点（不可变；下标对齐原文）。
 * @param index 断点下标：标点本体下标；推断断点为锚点字之后一位。
 * @param level 句读层级（句 / 读 / 顿）。
 * @param source 断点来源（既有标点 / 动词推断 / 节奏补顿 / 对仗边界）。
 * @param anchor 触发字符：标点或起句动词；节奏补顿无锚点字，取 null。
 */
data class ProsoMark(
    val index: Int,
    val level: ProsoLevel,
    val source: ProsoSource,
    val anchor: Char?,
)

/**
 * 对仗双句配对（不可变；左右两句区间对齐原文）。
 * @param clauseLength 每句汉字个数（两句等长才成对）。
 */
data class CoupletPair(
    val leftStart: Int,
    val leftEndExclusive: Int,
    val rightStart: Int,
    val rightEndExclusive: Int,
    val clauseLength: Int,
)

/** 句末韵脚候选字（不可变；[char] 句末汉字，[index] 原文下标）。 */
data class RhymeFinal(val char: Char, val index: Int)

/** 粗韵聚簇：[groupKey] 内置粗韵组名（非韵书韵目），[finals] 组内句末字（保持原文顺序）。 */
data class RhymeCluster(val groupKey: String, val finals: List<RhymeFinal>)

/**
 * 未完成规则单元（不可变；供上层补对 / 补篇，不消歧、不硬配）。
 * @param detail 未完成原因与处置方向（中文短句，可直接核对）。
 */
data class UnresolvedUnit(
    val kind: UnresolvedKind,
    val start: Int,
    val endExclusive: Int,
    val detail: String,
)

/**
 * 断句韵律封闭结果：全完成 / 部分完成 / 拒收 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：停顿宽度、墨色、高亮档位由后置皮肤 / 接线层按结果类型取值。
 */
sealed class ProsodyResult {

    /**
     * 全规则完成：断点、对仗配对、韵脚聚簇均已产出。
     * @param marks 断句点序列（下标单调递增，同位已去重）。
     * @param pairs 对仗双句配对序列。
     * @param rhymeClusters 粗韵聚簇；无已知同韵组时为空表，不记未完成。
     */
    data class Split(
        val marks: List<ProsoMark>,
        val pairs: List<CoupletPair>,
        val rhymeClusters: List<RhymeCluster>,
    ) : ProsodyResult()

    /**
     * 部分完成：断点已交出，但有规则未能闭环（单边骈句、韵脚稀疏）。
     * @param unresolved 未完成规则单元序列（类别 + 区间 + 原因）。
     * @param reason 未完成原因汇总（中文短句，可直接核对）。
     */
    data class PartialSplit(
        val marks: List<ProsoMark>,
        val unresolved: List<UnresolvedUnit>,
        val reason: String,
    ) : ProsodyResult()

    /**
     * 拒收：字符全为标点 / 空白，没有可切分的汉字；上层须回传含正文的段落。
     */
    data class Rejected(val reason: String) : ProsodyResult()

    /**
     * 数据不足：空正文 / 纯空白；上层须先补正文，不得猜默认句读兜底。
     */
    data class InsufficientData(val reason: String) : ProsodyResult()
}
