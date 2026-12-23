package io.legado.app.core.data.health

/**
 * 体检一句话摘要：供状态栏 / 日志直接落文案；只出件数，不出百分比。
 *
 * 为什么独立件：文案口径要在多处复用且不许漂移，收口一处；后续改话术只动本件，
 * 探针与入口不跟着改。任何分支都不拼 `%` 字符（单测锁死此口径）。
 */
object HealthDigest {

    /**
     * 一句话人话摘要，例如「1611 件中 1607 件正常，3 件字节漂移，1 件缺文件」。
     *
     * 分段次序：总数与正常数 → 字节漂移 → 未登记 → 缺文件 → 域超时；段间逗号连接，
     * 空汇总（未探测到资产）回落固定文案，不出「0 件中 0 件正常」这种噪声句。
     */
    fun oneLineSummary(report: DataHealthReport): String {
        val summary = report.summary
        if (summary.totalFiles == 0) return "未探测到数据资产。"

        val segments = mutableListOf("${summary.totalFiles} 件中 ${summary.healthyFiles} 件正常")
        val drifted = report.domains.sumOf { it.drifted }
        val unlisted = report.domains.sumOf { it.unlisted }
        val timeouts = report.issues.count { it.level == Issue.LEVEL_TIMEOUT }

        if (drifted > 0) segments += "${drifted} 件字节漂移"
        if (unlisted > 0) segments += "${unlisted} 件未登记"
        if (summary.missingFiles > 0) segments += "${summary.missingFiles} 件缺文件"
        if (timeouts > 0) segments += "${timeouts} 个域探测超时"

        return segments.joinToString("，") + "。"
    }
}
