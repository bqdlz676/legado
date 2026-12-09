package io.legado.app.help.data

import io.legado.app.constant.AppLog
import io.legado.app.core.bootstrap.BootResult
import io.legado.app.core.bootstrap.CoreBootstrap
import io.legado.app.core.bootstrap.CoreServices
import io.legado.app.core.bootstrap.CoreWiringTable
import io.legado.app.core.bootstrap.DomainReport
import io.legado.app.core.bootstrap.DomainStatus
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.pack.PackDiskPort
import io.legado.app.utils.getPrefLong
import io.legado.app.utils.putPrefLong
import splitties.init.appCtx
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * App 侧内核装配运行时门面：把 core 的 [CoreBootstrap] 装配结果收口成全 App 可取用的单例。
 *
 * 为什么单独成件：core 启动器只负责按表逐域接线，「装配结果由谁持有、何时触发、失败如何留痕」
 * 是 App 层口径；本件挂在既有后台协程里触发，主线程零阻塞，别处（UI / 气泡 / 检索 / 纪年）
 * 直接读 [services] 拿只读门面，不各自 new 内核器官。
 *
 * 失败口径：core 内部已逐域 try/catch（一个域抛异常只落该域 Failed，不穿透兄弟域）；
 * 本件再包一层整体兜底——接缝构造、日志回写、偏好回写任一步异常都不向 App 启动链穿透，
 * 表现为「对应槽位为 null + 一条 AppLog」，其余照常；绝不把装配失败记成成功。
 *
 * 线程口径：[boot] 由 App 的 IO 后台协程调用；[AtomicBoolean] 防并发重入，成功后锁定不重复装配。
 */
object CoreRuntime {

    /** 上一轮各域实测毫秒的偏好键前缀：回喂下一轮预算闸，避免 1500ms 单域预算闸形同虚设。 */
    private const val ELAPSED_KEY_PREFIX = "core_bootstrap_elapsed_"

    /** 装配进行 / 完成标记：CAS 防重入；整体失败时复位放行，供后续调用重试，成功后保持锁定。 */
    private val running = AtomicBoolean(false)

    @Volatile
    private var servicesInternal: CoreServices? = null

    @Volatile
    private var lastResultInternal: BootResult? = null

    /** 装配出的只读门面；未装配 / 整体失败时为 null，上层见 null 走自己的降级出口，不得放假实现。 */
    val services: CoreServices? get() = servicesInternal

    /** 最近一轮装配结论（门面 + 逐域报告 + 最低保障自检）；未跑过为 null。 */
    val lastResult: BootResult? get() = lastResultInternal

    /**
     * 幂等装配入口。
     *
     * 为什么放后台：调用方在 App 既有 IO 后台协程里挂本入口，装配期读表 / 解析不碰主线程；
     * 重复调用直接返回，不二次触达内核。任一步异常都被 [runCatching] 收口：缺件、磁盘不可写、
     * 单域构造失败只落对应空槽与日志，不让 App 启动失败或崩溃。
     */
    fun boot() {
        // 先占坑：并发第二次进入直接返回；整体失败时在 onFailure 复位，成功后保持锁定。
        if (!running.compareAndSet(false, true)) return

        runCatching {
            // 接缝装配：资产源走 DataAssets 的包优先链（内置回落、缺件返 null 并记 miss），
            // 落盘口用生产实现 FilePackDisk，根目录 filesDir，与数据包索引同一块物理分区。
            val assets: AssetSource = DataAssetsAssetSource
            val disk: PackDiskPort = FilePackDisk(appCtx.filesDir)
            val degradationLog = DegradationLog()

            // 预算耗时：上一轮各域实测毫秒回喂本轮闸门；首启无历史记录按空表，core 口径 0 不判超预算。
            val priorElapsed = loadPriorElapsed()

            // 整轮计时用 nanoTime；逐域毫秒由 core 执行器内部 nanoTime 测得并写回报告。
            val startedNano = System.nanoTime()
            val result = CoreBootstrap.boot(
                assets = assets,
                degradationLog = degradationLog,
                disk = disk,
                // 平台内存预算快照本轮未采集；core 口径 null 表示调用方未给预算，按默认钳制继续装配。
                budget = null,
                elapsedMs = priorElapsed,
            )
            val totalMs = (System.nanoTime() - startedNano) / 1_000_000L

            servicesInternal = result.services
            lastResultInternal = result
            persistElapsed(result)
            report(result, totalMs, degradationLog)
        }.onFailure {
            // 整体兜底：装配段崩断只落日志与空槽，不抛回启动链；复位标记允许后续重试。
            AppLog.put("内核装配整体失败：${it.message ?: it.javaClass.simpleName}", it)
            running.set(false)
        }
    }

