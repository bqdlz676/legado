package io.legado.app.core.timeline

import kotlin.math.abs

/**
 * 纪年时间轴刻度分段纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：把一段纪年区间切成时间轴刻度、并把朝代分段表对齐到这些刻度上，是
 * 给定起止年与分段表后的纯规则判定；不读时钟、不读全局状态、不持有视图状态，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。地图地形、滑条手感动画、刻度文案排版
 * 归接线层与视觉侧，本件只出「有哪些刻度、每段绑到哪些刻度、哪里缺年、哪里分段冲突」
 * 的封闭决策数据。
 *
 * 〔纪年口径·冻结〕
 * - 年份用 [Int] 表示，公元前记负数：前 722 = -722；无公元 0 年，-1 之后即 1。
 * - 跨度 / 步长落点先折算到天文纪年序数（1 BC = 0）做连续数轴，刻度回标时再折回
 *   带符号的公历年；标签永不出现 0 年。
 * - 已定决策两条（`docs/落文-规矩总纲.md` §四）：前 722 干支 = 己未；「距今」基准 =
 *   1950。本件不做干支换算、不做距今换算，这两条口径归 chronicle 侧；本件只处理年序
 *   与刻度分段，不复用也不复制干支 / 年号算法。
 *
 * 〔边界口径·禁 null / 禁静默降级〕
 * 所有异常输入落入 [AxisTicksResult] 的封闭错误态，带可回源原因：区间相同 / 倒置、
 * 目标刻度数非法、分段重叠 / 边界倒置、分段表未覆盖的缺年区间。不猜默认步长、不静默
 * 补段、不出空白态。函数纯：同输入两次调用结果逐字一致。
 */
object EraAxisTicks {

    /**
     * 可选刻度步长表（年）：密到疏排列，步长择优只在这张表里挑。
     *
     * 为什么集中定义：步长候选是时间轴视觉密度的单一事实来源，散落在分支里会让择优
     * 口径与单测对不上；改粒度只改这一处。取值 1/5/10/25/50/100 覆盖先秦短段到
     * 跨朝代长段的常见密度，25 一档用于跨百年区间避免 10 与 50 之间断档。
     */
    val STEP_YEARS: List<Int> = listOf(1, 5, 10, 25, 50, 100)

    /** 目标刻度数上限：超过即判参数非法，防止长区间被压出上千刻度拖垮渲染。 */
    const val MAX_TARGET_TICKS: Int = 200

    /** 目标刻度数下限：≤ 0 无刻度可言，判参数非法。 */
    const val MIN_TARGET_TICKS: Int = 1

    /**
     * 朝代分段（不可变纯数据；闭区间 [startYear, endYear]）。
     *
     * @param name 分段注记名（如「春秋」「西汉」），只作文案，不参与年份比对
     * @param startYear 分段起始年（含）；公元前记负数
     * @param endYear 分段结束年（含）；须 ≥ startYear，倒置落分段冲突态
     */
    data class DynastySegment(
        val name: String,
        val startYear: Int,
        val endYear: Int,
    )

    /**
     * 一段未被任何分段覆盖的缺年区间（闭区间，含两端）。
     *
     * @param startYear 缺口起始年（含）
     * @param endYear 缺口结束年（含）
     * @param yearCount 缺口内公历年个数（已按无公元 0 年口径计数）
     */
    data class YearGap(
        val startYear: Int,
        val endYear: Int,
        val yearCount: Int,
    )

    /**
     * 两处分段在同一年份上重叠（或某段边界自身倒置）的冲突留痕。
     *
     * @param names 冲突涉及的分段名；自身倒置时只含该段一个名
     * @param overlapStartYear 重叠区间起始年（含）；自身倒置时为该段 startYear
     * @param overlapEndYear 重叠区间结束年（含）；自身倒置时为该段 endYear
     * @param reason 冲突原因短句（中文，可回源展示）
     */
    data class SegmentConflict(
        val names: List<String>,
        val overlapStartYear: Int,
        val overlapEndYear: Int,
        val reason: String,
    )

    /** 刻度在轴上的位置角色：起点 / 终点 / 普通内点。 */
    enum class TickRole {
        /** 区间起始年，强制落刻度。 */
        START,

        /** 区间结束年，强制落刻度。 */
        END,

        /** 步长落点的普通内点。 */
        REGULAR,
    }

