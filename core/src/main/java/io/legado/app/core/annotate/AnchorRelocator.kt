package io.legado.app.core.annotate

/**
 * 书文本变更后批注锚点的重定位纯规则内核（纯 JVM，零平台依赖，可在纯 JVM 下单测）。
 *
 * 为什么归 core：正文被改字、章内增删、换源校订后，旧「章节 + 偏移 + 原文 + 前后文」
 * 会失配；用什么线索把批注钉回新正文是零平台依赖的规则，不读时钟 / 全局状态，不 import
 * `android.*` 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 判红）。
 *
 * 〔分工边界〕本件只出落点 + 置信度 + 命中策略；跨版失效判定归 W134 [AnnotationValidity]，
 * 批注回复线程归既有 [AnnotationThread]；持久化读写、落盘迁移、划线回显、人工找回弹窗
 * 归接线层另单。
 *
 * 〔三级定位〕1. 原文子串精确扫描，唯一命中记 [RelocationStrategy.ExactExcerpt]；
 * 2. 多处命中按前后文贴合率 + 偏移就近加权，唯一领先记 [RelocationStrategy.ContextDisambiguated]，
 *    等势并列落 [RelocationOutcome.Ambiguous]，不猜落点；
 * 3. 无原样子串时退模糊窗口（片段长度 ± 增量滑动，编辑距离阈内），记
 *    [RelocationStrategy.FuzzyWindow]；全落空则旧锚随 [RelocationOutcome.Lost] 保留并登记原因。
 *
 * 〔口径冻结〕区间 0 起始半开 `[start, end)`，与 [AnnotationAnchor] 同系；指纹只做原样
 * 逐字比对，不做繁简 / 异体归一；编辑距离自实现 Levenshtein，不引 diff 库；脏数据 / 空正文 /
 * 上下文越界 / 候选超上限 / 全失配均落显式 sealed 分支，禁 `null` 兜底、禁静默降级。
 */
object AnchorRelocator {

    /** 前后文指纹各取字符数缺省值（字）；阈值集中此处，分支内不散落魔法数。 */
    const val DEFAULT_CONTEXT_LENGTH: Int = 8

    /** 单条上下文线索最大长度（字）；超限视为脏数据显式拒入，不强行截断使用。 */
    const val MAX_CONTEXT_LENGTH: Int = 32

    /** 歧义候选上报缺省上限：同文命中数超过此值时截断上报并标「候选超上限」，防长文重复词撑爆上层列表。 */
    const val DEFAULT_MAX_CANDIDATES: Int = 16

    /** 选中原文最短有效长度（字，含本阈值才算可独立参与子串匹配的锚）；短于阈值噪声过大未采用。 */
    private const val EXCERPT_MIN_LENGTH: Int = 2

    /** 偏移就近容差（字）：候选距旧起点在此容差内才享就近加权，超出不加分。 */
    private const val OFFSET_TOLERANCE: Int = 6

    /** 原文精确命中基础分（加权后总分归一到 [0,1]）；原文在新正文原样存在即落此项。 */
    private const val WEIGHT_EXCERPT_BASE: Double = 0.5

    /** 前文贴合率权重：前文逐字贴合占总分的份额；前文线索为空时该项中性不扣分。 */
    private const val WEIGHT_CONTEXT_BEFORE: Double = 0.22

    /** 后文贴合率权重：后文逐字贴合占总分的份额；后文线索为空时该项中性不扣分。 */
    private const val WEIGHT_CONTEXT_AFTER: Double = 0.22

    /** 偏移就近权重：同章且落在 [OFFSET_TOLERANCE] 内的程度分占总分的份额。 */
    private const val WEIGHT_OFFSET_PROXIMITY: Double = 0.06

    /** 模糊窗口长度相对片段的允许增删字数上限；窗口长度 ∈ [片段长 - 增量, 片段长 + 增量]。 */
    private const val FUZZY_WINDOW_DELTA: Int = 2

    /** 模糊窗口采纳阈（Levenshtein 距离，字）：窗口与片段距离不超过此值才允许走模糊重锚。 */
    private const val FUZZY_MAX_EDIT_DISTANCE: Int = 2

    /** 并列分差阈：前两名分差小于此值视为等势并列落歧义；分差 ≥ 此值才取唯一领先者。 */
    private const val AMBIGUITY_SCORE_GAP: Double = 0.05

