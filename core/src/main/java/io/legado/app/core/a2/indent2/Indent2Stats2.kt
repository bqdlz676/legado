package io.legado.app.core.a2.indent2

/**
 * indent2 统计画像只读快照：分析轮次、行数、混用 / 修补计数与三态分桶。
 *
 * 为什么用不可变快照：缩进链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param analyzeCount 整份分析次数
 * @param lineCount 累计入账行数
 * @param mixedCount 累计混用空格 / 制表符行数
 * @param repairedCount 累计层级跳变修补行数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class Indent2Stats2(
    val rounds: Int,
    val analyzeCount: Int,
    val lineCount: Int,
    val mixedCount: Int,
    val repairedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Indent2Stats2 = Indent2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分析回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；单位推断 / 层级修补 / 行宽分布归 [IndentKernel2]。
 */
class Indent2Stats2Recorder {

    private var rounds = 0
    private var analyze = 0
    private var lines = 0
    private var mixed = 0
    private var repaired = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Indent2Probe2) {
        when (mark) {
            Indent2Probe2.ASSUMED -> assumed++
            Indent2Probe2.CLAMPED -> clamped++
            Indent2Probe2.INVALID -> invalid++
            Indent2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次整份分析回执。 */
    fun recordReport(report: Indent2Report2) {
        rounds++
        analyze++
        lines += report.lines.size
        mixed += report.mixedCount
        repaired += report.repairedCount
        bump(report.mark)
    }

    /** 上报一次单位推断回执。 */
    fun recordUnit(unit: Indent2Unit2) {
        rounds++
        bump(unit.mark)
    }

    /** 上报单行缩进回执。 */
    fun recordLine(line: Indent2Line2) {
        rounds++
        lines++
        if (line.mixed) mixed++
        if (line.mark == Indent2Probe2.CLAMPED) repaired++
        bump(line.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Indent2Stats2 = Indent2Stats2(
        rounds = rounds,
        analyzeCount = analyze,
        lineCount = lines,
        mixedCount = mixed,
        repairedCount = repaired,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
