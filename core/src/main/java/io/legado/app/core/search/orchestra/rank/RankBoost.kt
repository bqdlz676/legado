package io.legado.app.core.search.orchestra.rank

import io.legado.app.core.search.orchestra.merge.HitItem

/** 书架命中加成位；同一本书可同时挂多个位（如在读且在书架），加成按位叠加后再触顶。 */
enum class BookFlag {
    /** 已在书架内。 */
    IN_SHELF,

    /** 正读到一半（在读中）。 */
    IS_READING,

    /** 最近读过。 */
    RECENTLY_READ,
}

/**
 * 加成档位配置；[maxBoost] 为加成硬上限，叠加出的原始加成超过它时截断，避免单条被
 * 书架信号顶出合理区间。取值集中一处，调参不改叠加逻辑。
 */
data class BoostProfile(
    val shelf: Float,
    val reading: Float,
    val recent: Float,
    val maxBoost: Float,
) {
    companion object {
        /** 默认档：书架 0.15 > 在读 0.10 > 最近读 0.05；加成上限 0.30。 */
        val DEFAULT: BoostProfile = BoostProfile(
            shelf = 0.15f,
            reading = 0.10f,
            recent = 0.05f,
            maxBoost = 0.30f,
        )
    }
}

/**
 * 加成后的命中载体：基准分、归一 / 权重留痕、加成、最终分与命中位一并留存，供排序与解释层。
 *
 * @param item 原始命中条目
 * @param baseScore 归一加权后的基准分（[ScoredHit.weighted]）
 * @param normalized 归一值（未乘权重），解释层回查用
 * @param weight 来源权重
 * @param boost 触顶后的实际加成
 * @param finalScore 基准分 + 加成，钳在 [0,1]
 * @param flags 命中的书架信号位；空集表示无加成
 */
data class RankedHit(
    val item: HitItem,
    val baseScore: Float,
    val normalized: Float,
    val weight: Float,
    val boost: Float,
    val finalScore: Float,
    val flags: Set<BookFlag>,
)

/**
 * 书架信号加成（纯函数）：按 bookId 查命中位，逐位叠加档位加成，超过 [BoostProfile.maxBoost]
 * 截断；最终分 = 基准分 + 加成，钳在 [0,1]。
 *
 * 〔边界〕书未挂任何位时加成 0；状态表缺省按无位处理；纯函数同参同果，不读时钟 / IO / 随机。
 */
object RankBoost {

    /**
     * @param scored 归一后的命中
     * @param flags bookId → 命中位集合；未收录的书视为空集
     * @param profile 加成档位与上限
     */
    fun apply(
        scored: List<ScoredHit>,
        flags: Map<String, Set<BookFlag>>,
        profile: BoostProfile = BoostProfile.DEFAULT,
    ): List<RankedHit> = scored.map { s ->
        val hitFlags = flags[s.item.bookId].orEmpty()
        var raw = 0f
        if (BookFlag.IN_SHELF in hitFlags) raw += profile.shelf
        if (BookFlag.IS_READING in hitFlags) raw += profile.reading
        if (BookFlag.RECENTLY_READ in hitFlags) raw += profile.recent
        val boost = raw.coerceAtLeast(0f).coerceAtMost(profile.maxBoost)
        val finalScore = (s.weighted + boost).coerceIn(0f, 1f)
        RankedHit(
            item = s.item,
            baseScore = s.weighted,
            normalized = s.normalized,
            weight = s.weight,
            boost = boost,
            finalScore = finalScore,
            flags = hitFlags,
        )
    }
}