    /**
     * 单个刻度（不可变纯数据）。
     *
     * 缺年标记不挂在刻度上：未覆盖年份走 [AxisTicksResult.MissingYears] 的 [YearGap]
     * 区间留痕；成功态即全段覆盖，刻度不必再带覆盖位，避免同一事实两处维护。
     *
     * @param year 刻度公历年（带符号，公元前为负；永不为 0）
     * @param role 位置角色 [TickRole]
     */
    data class YearTick(
        val year: Int,
        val role: TickRole,
    )

    /**
     * 分段与刻度的绑定关系：该分段覆盖到哪些刻度年。
     *
     * @param name 分段名（同 [DynastySegment.name]）
     * @param startYear 分段起始年（含）
     * @param endYear 分段结束年（含）
     * @param tickYears 落在该分段闭区间内的刻度年，按年序升序；可能为空（分段内无刻度落点）
     */
    data class SegmentBinding(
        val name: String,
        val startYear: Int,
        val endYear: Int,
        val tickYears: List<Int>,
    )

    /**
     * 刻度分段封闭结果：成功出轴 / 区间非法 / 参数非法 / 缺年 / 分段冲突，五态互斥禁 `null`。
     */
    sealed interface AxisTicksResult {

        /**
         * 成功：刻度轴已生成，分段已绑定，缺年区间已列出（全覆盖时 gaps 为空）。
         *
         * @param startYear 区间起始年（含）
         * @param endYear 区间结束年（含）
         * @param stepYears 择优命中的步长（年），取自 [STEP_YEARS]
         * @param ticks 全部刻度，按年序升序；起点 / 终点强制在内
         * @param segments 分段绑定结果，顺序同入参分段表
         * @param gaps 未覆盖缺年区间；全覆盖时为空列表
         */
        data class Success(
            val startYear: Int,
            val endYear: Int,
            val stepYears: Int,
            val ticks: List<YearTick>,
            val segments: List<SegmentBinding>,
            val gaps: List<YearGap>,
        ) : AxisTicksResult

        /**
         * 区间非法：起止年相同，或起始年晚于结束年（倒置）。
         *
         * @param reason 非法原因短句（中文，可回源展示）
         */
        data class InvalidInterval(val reason: String) : AxisTicksResult

        /**
         * 参数非法：目标刻度数 ≤ 0 或 > [MAX_TARGET_TICKS]。
         *
         * @param reason 非法原因短句（中文，可回源展示）
         */
        data class InvalidParameter(val reason: String) : AxisTicksResult

        /**
         * 缺年：分段表未覆盖区间内的部分年份；缺口逐段列出，不静默补段。
         *
         * @param gaps 未覆盖缺年区间，按年序升序
         * @param reason 缺年原因短句（中文，可回源展示）
         */
        data class MissingYears(
            val gaps: List<YearGap>,
            val reason: String,
        ) : AxisTicksResult

        /**
         * 分段冲突：分段两两重叠，或某段自身边界倒置；冲突逐条留痕。
         *
         * @param conflicts 冲突清单，按分段表出现顺序排列
         * @param reason 冲突原因短句（中文，可回源展示）
         */
        data class SegmentConflict(
            val conflicts: List<EraAxisTicks.SegmentConflict>,
            val reason: String,
        ) : AxisTicksResult
    }

