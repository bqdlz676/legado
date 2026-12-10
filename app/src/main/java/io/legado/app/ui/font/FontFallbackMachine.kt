package io.legado.app.ui.font

/**
 * 字体回退链解析状态机：纯函数，不持有可变状态、不触碰平台类型，普通 JVM 单测可直接驱动。
 *
 * 裁决规则：
 *  - 校验顺序固定：空文本 → 空链 → 重复名义键 → 区间非法；任一不过落 [FontFallbackState.Rejected]；
 *  - 候选按 [FontFallbackCandidate.priority] 升序试配，同优先级按名义键字典序兜底，
 *    结果为确定序，不依赖 hash 序；
 *  - 区间先归一（按起点排序 → 重叠 / 相邻合并），再与所需码位求交；
 *  - 命中率按所需字符总数（出现次数计）算；已被上级承接的字符不计入下级命中；
 *  - 全部承接 → [FontFallbackState.Resolved]；部分承接 → [FontFallbackState.PartialCoverage]；
 *    全链未命中 → [FontFallbackState.ChainMiss]，按开关降级系统默认；
 *  - 同输入同输出（幂等）：不修改入参，不读时钟 / 随机源 / 外部字体表。
 */
object FontFallbackMachine {

    /**
     * 主入口：解析一段文本在候选链上的回退结果。
     *
     * @param text 待判定文本；BMP 字符与代理对整体判定，不拆半个代理对。
     * @param chain 候选字体链；优先级口径见 [FontFallbackCandidate.priority]。
     * @param allowSystemFallback 全链未命中时是否允许降级系统默认；关闭时
     * [FontFallbackState.ChainMiss.degradedToSystemDefault] 为 `false`。
     * @return 四态封闭结论；任何边界都落到 sealed 分支并携带原因，不返回 `null`。
     */
    fun resolve(
        text: String,
        chain: List<FontFallbackCandidate>,
        allowSystemFallback: Boolean = true,
    ): FontFallbackState {
        if (text.isEmpty()) {
            return FontFallbackState.Rejected.EmptyInput("文本为空：无码位可判定；须上层回传有效文本")
        }
        if (chain.isEmpty()) {
            return FontFallbackState.Rejected.EmptyChain("候选链为空：无可承接字体；须上层先装配非空链")
        }

        findDuplicateKey(chain)?.let { duplicate ->
            return FontFallbackState.Rejected.DuplicateCandidate(
                key = duplicate,
                reason = "候选重复：名义键 \"$duplicate\" 在链上出现多次；按名义键判重，须收敛为一条",
            )
        }

        findIllegalInterval(chain)?.let { return it }

        val codepoints = parseCodepoints(text)
        val total = codepoints.size
        val ordered = chain.sortedWith(compareBy({ it.priority }, { it.name }))
        val normalized = ordered.map { normalize(it.intervals) }

        val remaining = codepoints.toMutableList()
        val levelHits = mutableListOf<LevelHit>()

        ordered.forEachIndexed { index, candidate ->
            val intervals = normalized[index]
            val hits = remaining.filter { covers(intervals, it) }
            val hitCount = hits.size
            if (hitCount > 0) {
                val hitSet = hits.toSet()
                remaining.removeAll { it in hitSet }
            }
            levelHits += LevelHit(
                level = index,
                candidateName = candidate.name,
                hitCount = hitCount,
                hitRate = if (total == 0) 0f else hitCount.toFloat() / total,
            )
        }

        val covered = total - remaining.size
        return when {
            covered == total -> {
                val selectedIndex = levelHits.indexOfFirst { it.hitCount > 0 }
                FontFallbackState.Resolved(
                    selected = ordered[selectedIndex],
                    levelHits = levelHits.toList(),
                    totalChars = total,
                    coverage = 1f,
                )
            }
            covered > 0 -> FontFallbackState.PartialCoverage(
                levelHits = levelHits.toList(),
                totalChars = total,
                coveredChars = covered,
                missingChars = remaining.size,
                firstMissingCodepoint = remaining.firstOrNull(),
            )
            else -> FontFallbackState.ChainMiss(
                degradedToSystemDefault = allowSystemFallback,
                systemFontName = FontFallbackThresholds.SYSTEM_FALLBACK_NAME,
                totalChars = total,
            )
        }
    }