    /**
     * 旧批注锚点（不可变纯数据；失效 / 歧义分支原值不丢，供上层回显备查）。
     *
     * @param chapterIndex 旧章节序号（0 起始）；负数为脏数据
     * @param oldOffset 旧章内起点下标（0 起始）；负数为脏数据，就近消歧以此为距离基准
     * @param excerpt 选中原文；身份锚点，空串 / 过短属拒入
     * @param contextBefore 旧区间之前 N 字指纹；空串 = 无前文线索
     * @param contextAfter 旧区间之后 N 字指纹；空串 = 无后文线索
     */
    data class OldAnchor(
        val chapterIndex: Int,
        val oldOffset: Int,
        val excerpt: String,
        val contextBefore: String = "",
        val contextAfter: String = "",
    )

    /**
     * 修订后章节正文条目（不可变纯数据；重定位只读，不就地改动列表与正文）。
     *
     * @param chapterIndex 章节序号（0 起始）；与旧锚章序同口径比较
     * @param body 章节正文（不含标题）；精确子串、加权比对、模糊窗口都在这份正文上做
     */
    data class RevisedChapter(
        val chapterIndex: Int,
        val body: String,
    )

    /**
     * 新正文落点（章节 + 半开区间 `[start, end)` + 置信度）。
     *
     * @param confidence 置信度 [0.0, 1.0]：越高身份越稳；精确命中最高，模糊窗口最低
     */
    data class RelocatedSpot(
        val chapterIndex: Int,
        val start: Int,
        val end: Int,
        val confidence: Double,
    )

    /** 候选落点（落点 + 加权分 + 命中策略）；歧义态保留全部候选交人工核对。 */
    data class RelocationCandidate(
        val spot: RelocatedSpot,
        val score: Double,
        val strategy: RelocationStrategy,
    )

    /** 重定位口径：原文唯一精确命中 / 多处命中上下文加权消歧 / 模糊窗口近似命中。 */
    enum class RelocationStrategy {
        /** 选中原文在新正文唯一子串命中（最稳落点，非近似）。 */
        ExactExcerpt,

        /** 原文多处命中，前后文贴合 + 偏移就近加权后唯一领先。 */
        ContextDisambiguated,

        /** 原文已无原样子串，片段长度 ± 增量内滑动窗口在编辑距离阈内近似命中。 */
        FuzzyWindow,
    }

    /**
     * 重定位封闭结果：已重锚 / 歧义 / 未定位 / 数据不足 四态互斥，全部可空判断在类型层显式
     * 表达，禁 `null`。
     */
    sealed interface RelocationOutcome {

        /**
         * 已重锚：旧锚在新正文找到唯一可靠落点。
         *
         * @param strategy 命中口径：精确原文 / 上下文消歧 / 模糊窗口
         */
        data class Relocated(
            val anchor: RelocatedSpot,
            val strategy: RelocationStrategy,
        ) : RelocationOutcome

        /**
         * 歧义：多处候选等势并列或超上限；内核不替用户猜落点。
         *
         * @param anchor 排序第一的领先落点（供上层预览；最终选择交人工核对）
         * @param candidates 候选（得分降序 → 章序升序 → 位置升序；超上限为截断后的前 [maxCandidates] 条）
         */
        data class Ambiguous(
            val anchor: RelocatedSpot,
            val candidates: List<RelocationCandidate>,
            val reason: String,
        ) : RelocationOutcome

        /** 未定位：原文与模糊窗口均未命中；旧锚原值完整保留备查，不静默丢批注。 */
        data class Lost(
            val anchor: OldAnchor,
            val reason: String,
        ) : RelocationOutcome

        /** 数据不足 / 输入拒入：脏锚、原文空 / 过短、正文空、上下文越界、上限非正；待补齐可重试。 */
        data class InsufficientData(
            val reason: String,
        ) : RelocationOutcome
    }

