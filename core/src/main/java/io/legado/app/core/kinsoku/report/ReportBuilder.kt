package io.legado.app.core.kinsoku.report

/**
 * 报告组装：把候选序号、调整前位置、调整后位置三张表配对成记录。
 */
object ReportBuilder {

    /**
     * 三表长度不等时按最短表截断，不抛异常：容忍上游脏数据，避免单点长度不一致拖垮整份报告。
     */
    fun build(indexes: List<Int>, fromList: List<Int>, toList: List<Int>): AdjustReport {
        val n = minOf(indexes.size, fromList.size, toList.size)
        val records = ArrayList<AdjustRecord>(n)
        for (i in 0 until n) {
            records.add(AdjustRecord(indexes[i], fromList[i], toList[i]))
        }
        return AdjustReport(records)
    }
}
