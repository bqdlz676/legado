package io.legado.app.core.recommend

import kotlin.math.pow

/**
 * 书库「下一本读什么」候选打分与去重（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：挑 Top-N 续读 / 续作建议是零平台依赖的排序规则，可纯 JVM 单测；不持有
 * `Paint`、不读系统时钟、不读全局状态，不 import `android.*`、`androidx.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。入库、画像
 * 采集、网络取书归接线层，本件只对已摘出的候选与画像出封闭排序结论。
 *
 * 〔口径冻结〕
 * - 纯函数、确定性：同入参两次调用逐字段一致；时间只从 [suggest] 的 `now` 入参取，不读
 *   `System.currentTimeMillis`、不碰网络、不改入参。
 * - 打分维度：同作者加权、同标签加权、系列续作优先、未读完续读、已弃强降权、久未打开指数
 *   衰减；画像三项全空为冷启动，作者 / 标签 / 系列信号归零，只留续读与近期打开基线。
 * - 权重阈值集中在常量区，分支内不散落魔法数；规格切片无推荐打分条文，取值全部兜底 + 理由，
 *   逐条见随件报告。
 * - 残缺 / 非法输入（空池、id 空白或重复、进度越界、全已读完、全已弃、画像为空）一律落封闭
 *   [SuggestOutcome] 分支；禁 `null` 兜底、禁静默降级、禁空白态、禁抛异常。
 */
object NextReadSuggester {

    /** 默认返回条数：入参 `topN` 非法（≤0）时回退到本值。兜底：书架首屏建议位一档容量。 */
    const val DEFAULT_TOP_N: Int = 10

    /** 同作者命中加分。兜底：作者口味是最强长期信号，权重高于单标签；18.0 位于加分档上限内。 */
    const val AUTHOR_MATCH_BONUS: Double = 18.0

    /** 单个命中标签的基础分，再乘画像标签权重（夹紧到 0..1）。兜底：标签信号弱于作者，逐标签累加。 */
    const val TAG_MATCH_PER_WEIGHT: Double = 12.0

    /** 标签累加总分上限。兜底：防止一本书挂十几个标签把标签分堆成绝对主导，压过作者与续读信号。 */
    const val TAG_MATCH_CAP: Double = 20.0

    /** 判定为同系列「下一卷」时的续作加分。兜底：系列连续性是强预期，但弱于在读续读。 */
    const val SERIES_CONTINUATION_BONUS: Double = 10.0

    /** 有系列名但卷序缺失 / 无法判定续作时的小额归属加分。兜底：系列归属本身是弱信号，只给提示分。 */
    const val SERIES_NAME_PRESENT_BONUS: Double = 2.0

    /** 未读完且读到一半以上的续读基础加分；再按进度线性折半加权（见 [CONTINUE_PROGRESS_RATIO]）。 */
    const val CONTINUE_READING_BONUS: Double = 14.0

    /** 续读加分中进度所占比例：基础分占另一半，避免刚翻两页的书与快读完的书同分。兜底取值。 */
    const val CONTINUE_PROGRESS_RATIO: Double = 0.5

    /** 已弃候选的强降权分（负分）。兜底：弃书代表用户主动放弃，不进常规推荐序尾仍留可召回明细。 */
    const val ABANDONED_PENALTY: Double = -30.0

    /** 近期刚读完列表命中的重复推荐降权分（负分）。兜底：刚合上书短期内不再推同一本。 */
    const val RECENT_FINISHED_PENALTY: Double = -12.0

    /** 近期打开衰减的满分（最近打开）。兜底：新鲜度是辅助信号，分值低于作者 / 续读主信号。 */
    const val DECAY_MAX_BONUS: Double = 8.0

    /** 新鲜度半衰期（天）：距上次打开每过半个半衰期，新鲜分折半。兜底 14 天为两周阅读周期。 */
    const val DECAY_HALF_LIFE_DAYS: Long = 14

    /** 从未打开（`lastOpenedAt <= 0`）的中性基础分。兜底：新书不罚分，给可被其他信号抬升的起点。 */
    const val NEVER_OPENED_BONUS: Double = 1.0

    /** 一天的毫秒数；衰减天数换算用，集中一处避免散落字面量。 */
    private const val DAY_MS: Long = 86_400_000L