    /**
     * 单条批注锚点重定位入口：按「输入校验 → 原文精确扫描 → 多处加权消歧 → 模糊窗口回退 →
     * 全失配未定位」顺序出封闭结果。
     *
     * 校验顺序：旧锚脏数据 → 原文空 / 过短 → 上下文越界 → 新正文空 → 候选上限闸。本函数纯：
     * 不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果一致（确定性）。
     *
     * @param anchor 旧批注锚点（原值在未定位分支保留）
     * @param newChapters 修订后章节正文列表；空表 / 全空正文落 [RelocationOutcome.InsufficientData]
     * @param contextLength 前后文各取字符数；缺省 [DEFAULT_CONTEXT_LENGTH]；≤ 0 落拒入分支
     * @param maxCandidates 歧义候选上报上限；≤ 0 落拒入分支，命中数超限落截断歧义
     */
    fun relocate(
        anchor: OldAnchor,
        newChapters: List<RevisedChapter>,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH,
        maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    ): RelocationOutcome {
        validate(anchor, newChapters, contextLength, maxCandidates)?.let { return it }

        val exact = findExact(anchor.excerpt, newChapters)
        if (exact.isNotEmpty()) {
            return resolveExact(anchor, newChapters, exact, maxCandidates)
        }

        val fuzzy = findFuzzy(anchor, newChapters)
        if (fuzzy.isEmpty()) {
            return RelocationOutcome.Lost(
                anchor = anchor,
                reason = "选中原文「${anchor.excerpt}」在新正文既无原样子串，前后文模糊窗口亦未命中" +
                    "（采纳阈 $FUZZY_MAX_EDIT_DISTANCE 字），旧锚原值保留待人工找回",
            )
        }
        return resolveFuzzy(fuzzy, maxCandidates)
    }

    /** 输入校验闸：任一闸不过即返回拒入结果；`null` 表示校验通过，进入匹配分支。 */
    private fun validate(
        anchor: OldAnchor,
        newChapters: List<RevisedChapter>,
        contextLength: Int,
        maxCandidates: Int,
    ): RelocationOutcome.InsufficientData? {
        if (anchor.chapterIndex < 0 || anchor.oldOffset < 0) {
            return RelocationOutcome.InsufficientData(
                "旧锚点为空或倒置：章节序号 ${anchor.chapterIndex}、旧偏移 ${anchor.oldOffset} 含负值，记录不可用",
            )
        }
        if (anchor.excerpt.isEmpty()) {
            return RelocationOutcome.InsufficientData("选中原文为空，无锚点身份线索可重定位")
        }
        if (anchor.excerpt.length < EXCERPT_MIN_LENGTH) {
            return RelocationOutcome.InsufficientData(
                "选中原文「${anchor.excerpt}」短于 $EXCERPT_MIN_LENGTH 字，片段噪声过大未采用",
            )
        }
        if (anchor.contextBefore.length > MAX_CONTEXT_LENGTH ||
            anchor.contextAfter.length > MAX_CONTEXT_LENGTH
        ) {
            return RelocationOutcome.InsufficientData(
                "上下文长度越界：前文 ${anchor.contextBefore.length} 字 / 后文 ${anchor.contextAfter.length} 字，" +
                    "超上限 $MAX_CONTEXT_LENGTH 字，记录不可信",
            )
        }
        if (newChapters.isEmpty()) {
            return RelocationOutcome.InsufficientData("修订后章节列表为空，无新正文可重定位批注锚点")
        }
        if (newChapters.all { it.body.isEmpty() }) {
            return RelocationOutcome.InsufficientData("修订后全部章节正文为空，原文与模糊窗口均无落点")
        }
        if (contextLength <= 0) {
            return RelocationOutcome.InsufficientData("上下文取字数 $contextLength ≤ 0，指纹通道不可用")
        }
        if (maxCandidates <= 0) {
            return RelocationOutcome.InsufficientData("候选上报上限 $maxCandidates ≤ 0，歧义分支不可用")
        }
        return null
    }

    /** 原文子串全章扫描：返回全部原样出现位置，顺序按章节序号、出现位置升序（确定性排序）。 */
    private fun findExact(excerpt: String, chapters: List<RevisedChapter>): List<TextOccurrence> {
        val out = mutableListOf<TextOccurrence>()
        chapters.forEach { chapter ->
            var cursor = chapter.body.indexOf(excerpt)
            while (cursor >= 0) {
                out += TextOccurrence(
                    chapterIndex = chapter.chapterIndex,
                    start = cursor,
                    end = cursor + excerpt.length,
                )
                cursor = chapter.body.indexOf(excerpt, cursor + 1)
            }
        }
        return out
    }

