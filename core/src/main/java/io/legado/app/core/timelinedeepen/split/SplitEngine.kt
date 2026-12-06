package io.legado.app.core.timelinedeepen.split

/**
 * 跨年事件逐年切开器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：事件覆盖哪些年、每年归哪个朝代，是给定年份区间与朝代表后的纯规则
 * 切分；不接视图、不读时钟、不做年号换算。切片、归属、守恒统计都在本件定死。
 *
 * 〔确定性口径〕
 * - 逐年切开：事件按闭区间逐年出片，片序号在事件内从 0 递增；同输入两次调用片序、
 *   年份、归属逐字一致。
 * - 时长守恒：同事件各片年数之和 = 原事件闭区间年数；全回执 [SplitPlan.Success.totalYearCount]
 *   等于入参年数合计，不多不少。
 * - 朝代归属按年份数值判定：取首个闭区间命中该年的朝代；无命中记 [SplitPart.UNMATCHED]，
 *   不捏造归属。朝代表两两重叠或自身倒置属结构性坏数据，先出冲突态，不进入切分。
 */
object SplitEngine {

    /**
     * 两朝代在同一年份重叠（或某朝代自身边界倒置）的冲突留痕。
     *
     * @param names 冲突涉及的朝代名；自身倒置时只含该朝一个名
     * @param overlapStartYear 重叠区间起始年（含）；自身倒置时为该朝 startYear
     * @param overlapEndYear 重叠区间结束年（含）；自身倒置时为该朝 endYear
     * @param reason 冲突原因短句（中文，可回源展示）
     */
    data class DynastyConflict(
        val names: List<String>,
        val overlapStartYear: Int,
        val overlapEndYear: Int,
        val reason: String,
    )

    /**
     * 切分封闭结果：成功 / 空表 / 参数非法 / 朝代冲突，四态互斥禁 `null`。
     */
    sealed interface SplitPlan {

        /**
         * 成功：全部事件已逐年出片，朝代归属已按数值区间判定。
         *
         * @param parts 切片序列，按入参事件顺序、事件内年序排列
         * @param eventsProcessed 进入切分的事件数
         * @param totalYearCount 入参闭区间年数合计；各片年数之和与此相等
         * @param unmatchedCount 未系朝代的片数
         * @param recordedAtMs 回执时间戳；由接线层以 `nowMs` 传入，本件不读系统钟
         */
        data class Success(
            val parts: List<SplitPart>,
            val eventsProcessed: Int,
            val totalYearCount: Int,
            val unmatchedCount: Int,
            val recordedAtMs: Long,
        ) : SplitPlan

        /**
         * 空表：入参事件表为空，出空回执而非崩溃。
         *
         * @param reason 空表原因短句（中文，可回源展示）
         */
        data class Empty(val reason: String) : SplitPlan

        /**
         * 参数非法：存在空 id / 重复 id，无法确定性回查。
         *
         * @param reason 非法原因短句（中文，可回源展示）
         * @param badIds 坏 id 清单，去重升序留痕
         */
        data class Invalid(
            val reason: String,
            val badIds: List<String>,
        ) : SplitPlan

        /**
         * 朝代冲突：朝代两两重叠，或某朝自身边界倒置；冲突逐条留痕。
         *
         * @param conflicts 冲突清单，按朝代表出现顺序排列
         * @param reason 冲突原因短句（中文，可回源展示）
         */
        data class Conflict(
            val conflicts: List<DynastyConflict>,
            val reason: String,
        ) : SplitPlan
    }