    /**
     * 候选项（不可变纯数据；打分函数只读它，不就地改字段）。
     *
     * @param id 稳定书标识；空白判非法，重复 id 保留首次出现、后续副本记入重复清单。
     * @param title 书名（仅留痕与理由文案，不参与打分）。
     * @param author 作者；与画像偏好作者归一化（去空白 + 小写）后比较。
     * @param tags 标签集合；与画像偏好标签归一化后取交集。
     * @param seriesName 系列名；`null` / 空白视为无系列。
     * @param seriesVolume 卷序；`null` 为卷序缺失，只享归属小额分，不判续作。
     * @param wordCount 页数 / 字数；≤0 视为未知。本版暂不进打分（缺可靠长度口径，避免与进度重复计权）。
     * @param progress 阅读进度 0..1；越界夹紧到区间并登记，不拒绝候选。
     * @param lastOpenedAt 最近打开时刻（毫秒 epoch）；≤0 视为从未打开；晚于 `now` 按偏斜归零。
     * @param finished 是否已读完；已读完直接剔除。
     * @param abandoned 是否已弃；不剔除，强降权留池，全弃时出 [SuggestOutcome.AllAbandoned]。
     * @param hasCover 封面有无；本版暂不进打分（书架口径「书名就是封面」，缺封面不罚分）。
     */
    data class BookCandidate(
        val id: String,
        val title: String,
        val author: String,
        val tags: Set<String>,
        val seriesName: String?,
        val seriesVolume: Int?,
        val wordCount: Long,
        val progress: Double,
        val lastOpenedAt: Long,
        val finished: Boolean,
        val abandoned: Boolean,
        val hasCover: Boolean,
    )

    /**
     * 用户口味画像（不可变纯数据）。三项全空即冷启动。
     *
     * @param preferredAuthors 偏好作者集合；归一化后比对。
     * @param preferredTags 偏好标签 -> 权重（建议 0..1）；越界权重夹紧到 0..1，不抛异常。
     * @param recentlyFinishedIds 近期读完列表；命中即按重复推荐降权 / 剔除处理。
     */    data class TasteProfile(
        val preferredAuthors: Set<String>,
        val preferredTags: Map<String, Double>,
        val recentlyFinishedIds: List<String>,
    )

    /**
     * 分项得分留痕：逐项回源总分由哪些维度堆成，不只看黑盒总分。字段依次为作者 / 标签 / 系列 /
     * 续读 / 已弃降权 / 近期衰减 / 近期读完重复降权；非命中项为 0.0。
     */
    data class ScoreBreakdown(
        val authorScore: Double,
        val tagScore: Double,
        val seriesScore: Double,
        val continueScore: Double,
        val abandonmentPenalty: Double,
        val recencyScore: Double,
        val recentFinishedPenalty: Double,
    )

    /** 理由码：本条目总分的主贡献维度；并列时按作者 > 标签 > 系列 > 续读 > 近期打开的固定优先级取。 */
    enum class ReasonCode(val label: String) {
        AUTHOR_MATCH("同作者命中"),
        TAG_MATCH("同标签命中"),
        SERIES_NEXT("系列续作"),
        CONTINUE_READING("未读完续读"),
        RECENT_OPEN("近期打开"),
        COLD_START("冷启动基线"),
        NEUTRAL("无强信号"),
    }

    /** 上榜条目：总分 + 分项明细 + 理由码 + 名次；[sourceIndex] 为入参原序号（0 起始），同分并列按它升序保稳定序。 */
    data class ScoredBook(
        val book: BookCandidate,
        val rank: Int,
        val totalScore: Double,
        val breakdown: ScoreBreakdown,
        val reasonCode: ReasonCode,
        val reasonText: String,
        val sourceIndex: Int,
    )

    /** 剔除原因封闭分支：已读完 / 近期刚读完 / 标识非法；穷尽无遗漏。 */
    sealed class RejectReason {

        /** 已读完：无续读价值，不进建议序。 */
        data object Finished : RejectReason()

        /** 近期刚读完：短期内避免重复推荐。 */
        data object RecentlyFinished : RejectReason()

        /** 标识非法：id 空白 / 纯空白，无法作为稳定键。 */
        data object InvalidId : RejectReason()
    }