    /** 精确命中消歧：唯一命中重锚；多处加权排序后超上限截断歧义、等势并列歧义、唯一领先消歧重锚。 */
    private fun resolveExact(
        anchor: OldAnchor,
        chapters: List<RevisedChapter>,
        occurrences: List<TextOccurrence>,
        maxCandidates: Int,
    ): RelocationOutcome {
        val scored = occurrences.map { occ ->
            val body = chapters.first { it.chapterIndex == occ.chapterIndex }.body
            val score = scoreExact(anchor, body, occ.chapterIndex, occ.start, occ.end)
            RelocationCandidate(
                spot = RelocatedSpot(
                    chapterIndex = occ.chapterIndex,
                    start = occ.start,
                    end = occ.end,
                    confidence = score,
                ),
                score = score,
                strategy = RelocationStrategy.ExactExcerpt,
            )
        }.sortedWith(CANDIDATE_ORDER)

        if (scored.size > maxCandidates) {
            val truncated = scored.take(maxCandidates)
            return RelocationOutcome.Ambiguous(
                anchor = truncated.first().spot,
                candidates = truncated,
                reason = "同文候选 ${scored.size} 处超上限 $maxCandidates，截断上报交人工核对",
            )
        }
        if (scored.size == 1) {
            val only = scored.single()
            return RelocationOutcome.Relocated(anchor = only.spot, strategy = only.strategy)
        }

        val top = scored.first()
        val second = scored[1]
        if (top.score - second.score < AMBIGUITY_SCORE_GAP) {
            return RelocationOutcome.Ambiguous(
                anchor = top.spot,
                candidates = scored,
                reason = "多处同文候选加权分差小于并列阈 $AMBIGUITY_SCORE_GAP，等势并列无法消歧",
            )
        }
        return RelocationOutcome.Relocated(
            anchor = top.spot,
            strategy = RelocationStrategy.ContextDisambiguated,
        )
    }

    /** 精确候选加权：原文基础分 + 前后文贴合率 × 权重 + 同章就近分；空线索跳过不加分。 */
    private fun scoreExact(
        anchor: OldAnchor,
        body: String,
        chapterIndex: Int,
        start: Int,
        end: Int,
    ): Double {
        var score = WEIGHT_EXCERPT_BASE
        if (anchor.contextBefore.isNotEmpty()) {
            score += contextMatchRatio(body, start, anchor.contextBefore, before = true) * WEIGHT_CONTEXT_BEFORE
        }
        if (anchor.contextAfter.isNotEmpty()) {
            score += contextMatchRatio(body, end, anchor.contextAfter, before = false) * WEIGHT_CONTEXT_AFTER
        }
        score += proximityBonus(anchor, chapterIndex, start)
        return score.coerceIn(0.0, 1.0)
    }

    /** 上下文贴合率：旧指纹与切点同侧逐字比对，贴近首尾按可用长度截断；返回命中比例 [0.0,1.0]。 */
    private fun contextMatchRatio(
        body: String,
        edge: Int,
        fingerprint: String,
        before: Boolean,
    ): Double {
        if (fingerprint.isEmpty()) return 1.0
        val avail = if (before) {
            edge.coerceAtMost(fingerprint.length)
        } else {
            (body.length - edge).coerceAtMost(fingerprint.length)
        }
        if (avail == 0) return 0.0
        val bodySide = if (before) {
            body.substring(edge - avail, edge)
        } else {
            body.substring(edge, edge + avail)
        }
        val oldSide = if (before) {
            fingerprint.substring(fingerprint.length - avail)
        } else {
            fingerprint.substring(0, avail)
        }
        val matched = bodySide.indices.count { bodySide[it] == oldSide[it] }
        return matched.toDouble() / fingerprint.length
    }

    /** 同章就近分：候选与旧锚同章且起点落在偏移容差内，按贴近旧起点的程度给分；跨章 / 超容差给 0。 */
    private fun proximityBonus(anchor: OldAnchor, chapterIndex: Int, start: Int): Double {
        if (chapterIndex != anchor.chapterIndex) return 0.0
        val distance = kotlin.math.abs(start - anchor.oldOffset)
        if (distance > OFFSET_TOLERANCE) return 0.0
        val closeness = 1.0 - distance.toDouble() / OFFSET_TOLERANCE
        return closeness * WEIGHT_OFFSET_PROXIMITY
    }

