package io.legado.app.core.recommend.coldstart

import io.legado.app.core.recommend.source.CandidateAggregator.UnifiedCandidate

/**
 * 冷启动兜底补位器：合格候选不足推荐位阈值时，按规则从候选池补位（高完成度续读 → 标签热门 →
 * 书架最久未读），保证推荐位不出现空白；真无候选时落封闭空态，不抛异常。
 *
 * 为什么需要它：打分 / 多样性 / 抑制之后可能只剩很少条目，首屏若留空比推得不准更伤体验；补位是
 * 主链路末端的兜底闸门，规则确定、可回源，不混入随机。本件纯 JVM：不读存储、不读系统时钟
 * （`nowMs` 仅预留入参口径，规则内不产生时刻）、不起线程、不 import 平台与 ui 包。
 *
 * 〔口径〕
 * - 补位顺序固定三档：在读续读优先，其次标签在池内最热门，最后最久未打开；每档内部再按确定性
 *   键排序，同分并列按 id 字典序升序。
 * - 已在 [ranked] 内的 id 不再补位；补位条数 = 最终条目数 - 已排名条目数。
 * - 候选池与已排名均为空时出 [FillSource.EMPTY] 封闭态；`targetSlots ≤0` 回退默认档位容量。
 */
object ColdStartFiller {

    /** 默认推荐位容量：入参 `targetSlots` 非法（≤0）时回退到本值。兜底：书架首屏建议位一档容量。 */
    const val DEFAULT_TARGET_SLOTS: Int = 10

    /** 补位规则来源：记录最后一档被用于补位的规则。 */
    enum class FillSource {
        /** 已排名条目达标，未触发补位。 */
        RANKED,

        /** 续读档补位。 */
        CONTINUE,

        /** 标签热门档补位。 */
        TAG_POPULAR,

        /** 最久未读档补位。 */
        LONGEST_UNOPENED,

        /** 已排名与候选池均为空，无条目可出。 */
        EMPTY,
    }

    /** 补位结果：[items] 最终有序条目；[filled] 补入条数；[source] 末档规则来源。 */
    data class FillResult(
        val items: List<UnifiedCandidate>,
        val filled: Int,
        val source: FillSource,
    )

    /**
     * 按阈值补位到目标条数。
     *
     * @param ranked 已通过打分 / 抑制的有序条目。
     * @param pool 全量候选池；只从这里面挑补位条目。
     * @param targetSlots 目标推荐位条数；≤0 回退 [DEFAULT_TARGET_SLOTS]。
     * @param nowMs 当前时刻口径入参（本规则不直接消费，预留链路统一时刻口径）。
     */
    fun fill(
        ranked: List<UnifiedCandidate>,
        pool: List<UnifiedCandidate>,
        targetSlots: Int,
        nowMs: Long,
    ): FillResult {
        val slots = if (targetSlots > 0) targetSlots else DEFAULT_TARGET_SLOTS
        if (ranked.isEmpty() && pool.isEmpty()) {
            return FillResult(emptyList(), 0, FillSource.EMPTY)
        }

        val already = ranked.map { it.id }.toSet()
        val leftovers = pool.filter { it.id !in already }
        if (ranked.size >= slots) {
            return FillResult(ranked, 0, FillSource.RANKED)
        }

        val picked = mutableListOf<UnifiedCandidate>()
        var source = FillSource.RANKED

        val continueList = leftovers.filter { !it.finished && !it.abandoned && it.progress > 0.0 && it.progress < 1.0 }
            .sortedWith(compareByDescending<UnifiedCandidate> { it.progress }.thenBy { it.id })
        val fromContinue = takeUntil(continueList, slots - ranked.size - picked.size)
        picked += fromContinue
        if (fromContinue.isNotEmpty()) source = FillSource.CONTINUE

        if (ranked.size + picked.size < slots) {
            val tagPopular = tagPopularList(leftovers - picked.toSet(), pool)
            val fromTag = takeUntil(tagPopular, slots - ranked.size - picked.size)
            picked += fromTag
            if (fromTag.isNotEmpty()) source = FillSource.TAG_POPULAR
        }

        if (ranked.size + picked.size < slots) {
            val longestUnopened = (leftovers - picked.toSet()).sortedWith(
                compareBy<UnifiedCandidate> { it.lastOpenedAt }.thenBy { it.id },
            )
            val fromLongest = takeUntil(longestUnopened, slots - ranked.size - picked.size)
            picked += fromLongest
            if (fromLongest.isNotEmpty()) source = FillSource.LONGEST_UNOPENED
        }

        val items = ranked + picked
        return FillResult(items = items, filled = picked.size, source = source)
    }

    /** 标签热门排序：仅取带标签条目；所含标签在全池出现频次之和降序，并列按最近打开降序、再按 id 升序。
     *  无标签条目不进本档，留给最久未读档兜底。 */
    private fun tagPopularList(
        candidates: List<UnifiedCandidate>,
        pool: List<UnifiedCandidate>,
    ): List<UnifiedCandidate> {
        val tagFrequency = HashMap<String, Int>()
        for (book in pool) {
            for (tag in book.tags) {
                val key = tag.trim().lowercase()
                if (key.isNotEmpty()) tagFrequency[key] = (tagFrequency[key] ?: 0) + 1
            }
        }
        return candidates.filter { it.tags.isNotEmpty() }.sortedWith(
            compareByDescending<UnifiedCandidate> { book ->
                book.tags.sumOf { tagFrequency[it.trim().lowercase()] ?: 0 }
            }.thenByDescending { it.lastOpenedAt }.thenBy { it.id },
        )
    }

    /** 取前 [limit] 条；limit ≤0 时返回空表，不抛异常。 */
    private fun takeUntil(list: List<UnifiedCandidate>, limit: Int): List<UnifiedCandidate> =
        if (limit > 0) list.take(limit) else emptyList()
}
