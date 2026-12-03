package io.legado.app.core.pack

import io.legado.app.core.data.source.DegradationLog

/** 单片进度状态机：排队 → 下载 → 校验 → 安装 → 完成 / 失败 / 取消。 */
enum class PackState {
    Queued,
    Downloading,
    Verifying,
    Installing,
    Done,
    Failed,
    Cancelled,
}

/**
 * 不可变进度快照：编排器每推进一步发一份，UI 层只订阅不改内部状态。
 *
 * @param downloaded 已落盘字节（下载期口径；校验 / 安装阶段等于全片字节）。
 * @param total 全片字节（清单口径）。
 */
data class PackProgress(
    val packId: String,
    val downloaded: Long,
    val total: Long,
    val state: PackState,
)

/**
 * 批次编排器：取 Planner 结论，逐片走「下载 → 校验 → 安装」链路，进度打成不可变快照回调。
 *
 * 故障隔离：单片失败只进失败表并记降级日志，不中断其余片；串行消费本批规划，
 * 并发度（契约第六节并发 3）留待后续闲时调度单接入，本件不臆造线程池。
 *
 * 选择热更新：[updateSelection] 换一份新选择态；当前在批片若被撤选，下载探针立即停流，
 * .part 断点保留；新选中的片不插队当前批，随下一次 [runBatch] 进入。
 */
class PackScheduler(
    private val manifest: PackManifest,
    private val planner: PackPlanner,
    private val downloader: RangeDownloader,
    private val installer: PackInstaller,
    private val store: PackStore,
    /** packId → 下载地址；装配层接发布页台账，内核不拼分发域名。 */
    private val urlOf: (PackSpec) -> String = { spec -> "packs/${spec.packId}.bin" },
    private val onProgress: (PackProgress) -> Unit = {},
    private val degradationLog: DegradationLog = DegradationLog(),
    selection: PackSelection = PackSelection.empty(),
) {
    @Volatile
    private var currentSelection: PackSelection = selection

    /**
     * 运行期更新用户选择；正在下的片由取消探针在下一块边界停流，新选择随下一批生效。
     */
    fun updateSelection(new: PackSelection) {
        currentSelection = new
    }

    /**
     * 一批执行结论：完成片 / 失败片及原因 / 取消片 / 推迟片及原因。
     *
     * @param completed 成功落位的 packId，按完成次序。
     * @param failed 失败片 packId → 原因；不影响其余片继续。
     * @param cancelled 被撤选取消的 packId；断点保留，下次选中可续传。
     * @param deferred 规划阶段推迟片，原样搬运 Planner 结论。
     */
    data class SchedulerResult(
        val completed: List<String>,
        val failed: Map<String, String>,
        val cancelled: List<String>,
        val deferred: Map<String, String>,
    )

    /** 跑一批：规划 → 逐片下载安装；任何一片失败 / 取消不阻断后续片。 */
    fun runBatch(network: NetworkState, power: PowerState): SchedulerResult {
        val plan = planner.plan(
            manifest, store.installedIds(), network, power, currentSelection,
        )
        val completed = ArrayList<String>()
        val failed = LinkedHashMap<String, String>()
        val cancelled = ArrayList<String>()

        for (spec in plan.downloads) {
            runCatching { installOne(spec) }
                .onFailure { error ->
                    val reason = "编排异常：${error.message ?: error.javaClass.simpleName}"
                    failed[spec.packId] = reason
                    degradationLog.record("pack/${spec.packId}", reason)
                    onProgress(PackProgress(spec.packId, spec.bytes, spec.bytes, PackState.Failed))
                }
                .onSuccess { outcome ->
                    when (outcome) {
                        is InstallOutcome.Done -> completed.add(spec.packId)
                        is InstallOutcome.Cancelled -> cancelled.add(spec.packId)
                        is InstallOutcome.Failed -> {
                            failed[spec.packId] = outcome.reason
                            degradationLog.record("pack/${spec.packId}", outcome.reason)
                        }
                    }
                }
        }
        return SchedulerResult(completed, failed, cancelled, plan.deferred)
    }

    /** 单片链路：下载 → 校验安装；下载失败 / 取消不进安装器。 */
    private fun installOne(spec: PackSpec): InstallOutcome {
        onProgress(PackProgress(spec.packId, 0L, spec.bytes, PackState.Queued))
        val part = PackLayout.part(spec.packId)
        val isCancelled = { !currentSelection.isChosen(spec.packId) }

        val download = downloader.download(
            spec = spec,
            url = urlOf(spec),
            partPath = part,
            onProgress = { downloaded, total ->
                onProgress(PackProgress(spec.packId, downloaded, total, PackState.Downloading))
            },
            isCancelled = isCancelled,
        )
        when (download) {
            is DownloadOutcome.Done -> Unit
            is DownloadOutcome.Cancelled -> {
                val reason = "已取消：用户撤选，断点保留待续传"
                degradationLog.record("pack/${spec.packId}", reason)
                onProgress(PackProgress(spec.packId, download.bytes, spec.bytes, PackState.Cancelled))
                return InstallOutcome.Cancelled(spec.packId, reason)
            }
            is DownloadOutcome.Failed -> {
                val reason = "下载失败（${download.attempts} 次尝试）：${download.reason}"
                degradationLog.record("pack/${spec.packId}", reason)
                onProgress(PackProgress(spec.packId, spec.bytes, spec.bytes, PackState.Failed))
                return InstallOutcome.Failed(spec.packId, reason)
            }
        }

        onProgress(PackProgress(spec.packId, spec.bytes, spec.bytes, PackState.Verifying))
        val outcome = installer.install(spec)
        val state = if (outcome is InstallOutcome.Done) PackState.Done else PackState.Failed
        onProgress(PackProgress(spec.packId, spec.bytes, spec.bytes, state))
        return outcome
    }
}