    /** 模糊扫描：每章在片段长度 ± [FUZZY_WINDOW_DELTA] 内滑动取编辑距离最小窗口，仅保留 ≤ 阈者。 */
    private fun findFuzzy(
        anchor: OldAnchor,
        chapters: List<RevisedChapter>,
    ): List<RelocationCandidate> {
        val out = mutableListOf<RelocationCandidate>()
        chapters.forEach { chapter ->
            bestFuzzyWindow(chapter.body, anchor, chapter.chapterIndex)?.let { out += it }
        }
        return out
    }

    /** 单章最佳模糊窗口：滑动取距离最小片段，超阈返回 `null`；置信度按改动幅度 + 上下文贴合折算。 */
    private fun bestFuzzyWindow(
        body: String,
        anchor: OldAnchor,
        chapterIndex: Int,
    ): RelocationCandidate? {
        var bestStart = -1
        var bestEnd = -1
        var bestDist = Int.MAX_VALUE
        val minLen = maxOf(1, anchor.excerpt.length - FUZZY_WINDOW_DELTA)
        val maxLen = minOf(body.length, anchor.excerpt.length + FUZZY_WINDOW_DELTA)
        for (start in 0 until body.length) {
            for (len in minLen..maxLen) {
                if (start + len > body.length) break
                val window = body.substring(start, start + len)
                val dist = levenshtein(anchor.excerpt, window)
                if (dist < bestDist) {
                    bestDist = dist
                    bestStart = start
                    bestEnd = start + len
                }
            }
        }
        if (bestStart < 0 || bestDist > FUZZY_MAX_EDIT_DISTANCE) return null

        val contextParts = mutableListOf<Double>()
        if (anchor.contextBefore.isNotEmpty()) {
            contextParts += contextMatchRatio(body, bestStart, anchor.contextBefore, before = true)
        }
        if (anchor.contextAfter.isNotEmpty()) {
            contextParts += contextMatchRatio(body, bestEnd, anchor.contextAfter, before = false)
        }
        val driftFactor = 1.0 - bestDist.toDouble() / (FUZZY_MAX_EDIT_DISTANCE + 1)
        val contextFactor = if (contextParts.isEmpty()) 0.5 else contextParts.average()
        val confidence = (driftFactor * 0.6 + contextFactor * 0.4).coerceIn(0.0, 1.0)
        return RelocationCandidate(
            spot = RelocatedSpot(
                chapterIndex = chapterIndex,
                start = bestStart,
                end = bestEnd,
                confidence = confidence,
            ),
            score = confidence,
            strategy = RelocationStrategy.FuzzyWindow,
        )
    }

    /** 模糊命中消歧：唯一领先者重锚；等势并列 / 跨章并列落歧义；候选超上限截断上报。 */
    private fun resolveFuzzy(
        hits: List<RelocationCandidate>,
        maxCandidates: Int,
    ): RelocationOutcome {
        val scored = hits.sortedWith(CANDIDATE_ORDER)
        if (scored.size > maxCandidates) {
            val truncated = scored.take(maxCandidates)
            return RelocationOutcome.Ambiguous(
                anchor = truncated.first().spot,
                candidates = truncated,
                reason = "模糊候选 ${scored.size} 处超上限 $maxCandidates，截断上报交人工核对",
            )
        }
        if (scored.size == 1) {
            val only = scored.single()
            return RelocationOutcome.Relocated(anchor = only.spot, strategy = only.strategy)
        }
        val top = scored.first()
        val second = scored[1]
        if (top.score - second.score < AMBIGUITY_SCORE_GAP) {
            return RelocationOutcome.Ambiguous(
                anchor = top.spot,
                candidates = scored,
                reason = "模糊窗口多处命中且置信度并列，无法就近消歧（采纳阈 $FUZZY_MAX_EDIT_DISTANCE 字）",
            )
        }
        return RelocationOutcome.Relocated(anchor = top.spot, strategy = top.strategy)
    }

    /** Levenshtein 编辑距离（两行动态规划，纯函数，不引外部 diff 依赖）；全等短路，返回非负整数。 */
    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    /** 候选确定性排序：得分降序 → 章节序号升序 → 起点升序；同输入同序，供歧义分支稳定列候选。 */
    private val CANDIDATE_ORDER: Comparator<RelocationCandidate> = compareBy(
        { -it.score },
        { it.spot.chapterIndex },
        { it.spot.start },
    )

    /** 原文出现位置中间记录：章节 + 半开区间；加权前的裸定位结果。 */
    private data class TextOccurrence(
        val chapterIndex: Int,
        val start: Int,
        val end: Int,
    )
}
