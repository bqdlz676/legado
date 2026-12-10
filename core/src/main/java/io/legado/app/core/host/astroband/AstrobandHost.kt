package io.legado.app.core.host.astroband

/**
 * 节气分段状态机迁移器（纯 JVM，可单测）。
 *
 * 分段要点（对应派单主题：节气分段）：
 * - 年内日序 1..365，二十四节气等距切分；日序越界先夹紧再落段；
 * - 段内进度 = (日序 - 段首) * 100 / (段长)，向下取整并夹紧到 0..100；
 * - 任一夹紧即落 Degraded 并计 clampedCount；空输入落 Empty；源缺失落 Failed。
 */
class AstrobandHost {

    /** 当前分段快照（不可变，外部只读）。 */
    var state: BandState = BandState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: BandStage = BandStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BandMark = BandMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AstrobandStats = AstrobandStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么收口在这一个分派：日序夹紧、落段与进度折算只此一处改内部字段，
     * 外部不直接置 stage/state，保证 Ready/Degraded/Empty/Failed 四态迁移口径一致。
     */
    fun dispatch(event: AstrobandEvent): BandState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AstrobandEvent.DataReady -> onDataReady(event.days)
            is AstrobandEvent.DataMissing -> onDataMissing(event.reason)
            AstrobandEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(days: List<Int>) {
        val entries = mutableListOf<BandEntry>()
        var clamped = 0
        days.forEach { day ->
            val fixed = clampInt(day, DAY_MIN, DAY_MAX)
            val wasClamped = fixed != day
            val term = termAt(fixed)
            val progress = progressOf(term, fixed)
            entries.add(
                BandEntry(
                    source = DayPoint(dayOfYear = day),
                    day = fixed,
                    termIndex = term.index,
                    termName = term.name,
                    progress = progress,
                    clamped = wasClamped,
                ),
            )
            if (wasClamped) {
                clamped += 1
            }
        }
        state = BandState(entries, entries.size, clamped)
        stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        reason = null
        when {
            entries.isEmpty() -> {
                stage = BandStage.Empty
                lastMark = BandMark.PLAIN
            }
            clamped > 0 -> {
                stage = BandStage.Degraded
                lastMark = BandMark.DEGRADED
            }
            else -> {
                stage = BandStage.Ready
                lastMark = BandMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = BandState(emptyList(), 0, 0)
        stage = BandStage.Failed
        this.reason = reason
        lastMark = BandMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = BandState(emptyList(), 0, 0)
        stage = BandStage.Empty
        reason = null
        lastMark = BandMark.PLAIN
    }

    private fun termAt(day: Int): Term {
        for (term in TERMS) {
            if (day >= term.startDay && day <= term.endDay) {
                return term
            }
        }
        return TERMS.last()
    }

    private fun progressOf(term: Term, day: Int): Int {
        val length = term.endDay - term.startDay
        if (length <= 0) {
            return PROGRESS_MAX
        }
        val raw = (day - term.startDay) * PROGRESS_MAX / length
        return clampInt(raw, PROGRESS_MIN, PROGRESS_MAX)
    }

    private fun clampInt(value: Int, min: Int, max: Int): Int =
        when {
            value < min -> min
            value > max -> max
            else -> value
        }

    companion object {
        /** 年内日序下界（含）。 */
        const val DAY_MIN: Int = 1

        /** 年内日序上界（含），平年 365 天。 */
        const val DAY_MAX: Int = 365

        private const val PROGRESS_MIN: Int = 0
        private const val PROGRESS_MAX: Int = 100

        /** 二十四节气名，立春起顺次排布。 */
        private val NAMES: List<String> = listOf(
            "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
            "立夏", "小满", "芒种", "夏至", "小暑", "大暑",
            "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
            "立冬", "小雪", "大雪", "冬至", "小寒", "大寒",
        )

        /** 由 365 天等距切分的节气区间，末段收口到 365。 */
        val TERMS: List<Term> = buildList {
            NAMES.forEachIndexed { index, name ->
                val start = DAY_MIN + index * DAY_MAX / NAMES.size
                val end = if (index == NAMES.size - 1) {
                    DAY_MAX
                } else {
                    DAY_MIN + (index + 1) * DAY_MAX / NAMES.size - 1
                }
                add(Term(index = index, name = name, startDay = start, endDay = end))
            }
        }
    }
}