    /** 逐域结论 + 自检 + 降级记录写 AppLog：失败域点名带原因，不只丢一个 boolean。 */
    private fun report(result: BootResult, totalMs: Long, degradationLog: DegradationLog) {
        val reports = result.report.domains

        val perDomain = reports.joinToString("；") { r ->
            // 跨模块属性不能 smart cast：先落局部 val 再用，否则 is 判定后仍按父类型取值。
            val status = r.status
            val statusText = when (status) {
                DomainStatus.Wired -> "接上"
                is DomainStatus.Skipped -> "跳过（${status.reason}）"
                is DomainStatus.Failed -> "失败（${status.reason}）"
            }
            "${r.domain}: $statusText（${r.elapsedMs}ms）"
        }
        AppLog.put("内核装配逐域结论：$perDomain")

        val failed = reports.filter { (it.status as? DomainStatus.Failed) != null }
        if (failed.isNotEmpty()) {
            AppLog.put(
                "内核装配失败域：${failed.joinToString("；") {
                    "${it.domain}（${(it.status as DomainStatus.Failed).reason}）"
                }}",
            )
        }

        val guard = result.guardCheck
        AppLog.put(
            "内核装配自检：${guard.summary}；总耗时 ${totalMs}ms；" +
                "已接上 ${result.report.wiredDomains().size}/${reports.size}",
        )

        val degradation = degradationLog.snapshot()
        if (degradation.isNotEmpty()) {
            AppLog.put(
                "内核装配降级记录：${degradation.joinToString("；") { "${it.path}：${it.reason}" }}",
            )
        }
    }

    /** 读回上一轮各域实测毫秒；无历史记录返空表，不判超预算。 */
    private fun loadPriorElapsed(): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        CoreWiringTable.ORDER.forEach { domain ->
            val ms = runCatching { appCtx.getPrefLong(ELAPSED_KEY_PREFIX + domain, 0L) }.getOrDefault(0L)
            if (ms > 0L) out[domain] = ms
        }
        return out
    }

    /** 把本轮各域实测毫秒落偏好；写失败不回滚内存结论，下次启动以偏好为准重建。 */
    private fun persistElapsed(result: BootResult) {
        result.report.domains.forEach { r: DomainReport ->
            runCatching { appCtx.putPrefLong(ELAPSED_KEY_PREFIX + r.domain, r.elapsedMs) }
        }
    }

    /**
     * 适配对象：把 [DataAssets] 的公共读取口接到 core [AssetSource] 接缝。
     *
     * 为什么写适配：DataAssets 内部包优先源是 private，core 接缝只认 open/exists/bytes 三件套；
     * 本件只做透传，不复制供数次序；缺件 / 读失败口径与 DataAssets 一致，返 null / false / -1，不抛穿透。
     */
    private object DataAssetsAssetSource : AssetSource {
        override fun open(path: String): InputStream? = DataAssets.open(path)
        override fun exists(path: String): Boolean = DataAssets.exists(path)
        override fun bytes(path: String): Long = DataAssets.bytes(path)
    }
}
