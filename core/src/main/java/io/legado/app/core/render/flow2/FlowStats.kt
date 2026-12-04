package io.legado.app.core.render.flow2

/**
 * 折行链路画像只读快照：装填次数、超宽独占数、空行数、平均行宽。
 *
 * 口径：计数在装填链路里持续累加，快照冻结一帧，对账基于同一帧数字。
 *
 * @param wrapCalls 装填调用次数
 * @param overflowAlone 单词超宽独占一行的次数
 * @param emptyLines 全空白行条数
 * @param averageLineWidth 已记录行的平均实占宽；无行记 0
 */
data class FlowStats2(
    val wrapCalls: Long,
    val overflowAlone: Long,
    val emptyLines: Long,
    val averageLineWidth: Double,
) {

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: FlowStats2 = FlowStats2(0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：装填事件与行宽就地上报，[snapshot] 冻结一帧。
 * 本层只计数与求均值，折行归 [Box2]、摊白归 [Justify2]。
 */
class FlowStats2Recorder {

    private var wrapCalls = 0L
    private var overflowAlone = 0L
    private var emptyLines = 0L
    private var lineSum = 0.0
    private var lineCount = 0L

    /** 上报一次装填；overflowAlone 为本轮超宽独占词数，emptyLines 为本轮空行数。 */
    fun recordWrap(overflowAlone: Long, emptyLines: Long) {
        wrapCalls++
        this.overflowAlone += overflowAlone
        this.emptyLines += emptyLines
    }

    /** 上报一条成品行的实占宽。 */
    fun recordLine(width: Double) {
        lineSum += width
        lineCount++
    }

    /** 冻结当前计数为只读快照；无行时平均宽记 0，不除零。 */
    fun snapshot(): FlowStats2 = FlowStats2(
        wrapCalls = wrapCalls,
        overflowAlone = overflowAlone,
        emptyLines = emptyLines,
        averageLineWidth = if (lineCount == 0L) 0.0 else lineSum / lineCount,
    )
}