    /**
     * 按名义键去重：保留首次出现的候选，后续同键项剔除；纯函数，不修改入参。
     * 供需要先清洗链的调用方使用；主入口 [resolve] 对重复名义键直接拒绝，不静默合并。
     *
     * @param chain 原始候选链。
     * @return 去重后保序的候选链；名义键取 trim 后口径。
     */
    fun deduplicateByNominalKey(chain: List<FontFallbackCandidate>): List<FontFallbackCandidate> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<FontFallbackCandidate>()
        for (candidate in chain) {
            val key = candidate.name.trim()
            if (seen.add(key)) result += candidate
        }
        return result
    }

    // ---- 内部实现 ----

    // 重复名义键检测：返回首个重复的键；无重复返回 null。判重按名义键，不按对象身份。
    private fun findDuplicateKey(chain: List<FontFallbackCandidate>): String? {
        val seen = mutableSetOf<String>()
        for (candidate in chain) {
            val key = candidate.name.trim()
            if (!seen.add(key)) return key
        }
        return null
    }

    // 区间合法性校验：返回首个非法区间的拒绝分支；全部合法返回 null。
    private fun findIllegalInterval(chain: List<FontFallbackCandidate>): FontFallbackState.Rejected.IllegalInterval? {
        for (candidate in chain) {
            for (range in candidate.intervals) {
                val reversed = range.start > range.end
                val outOfRange = range.start < FontFallbackThresholds.MIN_CODEPOINT ||
                    range.end > FontFallbackThresholds.MAX_CODEPOINT
                if (reversed || outOfRange) {
                    return FontFallbackState.Rejected.IllegalInterval(
                        candidateName = candidate.name,
                        range = range,
                        reason = "区间非法：[U+${range.start.toString(16)}, U+${range.end.toString(16)}] " +
                            "倒置或越界（合法区间 0..0x${FontFallbackThresholds.MAX_CODEPOINT.toString(16)}）",
                    )
                }
            }
        }
        return null
    }

    // 区间归一：按起点排序，重叠或相邻区间并成一段，减少逐码位遍历；非法区间已在入口剔除。
    private fun normalize(intervals: List<CodeRange>): List<CodeRange> {
        val valid = intervals
            .filter {
                it.start <= it.end &&
                    it.start >= FontFallbackThresholds.MIN_CODEPOINT &&
                    it.end <= FontFallbackThresholds.MAX_CODEPOINT
            }
            .sortedBy { it.start }
        val merged = mutableListOf<CodeRange>()
        for (iv in valid) {
            val last = merged.lastOrNull()
            if (last != null && iv.start <= last.end + 1) {
                merged[merged.lastIndex] = last.copy(end = maxOf(last.end, iv.end))
            } else {
                merged += iv
            }
        }
        return merged
    }

    // 码位是否落在某段归一区间内；区间已按起点排序，起点超过码位即可提前退出。
    private fun covers(intervals: List<CodeRange>, codepoint: Int): Boolean {
        for (iv in intervals) {
            if (codepoint < iv.start) return false
            if (codepoint <= iv.end) return true
        }
        return false
    }

    // 文本拆成码位序列；代理对整体判定，不把半个代理对冒充完整码位。
    private fun parseCodepoints(text: String): List<Int> {
        val result = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            val unit = text[i]
            if (unit.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                result += Character.toCodePoint(unit, text[i + 1])
                i += 2
            } else {
                result += unit.code
                i += 1
            }
        }
        return result
    }
}
