package io.legado.app.help.data

import io.legado.app.core.data.health.DataHealthReport
import io.legado.app.core.data.health.HealthDigest
import io.legado.app.core.data.health.Issue

/**
 * 数据馆体检读数。
 *
 * 为什么需要它：数据馆页 / 设置状态区原先只认运行期 `missSnapshot`（用到哪缺到哪才记一条），
 * 首轮体检报告（`HealthEntry.lastReport()`）在场后，缺失口径应优先对账全库的报告结论；
 * 入口缺席或尚未体检时再回落运行期快照，两条分支都不出空白、不造假数据。
 *
 * @param summaryLine 报告一句话摘要；回落快照口径下不造体检文案，返 null 由页面按既有空态呈现。
 * @param missingPaths 缺失成员路径：报告 Missing 桶的代表路径 + 保留明细；兜底为 missSnapshot 全量。
 * @param fromReport true = 读数来自首轮体检报告；false = 回落 missSnapshot 兜底。
 */
internal data class HealthRead(
    val summaryLine: String?,
    val missingPaths: List<String>,
    val fromReport: Boolean,
)

/**
 * 报告优先、快照兜底的纯函数收口。
 *
 * 边界口径：本件不触达 `HealthBootstrap` 全局态、不读盘不联网，报告与快照都由调用方注入，
 * 两条分支可在纯 JVM 单测里逐例核对；报告为 null 时返回的快照分支与既有 missSnapshot 语义一致。
 *
 * @param report `HealthEntry.lastReport()`；null 表示入口缺席或尚未体检。
 * @param missSnapshot `DataAssets.missSnapshot()` 运行期缺失路径兜底。
 */
internal fun resolveHealthRead(
    report: DataHealthReport?,
    missSnapshot: List<String>,
): HealthRead {
    if (report != null) {
        val paths = report.issues
            .filter { it.level == Issue.LEVEL_MISSING }
            .flatMap { listOf(it.path) + it.samples }
            .filter { it.isNotEmpty() }
            .distinct()
        return HealthRead(
            summaryLine = HealthDigest.oneLineSummary(report),
            missingPaths = paths,
            fromReport = true,
        )
    }
    return HealthRead(
        summaryLine = null,
        missingPaths = missSnapshot.distinct(),
        fromReport = false,
    )
}
