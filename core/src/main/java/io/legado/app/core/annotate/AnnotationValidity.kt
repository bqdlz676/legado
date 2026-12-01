package io.legado.app.core.annotate

/**
 * 批注随正文修订后的有效性判定纯规则内核（纯 JVM，零平台依赖，可在纯 JVM 下单测）。
 *
 * 为什么归 core：正文换版 / 校订 / 段内增删之后，旧批注的锚文本处于「仍在、被微改、
 * 被搬走、被整段删掉、多处同文消歧不了」哪一种处境，是给定旧锚点与新章节正文后的
 * 纯规则判定；不读时钟、不读全局状态、不持有视图状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。批注
 * 持久化读写、失效提醒弹窗、划线回显归接线层，本件只对纯数据出「有效性 + 处置结论」。
 *
 * 〔与 W63 锚定、W112 跨版定位的分工〕
 * - W63 [AnnotationAnchor]：在新旧片段之间做三级锚定（精确区间 → 片段 / 指纹唯一 →
 *   多命中就近），输出落点区间与命中口径；它回答「批注钉到新正文哪个区间」。
 * - W112 [io.legado.app.core.compute.CrossVersionLocator]：跨书源版本把阅读进度
 *   （章 + 章内偏移）映射到新版位置，服务「上次读到哪」的进度记忆。
 * - 本件：只判旧批注在修订后的**有效性处境**并出处置结论——原样有效、微改可自动
 *   重锚（附改动幅度）、跨章移动、整段删除失效、同文多解歧义；不做阅读进度映射、
 *   不维护目录索引、不抓取前后文指纹。采纳本件结论后，具体落点区间由 W63 锚定链路
 *   复核落定；进度换算另归 W112，三件互不持有对方状态。
 *
 * 〔口径冻结〕
 * - 锚文本为批注覆盖的原文片段；区间为 0 起始半开 `[start, end)`，与 W63 同口径。
 * - 改动幅度 `drift` 为旧锚文本与新落点窗口之间的 Levenshtein 编辑距离（非负整数），
 *   越大越该提示用户人工核对；距离 ≤ [DEFAULT_EDIT_DISTANCE_THRESHOLD] 才允许自动重锚。
 * - 同章多处同文：按距旧章内起点的偏移就近取；唯一最近者有效，等距并列落歧义，不猜
 *   默认位置。跨章候选按章序距离优先、章内偏移次之取最近；并列同样落歧义。
 * - 边界全部显式封闭：锚文本为空、新正文为空、编辑距离阈 ≤ 0、候选上限 ≤ 0、旧章
 *   序号越界（新旧章数不匹配）、候选数超上限，均落 [ValidityVerdict.Rejected] 或
 *   [ValidityVerdict.Ambiguous]，禁 `null` 兜底、禁静默降级、禁空白态。
 */
object AnnotationValidity {

    /**
     * 微改采纳阈（字，Levenshtein 距离）：旧锚文本与新窗口的编辑距离不超过此值，才允许
     * 判「可自动重锚」；超出即视为被改写 / 删除，走失效或歧义分支。
     *
     * 依据：批注片段多为短引文，1–2 字的校订（异体字、标点、衍脱）不应丢批注；改动
     * 更多则身份不可靠，须交人工核对。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val DEFAULT_EDIT_DISTANCE_THRESHOLD: Int = 2

    /** 歧义候选上报上限：同文命中数超过此值时截断上报并标「候选超上限」，避免长文重复词撑爆上层列表。 */
    const val DEFAULT_MAX_CANDIDATES: Int = 16

    /**
     * 旧批注锚点（不可变纯数据；失效分支原值不丢，供上层回显「原文 + 原因」备查）。
     *
     * @param chapterIndex 批注保存时所在章节序号（0 起始）；越界由入口校验分支判脏
     * @param oldOffset 批注在旧章内的起点下标（0 起始）；同章就近消歧以此为距离基准
     * @param excerpt 锚文本：批注覆盖的原文片段；身份线索，空串属输入拒入
     */
    data class AnchorRef(
        val chapterIndex: Int,
        val oldOffset: Int,
        val excerpt: String,
    )

    /**
     * 修订后章节正文条目（不可变纯数据；判定函数只读它，不就地改动章节列表与正文）。
     *
     * @param chapterIndex 章节序号（0 起始）；与锚点旧章序号同口径比较
     * @param body 章节正文（不含标题）；精确子串与近似窗口比对都在这份正文上做
     */
    data class RevisedChapter(
        val chapterIndex: Int,
        val body: String,
    )

