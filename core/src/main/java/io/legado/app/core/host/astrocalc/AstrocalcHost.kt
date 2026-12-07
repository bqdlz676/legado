package io.legado.app.core.host.astrocalc

/**
 * 干支纪年换算状态机迁移器（纯 JVM，可单测）。
 *
 * 换算要点（对应派单主题：干支纪年换算）：
 * - 月序 1..12、日序 1..31 之外拒收，计 rejectedCount，不进快照；
 * - 立春按 2 月 4 日近似：正月及二月三日及之前归上一年，月支记丑；
 * - 年干支由修正后年推；月干按五虎遁由年干起寅月顺推，月支正月起寅；
 * - 有拒收落 Degraded；零有效日期落 Empty；源缺失落 Failed。
 */
class AstrocalcHost {

    /** 当前换算快照（不可变，外部只读）。 */
    var state: CalcState = CalcState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: CalcStage = CalcStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CalcMark = CalcMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AstrocalcStats = AstrocalcStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AstrocalcEvent): CalcState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AstrocalcEvent.DataReady -> onDataReady(event.items)
            is AstrocalcEvent.DataMissing -> onDataMissing(event.reason)
            AstrocalcEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(items: List<CalcSource>) {
        val entries = mutableListOf<CalcEntry>()
        var rejected = 0
        var corrected = 0
        items.forEach { source ->
            if (source.month < MONTH_MIN || source.month > MONTH_MAX ||
                source.day < DAY_MIN || source.day > DAY_MAX
            ) {
                rejected += 1
                return@forEach
            }
            val beforeLichun = source.month == MONTH_JAN ||
                (source.month == MONTH_FEB && source.day < LICHUN_DAY)
            val adjustedYear = if (beforeLichun) source.year - 1 else source.year
            val yearGanzhi = ganzhiOf(adjustedYear)
            val monthBranchIdx = if (beforeLichun) BRANCH_CHOU else
                mod(source.month + 1, BRANCH_COUNT)
            val yearStemIdx = mod(adjustedYear - 4, STEM_COUNT)
            val monthStemIdx = mod(YIN_STEM[yearStemIdx] + mod(monthBranchIdx - BRANCH_YIN, BRANCH_COUNT), STEM_COUNT)
            val monthGanzhi = GanZhi(
                stem = STEMS[monthStemIdx],
                branch = BRANCHES[monthBranchIdx],
                combined = STEMS[monthStemIdx] + BRANCHES[monthBranchIdx],
            )
            entries.add(
                CalcEntry(
                    source = source,
                    adjustedYear = adjustedYear,
                    yearGanzhi = yearGanzhi,
                    monthGanzhi = monthGanzhi,
                    corrected = beforeLichun,
                ),
            )
            if (beforeLichun) {
                corrected += 1
            }
        }
        state = CalcState(entries, entries.size, corrected)
        stats = stats.copy(rejectedCount = stats.rejectedCount + rejected)
        reason = null
        when {
            entries.isEmpty() -> {
                stage = CalcStage.Empty
                lastMark = CalcMark.PLAIN
            }
            rejected > 0 -> {
                stage = CalcStage.Degraded
                lastMark = CalcMark.DEGRADED
            }
            else -> {
                stage = CalcStage.Ready
                lastMark = CalcMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = CalcState(emptyList(), 0, 0)
        stage = CalcStage.Failed
        this.reason = reason
        lastMark = CalcMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = CalcState(emptyList(), 0, 0)
        stage = CalcStage.Empty
        reason = null
        lastMark = CalcMark.PLAIN
    }

    private fun ganzhiOf(year: Int): GanZhi {
        val stemIdx = mod(year - 4, STEM_COUNT)
        val branchIdx = mod(year - 4, BRANCH_COUNT)
        return GanZhi(
            stem = STEMS[stemIdx],
            branch = BRANCHES[branchIdx],
            combined = STEMS[stemIdx] + BRANCHES[branchIdx],
        )
    }

    private fun mod(value: Int, base: Int): Int = ((value % base) + base) % base

    companion object {
        private const val MONTH_MIN: Int = 1
        private const val MONTH_MAX: Int = 12
        private const val DAY_MIN: Int = 1
        private const val DAY_MAX: Int = 31
        private const val MONTH_JAN: Int = 1
        private const val MONTH_FEB: Int = 2

        /** 立春近似日（二月四日），此前仍按上一年丑月归算。 */
        const val LICHUN_DAY: Int = 4

        private const val STEM_COUNT: Int = 10
        private const val BRANCH_COUNT: Int = 12
        private const val BRANCH_YIN: Int = 2
        private const val BRANCH_CHOU: Int = 11

        /** 十天干。 */
        private val STEMS: List<String> = listOf(
            "甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸",
        )

        /** 十二地支，子起。 */
        private val BRANCHES: List<String> = listOf(
            "子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥",
        )

        /** 五虎遁：年干 → 寅月天干序，甲己起丙、乙庚起戊，依此类推。 */
        private val YIN_STEM: List<Int> = listOf(2, 4, 6, 8, 0, 2, 4, 6, 8, 0)
    }
}