    /** 被剔除条目留痕：原条目 + 原因分支 + 一句明细，供接线层回源核对剔除依据。 */
    data class RejectedCandidate(
        val book: BookCandidate,
        val reason: RejectReason,
        val detail: String,
    )

    /**
     * 建议结果封闭状态：正常出榜 / 空池 / 全已读完 / 全已弃，四态穷尽。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class SuggestOutcome {

        /** 空池：入参候选为空，或去重 / 剔非法后池中无剩余条目。 */
        data class EmptyPool(val reason: String) : SuggestOutcome()

        /** 全部已读完（含近期刚读完）：无续读价值，整版交接线层走「新书」通道。 */
        data class AllFinished(val rejected: List<RejectedCandidate>, val reason: String) : SuggestOutcome()

        /** 全部已弃：不进常规 Top-N，仅带回强降权后的低优先序明细，由接线层决定是否召回。 */
        data class AllAbandoned(val suggestions: List<ScoredBook>, val reason: String) : SuggestOutcome()

        /**
         * 正常出榜。[recommendations] Top-N 建议（名次从 1 起）；[rejected] 剔除明细；
         * [duplicatedIds] 重复 id 被丢弃的后续副本；[coldStart] 画像是否全空；
         * [clampedProgressIds] 进度越界被夹紧到 0..1 的条目 id。
         */
        data class Success(
            val recommendations: List<ScoredBook>,
            val rejected: List<RejectedCandidate>,
            val duplicatedIds: List<String>,
            val coldStart: Boolean,
            val clampedProgressIds: List<String>,
        ) : SuggestOutcome()
    }

    /** 打分期内部携带的原序号条目；不对外暴露。 */
    private data class IndexedCandidate(val book: BookCandidate, val sourceIndex: Int)

    /** 归一化后的画像：作者集合与标签权重表预先归一化，打分期不再重复清洗。 */
    private data class NormalizedProfile(
        val authors: Set<String>,
        val tags: Map<String, Double>,
        val recentlyFinished: Set<String>,
        val coldStart: Boolean,
    )

    /** 系列索引项：卷序 / 进度，用于判定「下一卷」续作关系。 */
    private data class SeriesVolume(val volume: Int?, val progress: Double, val abandoned: Boolean)

    /**
     * 对候选集合打分并出 Top-N 建议。
     *
     * 校验顺序（前置闸在前，任一闸命中即落对应封闭态，不继续往下打分）：
     * 空池 → 逐条目校验（非法 id / 重复 id / 进度夹紧 / 已读完 / 近期读完）→ 池空归态
     * → 建系列索引 → 逐条打分 → 全弃归态 → 稳定排序取 Top-N。
     *
     * @param candidates 候选书集合；顺序即原序号，0 起始。
     * @param profile 用户口味画像；三项全空走冷启动兜底。
     * @param now 当前时刻（毫秒 epoch）；新鲜度衰减只从本入参取，函数内部不读系统时钟。
     * @param topN 返回条数；≤0 回退 [DEFAULT_TOP_N]，不抛异常。
     */
    fun suggest(
        candidates: List<BookCandidate>,
        profile: TasteProfile,
        now: Long,
        topN: Int = DEFAULT_TOP_N,
    ): SuggestOutcome {
        if (candidates.isEmpty()) {
            return SuggestOutcome.EmptyPool("候选书集合为空，无可建议对象")
        }

        val normalized = normalizeProfile(profile)

        val seenIds = HashSet<String>()
        val duplicatedIds = mutableListOf<String>()
        val rejected = mutableListOf<RejectedCandidate>()
        val clampedProgressIds = mutableListOf<String>()
        val eligible = mutableListOf<IndexedCandidate>()

        for ((index, raw) in candidates.withIndex()) {
            val id = raw.id.trim()
            if (id.isEmpty()) {
                rejected.add(RejectedCandidate(raw, RejectReason.InvalidId, "id 为空或纯空白，无法作为稳定标识"))
                continue
            }
            if (!seenIds.add(id)) {
                duplicatedIds.add(id)
                continue
            }

            val safeProgress = if (raw.progress.isFinite()) raw.progress else 0.0
            val clampedProgress = safeProgress.coerceIn(0.0, 1.0)
            if (clampedProgress != raw.progress) {
                clampedProgressIds.add(id)
            }
            val book = raw.copy(id = id, progress = clampedProgress)

            when {
                book.finished -> rejected.add(
                    RejectedCandidate(book, RejectReason.Finished, "已读完，不进续读建议"),
                )
                book.id in normalized.recentlyFinished -> rejected.add(
                    RejectedCandidate(book, RejectReason.RecentlyFinished, "近期刚读完，避免短期内重复推荐"),
                )
                else -> eligible.add(IndexedCandidate(book, index))
            }
        }

        if (eligible.isEmpty()) {
            return when {
                rejected.all { it.reason is RejectReason.InvalidId } ->
                    SuggestOutcome.EmptyPool("去重 / 剔非法后候选池为空（非法标识条目：${rejected.size}）")
                else ->
                    SuggestOutcome.AllFinished(rejected, "全部候选已读完或近期刚读完，无续读价值")
            }
        }

        val seriesIndex = buildSeriesIndex(eligible)
        val scored = eligible.map { scoreOne(it, normalized, now, seriesIndex) }

        if (scored.all { it.book.abandoned }) {
            val ranked = rank(scored, topN)
            return SuggestOutcome.AllAbandoned(
                suggestions = ranked,
                reason = "全部候选已弃：仅按强降权后的低优先序返回明细，不进常规 Top-N",
            )
        }

        return SuggestOutcome.Success(
            recommendations = rank(scored, topN),
            rejected = rejected,
            duplicatedIds = duplicatedIds,
            coldStart = normalized.coldStart,
            clampedProgressIds = clampedProgressIds,
        )
    }

    /** 画像归一化：作者 / 标签去空白小写，标签权重夹紧 0..1；三项全空判冷启动。 */
    private fun normalizeProfile(profile: TasteProfile): NormalizedProfile {
        val authors = profile.preferredAuthors.map { normalizeKey(it) }.filter { it.isNotEmpty() }.toSet()
        val tags = profile.preferredTags.mapKeys { normalizeKey(it.key) }
            .filterKeys { it.isNotEmpty() }
            .mapValues { entry ->
                val w = entry.value
                if (w.isFinite()) w.coerceIn(0.0, 1.0) else 0.0
            }
        val recentlyFinished = profile.recentlyFinishedIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val coldStart = authors.isEmpty() && tags.isEmpty() && recentlyFinished.isEmpty()
        return NormalizedProfile(authors, tags, recentlyFinished, coldStart)
    }

    /** 建系列索引：同系列名归组，保留卷序与进度，供续作判定；无系列名不入索引。 */
    private fun buildSeriesIndex(items: List<IndexedCandidate>): Map<String, List<SeriesVolume>> {
        val map = HashMap<String, MutableList<SeriesVolume>>()
        for (ic in items) {
            val name = normalizeKey(ic.book.seriesName ?: continue)
            if (name.isEmpty()) continue
            map.getOrPut(name) { mutableListOf() }
                .add(SeriesVolume(ic.book.seriesVolume, ic.book.progress, ic.book.abandoned))
        }
        return map
    }

    /** 逐条打分：各分项独立算清后求和，理由码取主贡献维度。 */
    private fun scoreOne(
        entry: IndexedCandidate,
        profile: NormalizedProfile,
        now: Long,
        seriesIndex: Map<String, List<SeriesVolume>>,
    ): ScoredBook {
        val book = entry.book

        val authorScore = if (profile.authors.contains(normalizeKey(book.author))) {
            AUTHOR_MATCH_BONUS
        } else {
            0.0
        }

        var tagScore = 0.0
        for (rawTag in book.tags) {
            val key = normalizeKey(rawTag)
            val weight = profile.tags[key] ?: continue
            tagScore += TAG_MATCH_PER_WEIGHT * weight
        }
        tagScore = tagScore.coerceAtMost(TAG_MATCH_CAP)

        val continuation = isContinuation(book, seriesIndex)
        val seriesScore = when {
            continuation -> SERIES_CONTINUATION_BONUS
            !book.seriesName.isNullOrBlank() -> SERIES_NAME_PRESENT_BONUS
            else -> 0.0
        }

        val continueScore = if (!book.finished && book.progress > 0.0 && book.progress < 1.0) {
            CONTINUE_READING_BONUS * (1.0 - CONTINUE_PROGRESS_RATIO + CONTINUE_PROGRESS_RATIO * book.progress)
        } else {
            0.0
        }

        val abandonmentPenalty = if (book.abandoned) ABANDONED_PENALTY else 0.0

        val recencyScore = when {
            book.lastOpenedAt <= 0 -> NEVER_OPENED_BONUS
            else -> {
                val skewSafe = (now - book.lastOpenedAt).coerceAtLeast(0L)
                val days = skewSafe / DAY_MS
                DECAY_MAX_BONUS * 0.5.pow(days.toDouble() / DECAY_HALF_LIFE_DAYS)
            }
        }

        val recentFinishedPenalty = if (book.id in profile.recentlyFinished) {
            RECENT_FINISHED_PENALTY
        } else {
            0.0
        }

        val breakdown = ScoreBreakdown(
            authorScore = authorScore,
            tagScore = tagScore,
            seriesScore = seriesScore,
            continueScore = continueScore,
            abandonmentPenalty = abandonmentPenalty,
            recencyScore = recencyScore,
            recentFinishedPenalty = recentFinishedPenalty,
        )
        val total = authorScore + tagScore + seriesScore + continueScore +
            abandonmentPenalty + recencyScore + recentFinishedPenalty

        val reason = pickReason(authorScore, tagScore, seriesScore, continueScore, recencyScore, profile.coldStart)
        return ScoredBook(
            book = book,
            rank = 0,
            totalScore = total,
            breakdown = breakdown,
            reasonCode = reason,
            reasonText = reason.label,
            sourceIndex = entry.sourceIndex,
        )
    }

    /**
     * 续作判定：同系列内存在卷序更小、未读完、未弃的更早卷，且本卷卷序非空；
     * 任一卷序缺失（`null`）都不判续作，只享系列归属小额分。
     */
    private fun isContinuation(book: BookCandidate, seriesIndex: Map<String, List<SeriesVolume>>): Boolean {
        val myVolume = book.seriesVolume ?: return false
        val name = normalizeKey(book.seriesName ?: return false)
        if (name.isEmpty()) return false
        val siblings = seriesIndex[name] ?: return false
        return siblings.any { other ->
            other.volume != null &&
                other.volume < myVolume &&
                other.progress < 1.0 &&
                !other.abandoned
        }
    }

    /** 理由码选择：正贡献按固定优先级取最高维；无偏好 / 续读信号时冷启动标冷启动基线，否则看新鲜度。 */
    private fun pickReason(
        authorScore: Double,
        tagScore: Double,
        seriesScore: Double,
        continueScore: Double,
        recencyScore: Double,
        coldStart: Boolean,
    ): ReasonCode = when {
        authorScore > 0.0 -> ReasonCode.AUTHOR_MATCH
        tagScore > 0.0 -> ReasonCode.TAG_MATCH
        seriesScore >= SERIES_CONTINUATION_BONUS -> ReasonCode.SERIES_NEXT
        continueScore > 0.0 -> ReasonCode.CONTINUE_READING
        coldStart -> ReasonCode.COLD_START
        recencyScore > 0.0 -> ReasonCode.RECENT_OPEN
        else -> ReasonCode.NEUTRAL
    }

    /** 稳定排序：总分降序；同分并列按入参原序号升序、再按 id 字典序升序；stdlib 排序稳定，原序号兜底保同输入同输出。 */
    private fun rank(scored: List<ScoredBook>, topN: Int): List<ScoredBook> {
        val n = if (topN > 0) topN else DEFAULT_TOP_N
        val comparator = compareByDescending<ScoredBook> { it.totalScore }
            .thenBy { it.sourceIndex }
            .thenBy { it.book.id }
        val sorted = scored.sortedWith(comparator)
        return sorted.take(n).mapIndexed { position, item -> item.copy(rank = position + 1) }
    }

    /** 归一化键：去首尾空白 + 转小写；中文不受小写影响，空白 / 全角差异不做进一步折叠。 */
    private fun normalizeKey(raw: String): String = raw.trim().lowercase()
}