    /**
     * 新正文中的落点（章节序号 + 半开区间 `[start, end)`）；歧义态原样保留候选列表。
     *
     * @param chapterIndex 落点所在章节序号
     * @param start 区间起点下标（含）
     * @param end 区间终点下标（不含）
     */
    data class AnchorSpot(
        val chapterIndex: Int,
        val start: Int,
        val end: Int,
    ) {
        /** 区间长度（字）；近似窗口长度可随增删改动，故不假定与锚文本等长。 */
        val length: Int get() = end - start
    }

    /**
     * 有效性封闭结果：处置五态互斥，外加输入拒入态；全部可空判断在类型层显式表达，禁 `null`。
     */
    sealed interface ValidityVerdict {

        /**
         * 有效：锚文本在新正文中原样存在，同章就近唯一命中，批注无需挪动身份。
         *
         * @param anchor 新正文落点（章节 + 区间）
         */
        data class Valid(val anchor: AnchorSpot) : ValidityVerdict

        /**
         * 可自动重锚：锚文本被微改（编辑距离在阈内），在同章找到近似落点；改动幅度随结果
         * 上报，上层可据此决定是否提示用户核对。
         *
         * @param anchor 新正文近似落点
         * @param drift 改动幅度：旧锚文本与落点窗口的 Levenshtein 距离（非负，≤ 采纳阈）
         */
        data class Reanchored(val anchor: AnchorSpot, val drift: Int) : ValidityVerdict

        /**
         * 跨章移动：锚文本（原样或近似）只在别的章节命中，批注身份随章节迁走。
         *
         * @param anchor 新章节落点
         * @param fromChapter 批注保存时的旧章序号；供上层展示「由第 N 章迁至第 M 章」
         */
        data class Moved(val anchor: AnchorSpot, val fromChapter: Int) : ValidityVerdict

        /**
         * 失效：锚文本被整段删除或改写超出采纳阈，新正文无可靠落点；旧锚点原值完整保留
         * 备查，不静默丢批注。
         *
         * @param anchor 旧锚点原值（章节 / 旧偏移 / 锚文本原文，不丢）
         * @param reason 失效原因（中文短句，可直接展示给用户核对）
         */
        data class Orphaned(val anchor: AnchorRef, val reason: String) : ValidityVerdict

        /**
         * 歧义：同文多解等距并列、跨章并列，或候选数超上限；内核不替用户猜落点，全部
         * 候选列交上层人工核对。
         *
         * @param candidates 候选落点（按章序号、出现位置升序；超上限时为截断后的前 [maxCandidates] 条）
         * @param reason 歧义原因（中文短句，含等距并列 / 候选超上限口径）
         */
        data class Ambiguous(val candidates: List<AnchorSpot>, val reason: String) : ValidityVerdict

        /**
         * 输入拒入：锚文本为空、新正文为空、采纳阈 ≤ 0、候选上限 ≤ 0、旧章序号越界（新旧
         * 章数不匹配）；属脏数据 / 配置错误，不解释为「批注已失效」，待数据补齐后可重试。
         *
         * @param reason 拒入原因（中文短句）
         */
        data class Rejected(val reason: String) : ValidityVerdict
    }

    /**
     * 单条批注有效性判定入口：按「输入校验 → 精确子串命中 → 同章就近 / 跨章就近 →
     * 近似窗口重锚 → 整段删除失效」顺序出封闭结果。
     *
     * 校验顺序：锚文本空 → 新正文空 → 采纳阈闸 → 候选上限闸 → 旧章序号越界闸。本函数
     * 纯：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果一致。
     *
     * @param anchor 旧批注锚点（原值在失效分支保留）
     * @param newChapters 修订后章节正文列表；空表 / 全空正文落 [ValidityVerdict.Rejected]
     * @param editDistanceThreshold 微改采纳阈（Levenshtein 距离，字）；≤ 0 落拒入分支
     * @param maxCandidates 歧义候选上报上限；≤ 0 落拒入分支，命中数超限落截断歧义
     */
    fun assess(
        anchor: AnchorRef,
        newChapters: List<RevisedChapter>,
        editDistanceThreshold: Int = DEFAULT_EDIT_DISTANCE_THRESHOLD,
        maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    ): ValidityVerdict {
        validate(anchor, newChapters, editDistanceThreshold, maxCandidates)?.let { return it }

        val exact = findExact(anchor.excerpt, newChapters)
        if (exact.isNotEmpty()) {
            // 候选超上限：不进就近消歧，先截断列候选并标歧义，防长文重复词撑爆上层列表。
            if (exact.size > maxCandidates) {
                return ValidityVerdict.Ambiguous(
                    candidates = exact.take(maxCandidates),
                    reason = "同文候选 ${exact.size} 处超上限 $maxCandidates，截断上报交人工核对",
                )
            }
            return resolveExact(anchor, exact)
        }

        val approximate = findApproximate(anchor.excerpt, newChapters, editDistanceThreshold)
        if (approximate.isEmpty()) {
            return ValidityVerdict.Orphaned(
                anchor = anchor,
                reason = "锚文本「${anchor.excerpt}」已被整段删除或改写超出采纳阈 " +
                    "$editDistanceThreshold 字，新正文无可靠落点，原值保留备查",
            )
        }
        return resolveApproximate(anchor, approximate, editDistanceThreshold)
    }