    /**
     * 主入口：给定起止年、目标刻度数与分段表，产出刻度轴与分段绑定的封闭结果。
     *
     * 校验顺序（先结构后内容，错误态互斥，命中即返回）：
     * 1. 目标刻度数闸：≤ [MIN_TARGET_TICKS] 或 > [MAX_TARGET_TICKS] → [AxisTicksResult.InvalidParameter]；
     * 2. 区间闸：起止年相同或倒置 → [AxisTicksResult.InvalidInterval]；
     * 3. 分段结构闸：段内边界倒置、段两两重叠 → [AxisTicksResult.SegmentConflict]；
     * 4. 覆盖闸：区间内存在未被任何分段覆盖的年份 → [AxisTicksResult.MissingYears]；
     * 5. 以上全过 → 步长择优、生成刻度、绑定分段，出 [AxisTicksResult.Success]。
     *
     * 为什么先查参数再查区间：参数错是调用方传值错，区间错是数据错；先拦传值错，错误
     * 信息才指向真正的调用方失误。为什么冲突先于缺年：重叠是结构性坏数据，不先修就
     * 谈覆盖没有意义。
     *
     * @param startYear 区间起始年（含）；公元前记负数
     * @param endYear 区间结束年（含）；须 ≥ startYear
     * @param targetTicks 期望刻度数；择优使实际刻度数最接近该值，合法区间 [MIN_TARGET_TICKS, MAX_TARGET_TICKS]
     * @param segments 朝代分段表；空表视为整段缺年，落 [AxisTicksResult.MissingYears]
     */
    fun buildAxis(
        startYear: Int,
        endYear: Int,
        targetTicks: Int,
        segments: List<DynastySegment>,
    ): AxisTicksResult {
        if (targetTicks < MIN_TARGET_TICKS || targetTicks > MAX_TARGET_TICKS) {
            return AxisTicksResult.InvalidParameter(
                "目标刻度数 $targetTicks 越界，须落在 [$MIN_TARGET_TICKS, $MAX_TARGET_TICKS] 闭区间",
            )
        }
        if (startYear == endYear) {
            return AxisTicksResult.InvalidInterval(
                "起止年相同（$startYear），区间退化为单点，无时间轴可切",
            )
        }
        if (startYear > endYear) {
            return AxisTicksResult.InvalidInterval(
                "区间倒置：起始年 $startYear 晚于结束年 $endYear",
            )
        }

        val structural = detectSegmentConflicts(segments)
        if (structural.isNotEmpty()) {
            return AxisTicksResult.SegmentConflict(
                conflicts = structural,
                reason = "分段表存在重叠或边界倒置，未进入刻度生成",
            )
        }

        val gaps = computeGaps(startYear, endYear, segments)
        if (gaps.isNotEmpty()) {
            return AxisTicksResult.MissingYears(
                gaps = gaps,
                reason = "分段表未覆盖区间内 ${gaps.size} 段年份，不静默补段",
            )
        }

        val startAstro = astroOrdinal(startYear)
        val endAstro = astroOrdinal(endYear)
        val span = endAstro - startAstro
        val step = pickStep(span = span, targetTicks = targetTicks)
        val ticks = buildTicks(startYear, endYear, startAstro, endAstro, step)
        val bindings = segments.map { seg ->
            SegmentBinding(
                name = seg.name,
                startYear = seg.startYear,
                endYear = seg.endYear,
                tickYears = ticks
                    .filter { it.year in seg.startYear..seg.endYear }
                    .map { it.year },
            )
        }
        return AxisTicksResult.Success(
            startYear = startYear,
            endYear = endYear,
            stepYears = step,
            ticks = ticks,
            segments = bindings,
            gaps = emptyList(),
        )
    }

    /**
     * 天文纪年序数折算：公历年 → 连续数轴整数（1 BC = 0）。
     *
     * 为什么需要：公历无 0 年，-1 与 1 之间只隔一步；直接拿带符号整数做跨度会把这一步
     * 算成两步。折算后步长落点、跨度、缺年计数都在连续轴上算，回标再折回公历年。
     *
     * @param year 公历年（带符号；不为 0）
     * @return 天文序数；公元后原样，公元前 +1（-1 → 0，-722 → -721）
     */
    internal fun astroOrdinal(year: Int): Int = if (year > 0) year else year + 1

    /**
     * 天文序数 → 公历年回标：与 [astroOrdinal] 互逆，结果永不为 0。
     *
     * @param astro 天文序数
     * @return 公历年；序数 > 0 原样，序数 ≤ 0 -1（0 → -1，-721 → -722）
     */
    internal fun gregorianFromAstro(astro: Int): Int = if (astro > 0) astro else astro - 1

    /**
     * 步长择优：在 [STEP_YEARS] 中挑估算刻度数与目标最接近的一档。
     *
     * 并列口径：估算刻度数与目标的偏差绝对值相同时，取较小步长（刻度更密，优先满足
     * 目标数量，避免长区间被一把拉得过疏）。估算口径与 [buildTicks] 实际落点一致：
     * 起点 + 每步落点 + 强制终点，终点未对齐时额外占一刻度。
     */
    internal fun pickStep(span: Int, targetTicks: Int): Int {
        var best = STEP_YEARS.first()
        var bestScore = Int.MAX_VALUE
        for (step in STEP_YEARS) {
            val estimate = estimateTickCount(span = span, stepYears = step)
            val score = abs(estimate - targetTicks)
            if (score < bestScore || (score == bestScore && step < best)) {
                best = step
                bestScore = score
            }
        }
        return best
    }

