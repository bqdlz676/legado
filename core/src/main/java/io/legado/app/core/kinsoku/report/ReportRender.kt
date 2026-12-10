package io.legado.app.core.kinsoku.report

/**
 * 报告渲染：把调整报告转成逐行可读文本，顺序与记录列表一致，稳定可复现。
 */
object ReportRender {

    /**
     * 移动点输出「第N点 from→to」；未移动点输出「第N点 保持 from」。
     * N 从 1 起按记录顺序编号，空报告返回空列表。
     */
    fun render(report: AdjustReport): List<String> {
        val out = ArrayList<String>(report.records.size)
        report.records.forEachIndexed { i, record ->
            val label = "第${i + 1}点"
            val line = if (record.from != record.to) {
                "$label ${record.from}→${record.to}"
            } else {
                "$label 保持 ${record.from}"
            }
            out.add(line)
        }
        return out
    }
}