    /**
     * 主入口：事件表 + 朝代表 → 封闭切分结果。
     *
     * 校验顺序（先结构后内容，命中即返回互斥态）：
     * 1. 空表 → [SplitPlan.Empty]；
     * 2. 空 id / 重复 id → [SplitPlan.Invalid]，坏 id 去重升序留痕；
     * 3. 朝代结构闸：自身倒置 / 两两重叠 → [SplitPlan.Conflict]；
     * 4. 通过校验 → 逐年出片、按数值归属朝代，出 [SplitPlan.Success]。
     *
     * 为什么冲突先于切分：重叠朝代会让同一年有两个归属，不先修结构就谈归属没有意义。
     *
     * @param events 事件表；入参不被修改，切分在副本视图上进行
     * @param dynasties 朝代年份区间表；空表时全部片记未系朝代，不判冲突
     * @param nowMs 回执时间戳；由接线层传入，本件不读系统钟
     */
    fun split(
        events: List<SplitEvent>,
        dynasties: List<DynastyRange>,
        nowMs: Long,
    ): SplitPlan {
        if (events.isEmpty()) {
            return SplitPlan.Empty("入参事件表为空，出空回执而非崩溃")
        }

        val badIds = collectBadIds(events)
        if (badIds.isNotEmpty()) {
            return SplitPlan.Invalid(
                reason = "存在空 id 或重复 id，无法确定性回查，未进入切分",
                badIds = badIds,
            )
        }

        val conflicts = detectDynastyConflicts(dynasties)
        if (conflicts.isNotEmpty()) {
            return SplitPlan.Conflict(
                conflicts = conflicts,
                reason = "朝代表存在重叠或边界倒置，未进入切分",
            )
        }

        val parts = ArrayList<SplitPart>()
        var totalYearCount = 0
        for (event in events) {
            var partIndex = 0
            for (year in event.normalizedStart..event.normalizedEnd) {
                val dynastyName = dynasties
                    .firstOrNull { it.contains(year) }
                    ?.name
                    ?: SplitPart.UNMATCHED
                parts.add(
                    SplitPart(
                        eventId = event.id,
                        partIndex = partIndex,
                        year = year,
                        dynastyName = dynastyName,
                    ),
                )
                partIndex += 1
            }
            totalYearCount += event.yearCount
        }

        return SplitPlan.Success(
            parts = parts.toList(),
            eventsProcessed = events.size,
            totalYearCount = totalYearCount,
            unmatchedCount = parts.count { it.isUnmatched },
            recordedAtMs = nowMs,
        )
    }

    /**
     * 收集坏 id：空串（去空白后）与重复出现的 id；结果去重、字典序升序。
     *
     * 为什么独立：坏数据清单要可回源展示，集中在一处收集避免校验与出参口径不一致。
     */
    private fun collectBadIds(events: List<SplitEvent>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = mutableSetOf<String>()
        for (event in events) {
            val key = event.id
            if (key.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[key] ?: 0
            seen[key] = count + 1
            if (count == 1) bad.add(key)
        }
        return bad.sorted()
    }

    /**
     * 朝代结构校验：自身倒置 + 两两重叠，逐条出冲突留痕；无冲突返回空列表。
     *
     * 判定全走年份数值区间，不看朝代名是否相同；异名重叠也算冲突，同名分段重叠同样算。
     */
    private fun detectDynastyConflicts(dynasties: List<DynastyRange>): List<DynastyConflict> {
        val conflicts = mutableListOf<DynastyConflict>()
        dynasties.forEachIndexed { index, seg ->
            if (seg.isInverted) {
                conflicts.add(
                    DynastyConflict(
                        names = listOf(seg.name),
                        overlapStartYear = seg.startYear,
                        overlapEndYear = seg.endYear,
                        reason = "朝代「${seg.name}」边界倒置：起始年 ${seg.startYear} 晚于结束年 ${seg.endYear}",
                    ),
                )
            }
            dynasties.drop(index + 1).forEach { other ->
                val overlapLo = maxOf(seg.startYear, other.startYear)
                val overlapHi = minOf(seg.endYear, other.endYear)
                if (overlapLo <= overlapHi) {
                    conflicts.add(
                        DynastyConflict(
                            names = listOf(seg.name, other.name),
                            overlapStartYear = overlapLo,
                            overlapEndYear = overlapHi,
                            reason = "朝代「${seg.name}」与「${other.name}」在 $overlapLo~$overlapHi 重叠",
                        ),
                    )
                }
            }
        }
        return conflicts
    }
}