    /**
     * 输入校验闸：空锚文本 / 空正文 / 阈值非正 / 上限非正 / 旧章越界均显式返回拒入结果。
     * 返回 `null` 表示校验通过；任一闸不过即直接终结，不再进入匹配分支。
     */
    private fun validate(
        anchor: AnchorRef,
        newChapters: List<RevisedChapter>,
        editDistanceThreshold: Int,
        maxCandidates: Int,
    ): ValidityVerdict.Rejected? {
        if (anchor.excerpt.isEmpty()) {
            return ValidityVerdict.Rejected("锚文本为空，无身份线索可判定批注有效性")
        }
        if (newChapters.isEmpty()) {
            return ValidityVerdict.Rejected("修订后章节列表为空，无新正文可比对批注处境")
        }
        if (newChapters.all { it.body.isEmpty() }) {
            return ValidityVerdict.Rejected("修订后全部章节正文为空，锚文本与近似窗口均无落点")
        }
        if (editDistanceThreshold <= 0) {
            return ValidityVerdict.Rejected(
                "编辑距离采纳阈 $editDistanceThreshold ≤ 0，微改通道不可用",
            )
        }
        if (maxCandidates <= 0) {
            return ValidityVerdict.Rejected("候选上报上限 $maxCandidates ≤ 0，歧义分支不可用")
        }
        if (anchor.chapterIndex < 0 || anchor.chapterIndex >= newChapters.size) {
            return ValidityVerdict.Rejected(
                "旧章序号 ${anchor.chapterIndex} 越界：新旧章数不匹配（新正文共 ${newChapters.size} 章）",
            )
        }
        return null
    }

    /** 精确子串全章扫描：返回全部原样出现位置，顺序按章序号、出现位置升序（确定性排序）。 */
    private fun findExact(excerpt: String, chapters: List<RevisedChapter>): List<AnchorSpot> {
        val out = mutableListOf<AnchorSpot>()
        chapters.forEach { chapter ->
            var cursor = chapter.body.indexOf(excerpt)
            while (cursor >= 0) {
                out += AnchorSpot(
                    chapterIndex = chapter.chapterIndex,
                    start = cursor,
                    end = cursor + excerpt.length,
                )
                cursor = chapter.body.indexOf(excerpt, cursor + 1)
            }
        }
        return out
    }

    /**
     * 精确命中消歧：同章候选优先，按距旧偏移就近；唯一最近者 [Valid]，等距并列 [Ambiguous]。
     * 同章无候选时，跨章候选按章序距离优先、偏移距离次之取最近；唯一最近者 [Moved]，
     * 并列 [Ambiguous]。
     */
    private fun resolveExact(anchor: AnchorRef, spots: List<AnchorSpot>): ValidityVerdict {
        val sameChapter = spots.filter { it.chapterIndex == anchor.chapterIndex }
        if (sameChapter.isNotEmpty()) {
            val nearest = nearestByOffset(sameChapter, anchor.oldOffset)
            if (nearest.tied.size == 1) {
                return ValidityVerdict.Valid(nearest.winner)
            }
            return ValidityVerdict.Ambiguous(
                candidates = nearest.tied,
                reason = "同章多处同文且距旧偏移等距并列，无法就近消歧",
            )
        }
        val nearest = nearestAcrossChapters(spots, anchor)
        if (nearest.tied.size == 1) {
            return ValidityVerdict.Moved(anchor = nearest.winner, fromChapter = anchor.chapterIndex)
        }
        return ValidityVerdict.Ambiguous(
            candidates = nearest.tied,
            reason = "锚文本仅见于其他章节且跨章落点等距并列，无法消歧",
        )
    }

    /**
     * 近似命中扫描：每章取编辑距离最小的窗口；仅保留距离 ≤ 采纳阈者。窗口长度在
     * `锚文本长度 ± 阈` 区间内滑动，覆盖插入 / 删除造成的长度差。
     */
    private fun findApproximate(
        excerpt: String,
        chapters: List<RevisedChapter>,
        threshold: Int,
    ): List<ApproxHit> {
        val out = mutableListOf<ApproxHit>()
        chapters.forEach { chapter ->
            bestWindow(chapter.body, excerpt, chapter.chapterIndex, threshold)?.let { out += it }
        }
        return out
    }

