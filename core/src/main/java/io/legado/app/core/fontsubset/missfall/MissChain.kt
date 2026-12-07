package io.legado.app.core.fontsubset.missfall

/**
 * 回落字体链顺序：按链序逐级相邻下探，命中即停，记录每个码位的承接者与回落名次（纯 JVM）。
 *
 * 〔规则〕
 *  - 链首下标 0 为主字体；其后依次回退1、回退2…；标识等于链尾兜底标识的槽位记 [FallbackRank.SystemTail]。
 *  - 逐级下探命中即停：禁止主字体直跳兜底；未命中记不可覆盖，交 [MissMark] 标记留痕。
 *  - 链空 / 标识空白先落 [MissVerdict.InsufficientData]，不在层内伪造默认字体。
 */
object MissChain {

    /**
     * 链上一个候选字体（不可变纯数据）。
     *
     * @property holder 字体标识；空白属键字段缺失，入口校验拦截。
     * @property covered 该字体覆盖的码位表；由上层从真实字体采集后注入，本件不造表。
     */
    data class FontSlot(val holder: String, val covered: Set<Int>)

    /**
     * 对码位集出逐码位回落裁决。
     *
     * @param codepoints 待裁决码位集（去重升序）。
     * @param chain 按优先级降序的候选字体链。
     * @param systemTailId 链尾系统兜底标识；命中该槽位记系统兜底层级。
     */
    fun resolve(codepoints: List<Int>, chain: List<FontSlot>, systemTailId: String): MissVerdict {
        // 闸 1：空码位集无对象可裁决；不产空裁决占位。
        if (codepoints.isEmpty()) return MissVerdict.InsufficientData(MissVerdict.REASON_EMPTY_SET)
        // 闸 2：空链无可承接字体；须上层经策略件装配非空链。
        if (chain.isEmpty()) return MissVerdict.InsufficientData(MissVerdict.REASON_EMPTY_CHAIN)
        // 闸 3：标识空白属键字段缺失；不猜默认字体名。
        if (chain.any { it.holder.isBlank() }) return MissVerdict.InsufficientData(MissVerdict.REASON_BLANK_HOLDER)

        val tokens = codepoints.map { cp -> judge(cp, chain, systemTailId) }
        val missing = tokens.filter { it.missing }.map { it.codepoint }.sorted()
        return when {
            missing.isEmpty() -> MissVerdict.AllCovered(tokens)
            missing.size == tokens.size -> MissVerdict.AllMissing(tokens, missing, recordedAtMs = 0L)
            else -> MissVerdict.PartiallyMissing(tokens, missing)
        }
    }

    // 单码位裁决：链上逐级相邻下探，首个覆盖者命中即停；都未覆盖记不可覆盖。
    private fun judge(codepoint: Int, chain: List<FontSlot>, systemTailId: String): MissToken {
        val winner = chain.indexOfFirst { codepoint in it.covered }
        if (winner >= 0) {
            val rank = when {
                winner == 0 -> FallbackRank.Primary
                chain[winner].holder == systemTailId -> FallbackRank.SystemTail
                else -> FallbackRank.Fallback(winner)
            }
            return MissToken(codepoint, chain[winner].holder, rank, missing = false)
        }
        // 链上无人覆盖：不静默变方框，记入缺字清单，层级记不可覆盖。
        return MissToken(codepoint, holder = null, rank = FallbackRank.Unresolved, missing = true)
    }
}
