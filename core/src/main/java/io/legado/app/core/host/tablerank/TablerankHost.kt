package io.legado.app.core.host.tablerank

/**
 * 列语义判别宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 数值率：单元格匹配整数或小数样式；日期率：匹配年-月-日 / 年/月/日 / 年月日样式。
 * - 主键列取唯一率最高者；排序列取数值率与日期率之和最高者；并列均取下标较小列。
 * - 综合分普遍低于阈值记 [TablerankState.Degraded]，仍给尽力而为的键位。
 * - 表头为空、行宽不齐判非法，落 [TablerankState.Failed]；无数据行落 [TablerankState.Empty]。
 */
sealed interface TablerankState {

    /** 判别正常，信号充分。 */
    data class Ready(
        val columns: List<ColumnScore>,
        val primaryKey: Int,
        val sortKey: Int,
    ) : TablerankState

    /** 判别完成但信号偏弱：[weak] 为 true 表示各列综合分均低于阈值。 */
    data class Degraded(
        val columns: List<ColumnScore>,
        val primaryKey: Int,
        val sortKey: Int,
        val weak: Boolean,
    ) : TablerankState

    /** 无数据行，链路正常。 */
    data object Empty : TablerankState

    /** 入参非法：携带可读原因，等待下一次判别恢复。 */
    data class Failed(
        val reason: String,
    ) : TablerankState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [TablerankState] 一一对应。 */
enum class TablerankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 判别宿主：一次 [probe] 调用迁移一次状态；统计只读累计，不参与列分判定。
 */
class TablerankHost {

    private var stats: TablerankStats = TablerankStats.Empty

    private var state: TablerankState = TablerankState.Empty

    /**
     * 判别 [frame]，调用时刻 [nowMs] 由外部传入。返回迁移后的状态；非法入参不抛异常，落 Failed。
     * 为什么判别收口在这一个入口：列分加权、主键/排序键选取与弱信号降级只此一处改内部快照，
     * 外部不就地改列分与键位，保证 Ready/Degraded/Empty/Failed 四态口径一致。
     */
    fun probe(frame: TableFrame, nowMs: Long): TablerankState {
        stats = stats.bumpProbe(nowMs)
        val invalid = validate(frame)
        if (invalid != null) {
            state = TablerankState.Failed(invalid)
            stats = stats.bumpMiss()
            return state
        }
        if (frame.rows.isEmpty()) {
            state = TablerankState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val columns = frame.headers.indices.map { index -> scoreColumn(frame, index) }
        val primaryKey = argmax(columns) { it.uniqueRate }
        val sortKey = argmax(columns) { it.numericRate + it.dateRate }
        // 单行样本不足以判定「普遍低分」：唯一率恒为 1.0，弱信号判定需 ≥2 行对照，单行不计 weak。
        val weak = frame.rows.size > 1 && columns.all { it.score < WEAK_SCORE }
        state = if (weak) {
            TablerankState.Degraded(columns, primaryKey, sortKey, weak = true)
        } else {
            TablerankState.Ready(columns, primaryKey, sortKey)
        }
        stats = stats.bumpHit(columns.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): TablerankState = state

    /** 当前宿主显式状态。 */
    fun stage(): TablerankStage = when (state) {
        is TablerankState.Ready -> TablerankStage.Ready
        is TablerankState.Degraded -> TablerankStage.Degraded
        is TablerankState.Empty -> TablerankStage.Empty
        is TablerankState.Failed -> TablerankStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TablerankStats = stats

    private fun validate(frame: TableFrame): String? {
        if (frame.headers.isEmpty()) return "headers must not be empty"
        for ((index, row) in frame.rows.withIndex()) {
            if (row.size != frame.headers.size) {
                return "row $index width mismatch: ${row.size} != ${frame.headers.size}"
            }
        }
        return null
    }

    private fun scoreColumn(frame: TableFrame, index: Int): ColumnScore {
        val values = frame.rows.map { it[index].trim() }
        val total = values.size
        var numeric = 0
        var date = 0
        for (value in values) {
            if (NUMERIC.matches(value)) numeric += 1
            if (DATE.matches(value)) date += 1
        }
        val distinct = values.distinct().size
        val numericRate = numeric.toDouble() / total
        val dateRate = date.toDouble() / total
        val uniqueRate = distinct.toDouble() / total
        val score = WEIGHT_NUMERIC * numericRate + WEIGHT_DATE * dateRate + WEIGHT_UNIQUE * uniqueRate
        return ColumnScore(
            index = index,
            header = frame.headers[index],
            numericRate = numericRate,
            dateRate = dateRate,
            uniqueRate = uniqueRate,
            score = score,
        )
    }

    private fun argmax(columns: List<ColumnScore>, selector: (ColumnScore) -> Double): Int {
        var best = 0
        var bestValue = Double.NEGATIVE_INFINITY
        for (column in columns) {
            val value = selector(column)
            if (value > bestValue) {
                bestValue = value
                best = column.index
            }
        }
        return best
    }

    companion object {
        private const val WEIGHT_NUMERIC = 0.5
        private const val WEIGHT_DATE = 0.3
        private const val WEIGHT_UNIQUE = 0.2
        private const val WEAK_SCORE = 0.34

        /** 整数或小数样式：可带正负号，小数部分可省。 */
        private val NUMERIC = Regex("^[+-]?\\d+(\\.\\d+)?$")

        /** 日期样式：年-月-日 / 年/月/日 / 年月日（日可带「日」尾缀）。 */
        private val DATE = Regex("^\\d{4}[-/年]\\d{1,2}[-/月]\\d{1,2}日?$")
    }
}