    /**
     * 单章最佳近似窗口：滑动取距离最小的片段；超阈返回 `null`。每章至多一个最佳命中，
     * 章节内多解交上层由 W63 指纹通道复核，本件不在此展开二级消歧。
     */
    private fun bestWindow(
        body: String,
        excerpt: String,
        chapterIndex: Int,
        threshold: Int,
    ): ApproxHit? {
        var bestSpot: AnchorSpot? = null
        var bestDist = Int.MAX_VALUE
        val minLen = maxOf(1, excerpt.length - threshold)
        val maxLen = minOf(body.length, excerpt.length + threshold)
        for (start in 0 until body.length) {
            for (len in minLen..maxLen) {
                if (start + len > body.length) break
                val window = body.substring(start, start + len)
                val dist = levenshtein(excerpt, window)
                if (dist < bestDist) {
                    bestDist = dist
                    bestSpot = AnchorSpot(chapterIndex, start, start + len)
                }
            }
        }
        val spot = bestSpot ?: return null
        return if (bestDist <= threshold) ApproxHit(spot, bestDist) else null
    }

    /** 近似命中消歧：同章唯一最近幅度者 [Reanchored]；同章并列 / 跨章并列落 [Ambiguous]；
     *  仅跨章命中归 [Moved]（近似跨章的改动幅度不在本态展开，交 W63 锚定链路复核）。 */
    private fun resolveApproximate(
        anchor: AnchorRef,
        hits: List<ApproxHit>,
        threshold: Int,
    ): ValidityVerdict {
        val sameChapter = hits.filter { it.spot.chapterIndex == anchor.chapterIndex }
        if (sameChapter.isNotEmpty()) {
            val nearest = nearestByDrift(sameChapter)
            if (nearest.tied.size == 1) {
                return ValidityVerdict.Reanchored(anchor = nearest.winner.spot, drift = nearest.winner.drift)
            }
            return ValidityVerdict.Ambiguous(
                candidates = nearest.tied.map { it.spot },
                reason = "同章近似窗口改动幅度并列且无法就近消歧（采纳阈 $threshold 字）",
            )
        }
        val nearest = nearestAcrossChapters(hits.map { it.spot }, anchor)
        if (nearest.tied.size == 1) {
            return ValidityVerdict.Moved(anchor = nearest.winner, fromChapter = anchor.chapterIndex)
        }
        return ValidityVerdict.Ambiguous(
            candidates = nearest.tied,
            reason = "近似窗口仅见于其他章节且跨章落点等距并列，无法消歧",
        )
    }

    /** 同章就近结果：唯一最近者与并列组一并返回，调用方按并列数定 Valid 或 Ambiguous。 */
    private fun nearestByOffset(spots: List<AnchorSpot>, oldOffset: Int): Nearest {
        val distances = spots.map { kotlin.math.abs(it.start - oldOffset) }
        val min = distances.minOrNull() ?: return Nearest(spots.single(), spots)
        val tied = spots.filter { kotlin.math.abs(it.start - oldOffset) == min }
        return Nearest(tied.first(), tied)
    }

    /** 跨章就近：先比章序距离，再比章内偏移距离；并列组原样返回交歧义分支。 */
    private fun nearestAcrossChapters(spots: List<AnchorSpot>, anchor: AnchorRef): Nearest {
        val ranked = spots.sortedWith(
            compareBy(
                { kotlin.math.abs(it.chapterIndex - anchor.chapterIndex) },
                { kotlin.math.abs(it.start - anchor.oldOffset) },
            ),
        )
        val winner = ranked.first()
        val tied = ranked.filter {
            kotlin.math.abs(it.chapterIndex - anchor.chapterIndex) ==
                kotlin.math.abs(winner.chapterIndex - anchor.chapterIndex) &&
                kotlin.math.abs(it.start - anchor.oldOffset) ==
                    kotlin.math.abs(winner.start - anchor.oldOffset)
        }
        return Nearest(winner, tied)
    }

    /** 同章近似按改动幅度就近：距离最小者唯一则重锚，并列组交歧义分支。 */
    private fun nearestByDrift(hits: List<ApproxHit>): NearestHit {
        val min = hits.minOfOrNull { it.drift } ?: return NearestHit(hits.single(), hits)
        val tied = hits.filter { it.drift == min }
        return NearestHit(tied.first(), tied)
    }

    /**
     * Levenshtein 编辑距离（两行动态规划，纯函数，不引入外部依赖）。
     * 全等短路；空串距离即另一方长度；返回非负整数。
     */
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

    /** 近似命中：落点窗口 + 该窗口与锚文本的编辑距离。 */
    private data class ApproxHit(val spot: AnchorSpot, val drift: Int)

    /** 就近消歧中间结果：唯一胜者与全部并列成员。 */
    private data class Nearest(val winner: AnchorSpot, val tied: List<AnchorSpot>)

    /** 幅度就近消歧中间结果：唯一胜者与全部并列成员。 */
    private data class NearestHit(val winner: ApproxHit, val tied: List<ApproxHit>)
}
