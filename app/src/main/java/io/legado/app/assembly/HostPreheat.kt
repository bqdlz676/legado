package io.legado.app.assembly

import android.content.Context
import io.legado.app.constant.AppLog

/**
 * 装配层冷启动预热：在后台把目录里的 host 真跑一遍，并把指标落盘。
 *
 * 为什么放在 Application 而不是器谱页：器谱页只有用户点进「其它 → 器谱」才跑，
 * 那等于 99% 的设备上这 2236 个状态机永远没执行过。预热让它在每次冷启动（有节流）就跑。
 *
 * 节流：6 小时内跑过就跳过。2236 个类反射装配不是零成本，不能被每次切进程都收一遍。
 * 失败：整批失败只记日志；单条失败已经由 [HostBus] 收口成 [HostBus.Executed]。
 */
object HostPreheat {

    /** 6 小时：一天最多四次，够新数据，又不至于每次冷启动都扫全表。 */
    private const val MIN_INTERVAL_MS = 6L * 60 * 60 * 1000

    /** 预热是否已在本进程跑过（器谱页据此判断要不要等）。 */
    @Volatile
    var lastReport: HostBus.ExecReport? = null
        private set

    /**
     * 在 IO 线程调用。返回本次执行汇总；被节流跳过时返回 null。
     */
    fun run(context: Context): HostBus.ExecReport? {
        val store = HostMetricsStore(HostMetricsStore.fileFor(context.filesDir))
        val file = HostMetricsStore.fileFor(context.filesDir)
        val now = System.currentTimeMillis()

        // 节流判定：文件新鲜就读回旧结果，不重复扫。
        if (file.exists() && now - file.lastModified() < MIN_INTERVAL_MS) {
            val cached = store.load()
            lastReport = HostBus.ExecReport(
                total = cached.total,
                executed = cached.executed,
                ok = cached.ok,
                failed = cached.failed,
                totalMs = cached.totalMs,
                failures = emptyList()
            )
            return null
        }

        // 按域累计「真的执行过几条」：器谱页据此看出哪个域一次都没跑，
        // 不再拿目录里登记了几条冒充执行数（登记数不等于执行数）。
        val executedByDomain = HashMap<String, Int>()
        val domainOfPkg = HashMap<String, String>()
        for (entry in HostRuntime.entries()) {
            domainOfPkg[entry.pkg] = entry.domain.ifBlank { "unknown" }
        }
        val report = HostBus.executeAll(
            onProgress = { _, _, result ->
                val domain = domainOfPkg[result.pkg] ?: "unknown"
                executedByDomain[domain] = (executedByDomain[domain] ?: 0) + 1
            }
        )
        store.saveFrom(report, executedByDomain)
        lastReport = report
        AppLog.put("装配层预热完成：执行 ${report.executed}/${report.total}，成功 ${report.ok}，失败 ${report.failed}，耗时 ${report.totalMs}ms")
        return report
    }

}
