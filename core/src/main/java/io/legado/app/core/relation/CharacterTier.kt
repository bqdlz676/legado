package io.legado.app.core.relation

/**
 * D15 现代文人物分层 · 纯 JVM 纯函数（无平台依赖、无时钟、无随机数）。
 *
 * 规格依据：`docs/问题清单.md:144` D15 ②「出场次数 > 全文章节 30% → 主角、>10% → 重要
 * 配角、≤3 次 → 路人不进关系图」；路线 `docs/路线-D15-现代小说人物关系.md` §三——
 * 分母 N 为非空章节数，分子双轨：`rawCount` 原始命中次数（同段重复累计）、
 * `coveredChapters` 覆盖章节去重数，`coverRatio = coveredChapters / N`。
 *
 * 判定顺序（路线 §3.2，严格大于，=30% 不升主角、=10% 不升配角）：
 *  1. `rawCount ≤ 3` → [PASSERBY] 路人，不进关系图；
 *  2. 否则 `coverRatio > 30%` → [PROTAGONIST] 主角；
 *  3. 否则 `coverRatio > 10%` → [SUPPORTING] 重要配角；
 *  4. 兜底 `rawCount > 3` 但覆盖 ≤10% → [ROSTER_ONLY] 清单档，进人物清单、不进关系图。
 *
 * 边界：章节总数 N ≤ 0（空书 / 正文未落盘）时不产生假层级，回落 [ROSTER_ONLY]；
 * 计数为负按 0 钳，不抛裸异常。本件只出分层标签，不读档案、不判身份。
 */
enum class CharacterTier {
    /** 主角：覆盖章节占比 >30%。 */
    PROTAGONIST,

    /** 重要配角：非主角且覆盖章节占比 >10%。 */
    SUPPORTING,

    /** 路人：原始命中 ≤3 次，不进关系图。 */
    PASSERBY,

    /** 清单档：命中 >3 但覆盖 ≤10%，留人物清单备查，不进关系图。 */
    ROSTER_ONLY,
}

/** 分层判定器：无状态纯函数，同输入两次调用返回同一标签。 */
object CharacterTierClassifier {

    /** 主角覆盖占比下限（严格大于）。 */
    const val PROTAGONIST_MIN_COVER: Double = 0.30

    /** 重要配角覆盖占比下限（严格大于）。 */
    const val SUPPORTING_MIN_COVER: Double = 0.10

    /** 路人原始命中次数上限（含）：≤3 次为路人。 */
    const val PASSERBY_MAX_COUNT: Int = 3

    /**
     * 按命中次数与章节覆盖判定层级。
     *
     * @param rawCount 人名原始命中次数（同段多次出现重复累计）；负值钳为 0。
     * @param coveredChapters 该人名覆盖的去重章节数；负值钳为 0。
     * @param totalChapters 全书非空章节数 N；≤0 走空书兜底。
     */
    fun classify(rawCount: Int, coveredChapters: Int, totalChapters: Int): CharacterTier {
        val count = rawCount.coerceAtLeast(0)
        val covered = coveredChapters.coerceAtLeast(0)

        // ① 路人剔除：≤3 次不进关系图，覆盖占比不再参与分层。
        if (count <= PASSERBY_MAX_COUNT) return CharacterTier.PASSERBY

        // ④ 空书兜底：无分母可算，不给假主角 / 配角标签。
        if (totalChapters <= 0) return CharacterTier.ROSTER_ONLY

        val coverRatio = covered.toDouble() / totalChapters.toDouble()

        // ② 主角：严格大于 30%。
        if (coverRatio > PROTAGONIST_MIN_COVER) return CharacterTier.PROTAGONIST

        // ③ 重要配角：严格大于 10%。
        if (coverRatio > SUPPORTING_MIN_COVER) return CharacterTier.SUPPORTING

        // 兜底清单档：命中 >3 但覆盖未过配角线。
        return CharacterTier.ROSTER_ONLY
    }

    /** 分层标签中文展示串；现代文无国别，落节点 faction 位（路线 §5.1）。 */
    fun displayLabel(tier: CharacterTier): String = when (tier) {
        CharacterTier.PROTAGONIST -> "主角"
        CharacterTier.SUPPORTING -> "重要配角"
        CharacterTier.PASSERBY -> "路人"
        CharacterTier.ROSTER_ONLY -> "清单"
    }
}
