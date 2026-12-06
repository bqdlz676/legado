package io.legado.app.core.timelinedeepen.ticks

/**
 * 年代刻度选档器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：一段纪年区间该刻多密、内点对齐到哪一年，是给定起止年与刻度数上限后
 * 的纯规则决策；不接视图、不读时钟、不画标签文案。档位选择、向下对齐、首尾强制落点
 * 都在本件定死，标签排版归视觉侧。
 *
 * 〔确定性口径〕
 * - 选档方向由细到粗：年 → 十年 → 百年；先试最细档，估算刻度数 ≤ [maxMarks] 即命中，
 *   都超限则落到最粗的百年档。估算口径与实际落点一致：起点 + 整步内点 + 未对齐补的
 *   终点一刻。
 * - 向下对齐：内点年份按档位向更小的方向取整（十年：722 → 720；负数：-722 → -730），
 *   不用四舍五入，避免刻度在区间两端漂移。
 * - 首尾包含：起始年、结束年无条件落刻度；内点与首 / 尾同年份时，首尾角色优先。
 */
object TicksEngine {

    /** 刻度数下限：小于 2 连首尾两刻都容不下，判参数非法。 */
    const val MIN_MAX_MARKS: Int = 2

    /**
     * 主入口：给定起止年与刻度数上限，产出封闭刻度轴结果。
     *
     * 校验顺序（先参数后区间，命中即返回互斥态）：
     * 1. 上限闸：[maxMarks] < [MIN_MAX_MARKS] → [TicksPlan.InvalidParameter]；
     * 2. 区间闸：起止年相同 / 倒置 → [TicksPlan.InvalidInterval]；
     * 3. 通过校验 → 选档、对齐、落点，出 [TicksPlan.Success]。
     *
     * 为什么先查参数再查区间：参数错是调用方传值错，区间错是数据错；先拦传值错，错误
     * 信息才指向真正的调用方失误。
     *
     * @param startYear 区间起始年（含）；公元前记负数
     * @param endYear 区间结束年（含）；须 ≥ startYear
     * @param maxMarks 刻度数上限；超限自动由细到粗升档，须 ≥ 2
     * @param nowMs 回执时间戳；由接线层传入，本件不读系统钟
     */
    fun plan(
        startYear: Int,
        endYear: Int,
        maxMarks: Int,
        nowMs: Long,
    ): TicksPlan {
        if (maxMarks < MIN_MAX_MARKS) {
            return TicksPlan.InvalidParameter(
                reason = "刻度数上限 $maxMarks 非法，须 ≥ $MIN_MAX_MARKS",
            )
        }
        if (startYear == endYear) {
            return TicksPlan.InvalidInterval(
                reason = "起止年相同（$startYear），区间退化为单点，无刻度轴可切",
            )
        }
        if (startYear > endYear) {
            return TicksPlan.InvalidInterval(
                reason = "区间倒置：起始年 $startYear 晚于结束年 $endYear",
            )
        }

        val span = endYear - startYear
        val unit = pickUnit(span = span, maxMarks = maxMarks)
        val marks = buildMarks(startYear = startYear, endYear = endYear, unit = unit)

        return TicksPlan.Success(
            startYear = startYear,
            endYear = endYear,
            unit = unit,
            marks = marks,
            actualCount = marks.size,
            recordedAtMs = nowMs,
        )
    }

    /**
     * 选档：由细到粗试档，首档估算刻度数 ≤ 上限即命中；全超限落百年档。
     *
     * 为什么优先细档：同区间下密读比疏读信息多，只有密度真超限才让步到粗档；固定
     * 由细到粗的顺序让同输入两次选档结果一致，不随入参顺序漂移。
     */
    private fun pickUnit(span: Int, maxMarks: Int): TickUnit {
        val candidates = listOf(TickUnit.YEAR, TickUnit.DECADE, TickUnit.CENTURY)
        for (unit in candidates) {
            if (estimateMarks(span = span, stepYears = unit.stepYears) <= maxMarks) {
                return unit
            }
        }
        return TickUnit.CENTURY
    }

    /** 估算刻度数：起点 + 整步内点 + 终点未对齐补一刻；与 [buildMarks] 实际口径一致。 */
    private fun estimateMarks(span: Int, stepYears: Int): Int {
        val whole = span / stepYears
        val remainder = span % stepYears
        return 1 + whole + if (remainder != 0) 1 else 0
    }

    /**
     * 生成刻度：起点强制在内，按档向下对齐取内点，终点强制在内，按年序升序去重。
     *
     * 去重用插入序映射：内点先入，首尾后写覆盖角色；同年份只留一刻，避免轴上重影。
     */
    private fun buildMarks(startYear: Int, endYear: Int, unit: TickUnit): List<AxisMark> {
        val step = unit.stepYears
        val ordered = LinkedHashMap<Int, MarkRole>()
        ordered[startYear] = MarkRole.START
        var cursor = floorAlign(startYear, step) + step
        while (cursor < endYear) {
            ordered.putIfAbsent(cursor, MarkRole.REGULAR)
            cursor += step
        }
        ordered[endYear] = MarkRole.END
        return ordered.entries
            .sortedBy { it.key }
            .map { (year, role) -> AxisMark(year = year, unit = unit, role = role) }
    }

    /**
     * 向下对齐到档位倍数：年份向更小方向取整（数学 floor）。
     *
     * 为什么不用 `year - year % step`：负数取余在 Kotlin 里余数随被除数符号，直接减会
     * 把 -722 对齐到 -720（偏大）；这里对负余数再退一档，保证对齐方向恒为向下。
     */
    private fun floorAlign(year: Int, step: Int): Int {
        val remainder = year % step
        return if (remainder >= 0) year - remainder else year - remainder - step
    }
}
