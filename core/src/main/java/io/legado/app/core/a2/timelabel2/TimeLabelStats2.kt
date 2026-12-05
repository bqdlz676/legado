package io.legado.app.core.a2.timelabel2

/**
 * 时辰纪年标签画像只读快照：各标签类型计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：标签在时间轴链路持续定型，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 定型轮次
 * @param shichenCount 时辰标签条数
 * @param ganzhiCount 干支标签条数
 * @param reignCount 年号纪年标签条数
 * @param spanCount 年份区间标签条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class TimeLabelStats2(
    val rounds: Int,
    val shichenCount: Int,
    val ganzhiCount: Int,
    val reignCount: Int,
    val spanCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: TimeLabelStats2 = TimeLabelStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：标签定型就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；格式化判定归 [TimeLabeler]。
 */
class TimeLabelStats2Recorder {

    private var rounds = 0
    private var shichen = 0
    private var ganzhi = 0
    private var reign = 0
    private var span = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一个时辰标签。 */
    fun recordShichen(slot: ShichenSlot) {
        rounds++; shichen++; bump(slot.mark)
    }

    /** 上报一个干支标签。 */
    fun recordGanZhi(label: GanZhiLabel2) {
        rounds++; ganzhi++; bump(label.mark)
    }

    /** 上报一个年号纪年标签。 */
    fun recordReign(label: ReignLabel) {
        rounds++; reign++; bump(label.mark)
    }

    /** 上报一个年份区间标签。 */
    fun recordSpan(label: YearSpanLabel) {
        rounds++; span++; bump(label.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TimeLabelStats2 =
        TimeLabelStats2(
            rounds = rounds,
            shichenCount = shichen,
            ganzhiCount = ganzhi,
            reignCount = reign,
            spanCount = span,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