    /** 估算给定跨度与步长下的刻度数：起点 + 整步落点 + 终点（未对齐补一刻度）。 */
    internal fun estimateTickCount(span: Int, stepYears: Int): Int {
        if (stepYears <= 0) return 1
        val wholeSteps = span / stepYears
        val remainder = span % stepYears
        return 1 + wholeSteps + if (remainder != 0) 1 else 0
    }

    /** 生成刻度：起点强制在内，按步长在天文轴上取内点，终点强制在内，按年序升序。 */
    private fun buildTicks(
        startYear: Int,
        endYear: Int,
        startAstro: Int,
        endAstro: Int,
        step: Int,
    ): List<YearTick> {
        val ordered = LinkedHashMap<Int, TickRole>()
        ordered[startYear] = TickRole.START
        var cursor = startAstro + step
        while (cursor < endAstro) {
            ordered[gregorianFromAstro(cursor)] = TickRole.REGULAR
            cursor += step
        }
        ordered[endYear] = TickRole.END
        return ordered.entries
            .sortedBy { it.key }
            .map { (year, role) -> YearTick(year = year, role = role) }
    }

    /** 分段结构校验：自身倒置 + 两两重叠，逐条出冲突留痕；无冲突返回空列表。 */
    private fun detectSegmentConflicts(segments: List<DynastySegment>): List<SegmentConflict> {
        val conflicts = mutableListOf<SegmentConflict>()
        segments.forEachIndexed { index, seg ->
            if (seg.startYear > seg.endYear) {
                conflicts.add(
                    SegmentConflict(
                        names = listOf(seg.name),
                        overlapStartYear = seg.startYear,
                        overlapEndYear = seg.endYear,
                        reason = "分段「${seg.name}」边界倒置：起始年 ${seg.startYear} 晚于结束年 ${seg.endYear}",
                    ),
                )
            }
            segments.drop(index + 1).forEach { other ->
                val overlapLo = maxOf(seg.startYear, other.startYear)
                val overlapHi = minOf(seg.endYear, other.endYear)
                if (overlapLo <= overlapHi) {
                    conflicts.add(
                        SegmentConflict(
                            names = listOf(seg.name, other.name),
                            overlapStartYear = overlapLo,
                            overlapEndYear = overlapHi,
                            reason = "分段「${seg.name}」与「${other.name}」在 $overlapLo~$overlapHi 重叠",
                        ),
                    )
                }
            }
        }
        return conflicts
    }

    /** 覆盖缺口计算：把分段并集从 [startYear, endYear] 中减去，未覆盖段整理成 [YearGap]。 */
    private fun computeGaps(
        startYear: Int,
        endYear: Int,
        segments: List<DynastySegment>,
    ): List<YearGap> {
        if (segments.isEmpty()) {
            return listOf(YearGap(startYear, endYear, inclusiveYearCount(startYear, endYear)))
        }
        // 按天文序数排序后扫一遍并集，未衔接处即缺口；排序只服务扫描，不改入参顺序。
        val merged = segments
            .sortedBy { astroOrdinal(it.startYear) }
            .map { astroOrdinal(it.startYear) to astroOrdinal(it.endYear) }
            .fold(emptyList<Pair<Int, Int>>()) { acc, (lo, hi) ->
                if (acc.isEmpty()) listOf(lo to hi)
                else {
                    val last = acc.last()
                    if (lo <= last.second + 1) acc.dropLast(1) + (last.first to maxOf(last.second, hi))
                    else acc + (lo to hi)
                }
            }
        val gaps = mutableListOf<YearGap>()
        var probe = astroOrdinal(startYear)
        val endAstro = astroOrdinal(endYear)
        for ((lo, hi) in merged) {
            if (lo > probe) {
                gaps.add(
                    YearGap(
                        startYear = gregorianFromAstro(probe),
                        endYear = gregorianFromAstro(lo - 1),
                        yearCount = lo - probe,
                    ),
                )
            }
            probe = maxOf(probe, hi + 1)
        }
        if (probe <= endAstro) {
            gaps.add(
                YearGap(
                    startYear = gregorianFromAstro(probe),
                    endYear = gregorianFromAstro(endAstro),
                    yearCount = endAstro - probe + 1,
                ),
            )
        }
        return gaps
    }

    /** 闭区间公历年个数：按无 0 年口径，用天文序数差值 +1 计数。 */
    private fun inclusiveYearCount(startYear: Int, endYear: Int): Int =
        astroOrdinal(endYear) - astroOrdinal(startYear) + 1
}
