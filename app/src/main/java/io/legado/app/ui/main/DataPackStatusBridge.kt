package io.legado.app.ui.main

import io.legado.app.core.data.health.HealthBootstrap
import io.legado.app.core.data.health.Issue
import io.legado.app.core.pack.PackTier
import io.legado.app.help.data.DataAssets
import io.legado.app.help.data.PackRow
import io.legado.app.help.data.PackRuntime
import io.legado.app.help.data.resolveHealthRead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 数据包状态条目（设置 / 管理页数据状态区只读快照）。
 *
 * @param missing 缺口口径：清单成员在场缺失，或未安装的非 P0 片（P0 随包内置，按可用口径呈现）。
 */
data class DataPackStatusItem(
    val packId: String,
    val title: String,
    val tierLabel: String,
    val bytes: Long,
    val installed: Boolean,
    val chosen: Boolean,
    val missing: Boolean,
)

/**
 * 设置 / 管理页数据状态区接入件。
 *
 * 只读快照由 [PackRuntime.rows] 现算；动作（勾选 / 跑一批）转交 [PackRuntime]，
 * 本件不持下载器 / 安装器状态。清单装配异常时运行时已回落空表，本件再兜一层空快照，
 * 不出空白态、不抛穿透到页面。
 */
object DataPackStatusBridge {

    /** 缺口片：成员在场缺失，或未安装的非 P0 片。 */
    fun missingItems(): List<DataPackStatusItem> = snapshot().filter { it.missing }

    /** 全量快照（按清单原始次序）。 */
    fun snapshot(): List<DataPackStatusItem> = runCatching {
        PackRuntime.rows().map { it.toItem() }
    }.getOrDefault(emptyList())

    /** 是否存在缺口片：供设置页入口点亮提示，不必遍历全表。 */
    fun hasMissing(): Boolean = missingItems().isNotEmpty()

    /** 缺口片数量。 */
    fun missingCount(): Int = missingItems().size

    /**
     * 漂移桶路径全量清单：报告 Drifted 桶代表路径 + 保留明细；入口缺席 / 尚未体检 / 异常返空列表。
     * 漂移桶无运行期快照兜底（missSnapshot 只记在场缺失），空桶即空列表，不造路径冒充降级。
     */
    fun driftPaths(): List<String> = issuePaths(Issue.LEVEL_DRIFTED)

    /**
     * 未登记桶路径全量清单：报告 Unlisted 桶代表路径 + 保留明细；缺席 / 异常返空列表，口径同上。
     */
    fun unregisteredPaths(): List<String> = issuePaths(Issue.LEVEL_UNLISTED)

    /**
     * 超时桶路径全量清单：报告 Timeout 桶代表路径 + 保留明细；缺席 / 异常返空列表，口径同上。
     */
    fun timeoutPaths(): List<String> = issuePaths(Issue.LEVEL_TIMEOUT)

    /**
     * 按级别归集报告同因组明细：代表路径 + samples 全量保序去重；报告缺席 / 任一段异常返空列表。
     * 归集口径与 [resolveHealthRead] 的 Missing 桶一致（同因合并、代表路径在前、空串剔除、distinct）。
     */
    private fun issuePaths(level: String): List<String> = runCatching {
        val report = HealthBootstrap.entry()?.lastReport() ?: return emptyList()
        report.issues
            .filter { it.level == level }
            .flatMap { listOf(it.path) + it.samples }
            .filter { it.isNotEmpty() }
            .distinct()
    }.getOrDefault(emptyList())

    /**
     * 缺失成员路径全量清单：报告 Missing 桶优先，入口缺席 / 尚未体检回落运行期 missSnapshot；
     * 供设置页明细弹层展开全量，不再按条数截断。任一段异常兜底快照链，不出空集假装完好。
     */
    fun missingPaths(): List<String> = runCatching {
        resolveHealthRead(
            report = HealthBootstrap.entry()?.lastReport(),
            missSnapshot = DataAssets.missSnapshot(),
        ).missingPaths
    }.getOrElse { DataAssets.missSnapshot() }

    /**
     * 重新体检：IO 调度器触发已登记入口跑一轮全域对账并回读一句话摘要。
     * 入口缺席（未启动 / 装配失败）返 null；探测异常返人读失败文案，不抛穿透到页面。
     * 本动作只触发既有 `HealthEntry.refresh()`，不另建探针、不重复装配入口。
     */
    suspend fun reinspect(): String? = withContext(Dispatchers.IO) {
        val entry = runCatching { HealthBootstrap.entry() }.getOrNull() ?: return@withContext null
        runCatching { entry.refresh() }
            .map { entry.oneLineSummary() }
            .getOrElse { "体检异常：${it.message ?: it.javaClass.simpleName}" }
    }

    /** 勾选一片纳入下一批下载；持久化与选择集注入归 [PackRuntime.setChosen]。 */
    fun setChosen(packId: String, chosen: Boolean) {
        runCatching { PackRuntime.setChosen(packId, chosen) }
    }

    /** 跑一批（IO 调度器）；返回人读结论，失败原因留 [PackRuntime.lastError]。 */
    suspend fun runBatch(): String = withContext(Dispatchers.IO) {
        runCatching { PackRuntime.runOnce() }.getOrDefault("数据包批次执行失败")
    }

    private fun PackRow.toItem(): DataPackStatusItem = DataPackStatusItem(
        packId = packId,
        title = title,
        tierLabel = tier.label(),
        bytes = bytes,
        installed = installed,
        chosen = chosen,
        missing = missing || (!installed && tier != PackTier.P0),
    )

    private fun PackTier.label(): String = when (this) {
        PackTier.P0 -> "内置"
        PackTier.P1 -> "基础语料"
        PackTier.P2 -> "闲时增量"
        PackTier.P3 -> "按需"
    }
}
