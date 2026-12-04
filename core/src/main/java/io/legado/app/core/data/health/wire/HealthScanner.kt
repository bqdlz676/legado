package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.data.source.ResolvedAsset

/**
 * 扫描取消令牌：接线层在后台触发「停止体检」时置位；探针在下一件开跑前收口。
 *
 * 为什么独立令牌：取消是跨线程信号，置位方与探针方不互相持有引用；令牌本身不可变结论，
 * 只做布尔请求，探针收到后自行收口已扫部分，不做中断式强停。
 */
class ScanCancel {

    @Volatile
    private var requested: Boolean = false

    /** 请求取消；置位后不回滚，探针见位即收口。 */
    fun request() { requested = true }

    /** 是否已请求取消。 */
    fun isRequested(): Boolean = requested
}

/** 单件探针分级结论：对齐 source 层四级降级，另加探针自身异常档。 */
sealed interface ProbeStatus {

    /** 清单登记且字节数相符，在场可读。 */
    object Healthy : ProbeStatus

    /** 在场但清单未登记；降级可读，不自动动作。 */
    object Unlisted : ProbeStatus

    /** 清单在登但字节数不符；在场可读，口径漂移。 */
    object Drifted : ProbeStatus

    /** 文件不在场，无句柄。 */
    object Missing : ProbeStatus

    /** 探针自身异常（解析器抛错 / 无结论）；只记该件，不中断整轮。 */
    data class Error(val reason: String) : ProbeStatus
}

/**
 * 单件探针结果。
 *
 * @param domain 归属域；路径归一化失败的条目不会进入本层（清单摊平时已过域归一）。
 * @param path 清单登记的资产相对路径。
 * @param status 分级结论；[ProbeStatus.Error] 的原因见 [detail]。
 * @param expectedBytes 清单登记字节数；清单未登记为 null。
 * @param actualBytes 在场实测字节数；缺件为 -1，与 0 字节空文件区分。
 * @param shaRegistered 清单是否登记摘要；本层只登记口径，不读全表算哈希（大表流式口径），
 *   深度摘要核对留空闲态由接线层跑。
 * @param detail 降级 / 异常原因文案；Healthy 为 null。
 */
data class ProbeResult(
    val domain: DataDomain,
    val path: String,
    val status: ProbeStatus,
    val expectedBytes: Long?,
    val actualBytes: Long,
    val shaRegistered: Boolean,
    val detail: String?,
)

/**
 * 一轮扫描的封闭报告：逐件结果 + 是否被护栏收口。
 *
 * @param partial true 表示本轮被取消令牌或耗时预算截断，[results] 只含已扫部分，未扫件不入计数。
 * @param stoppedReason 收口原因：`cancel` / `budget`；完整跑完为 null。
 * @param results 已完成探针结果，顺序为方案域序 + 域内条目序。
 * @param selectedTotal 方案入选总件数；与 [results] 长度之差即未扫件数，供上层留痕。
 */
data class HealthReport(
    val partial: Boolean,
    val stoppedReason: String?,
    val results: List<ProbeResult>,
    val selectedTotal: Int,
)

/**
 * 逐件扫描内核：按 [ScanPlan] 入选清单走解析器探针，单件异常隔离，护栏收口出报告。
 *
 * 接缝定位：分级判定归 `AssetResolver.resolve`（存在 / 字节数 / 清单核对），本件只做编排——
 * 取方案条目、跑护栏、隔离异常、收口成报告；不读盘正文、不联网、不写降级缓冲（降级留痕
 * 归 resolver 内 [DegradationLog]）。时钟由注入 lambda 给，测试可固定值，生产不取随机。
 */
class HealthScanner(
    /** 解析接缝：生产接 resolver，测试可注入桩结论。 */
    private val resolverCall: (DataDomain, String) -> ResolvedAsset?,
    /** 耗时预算护栏；到点收口已扫部分。 */
    private val budget: HealthScanBudget = HealthScanBudget(HealthScanBudget.DEFAULT_MAX_MILLIS),
    /** 取消令牌；未注入表示本轮不可外部取消。 */
    private val cancel: ScanCancel? = null,
    /** 单调时钟（毫秒）；耗时差值判定用，注入可测。 */
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {

    /** 生产装配口径：包一层 resolver 作为解析接缝。 */
    constructor(
        resolver: AssetResolver,
        budget: HealthScanBudget = HealthScanBudget(HealthScanBudget.DEFAULT_MAX_MILLIS),
        cancel: ScanCancel? = null,
        clock: () -> Long = { System.nanoTime() / 1_000_000L },
    ) : this(
        resolverCall = { domain, name -> resolver.resolve(domain, name) },
        budget = budget,
        cancel = cancel,
        clock = clock,
    )

    /**
     * 跑一轮扫描。
     *
     * 护栏次序：每开一件前先看取消令牌，再看耗时预算；任一命中即收口，已入结果的件保留。
     * 单件探针抛错只落该件 [ProbeStatus.Error]，继续下一件；整轮不抛穿透。
     *
     * @param plan 入选方案；空方案出空报告，partial=false。
     * @param assets 资产源接缝；本轮结论归 resolver，本件不直接读源，保留供后续摘要核对扩展。
     * @param resolver 解析器；测试路径可改走主构造注桩。
     */
    fun scan(plan: ScanPlan, assets: AssetSource, resolver: AssetResolver): HealthReport {
        val results = mutableListOf<ProbeResult>()
        val startedAt = clock()
        var stoppedReason: String? = null

        outer@ for (domain in plan.domains) {
            for (entry in plan.selected[domain].orEmpty()) {
                if (cancel?.isRequested() == true) {
                    stoppedReason = REASON_CANCEL
                    break@outer
                }
                if (budget.exceeded(clock() - startedAt)) {
                    stoppedReason = REASON_BUDGET
                    break@outer
                }
                results += probeOne(domain, entry.path)
            }
        }

        return HealthReport(
            partial = stoppedReason != null,
            stoppedReason = stoppedReason,
            results = results.toList(),
            selectedTotal = plan.totalSelected,
        )
    }

    /** 单件探针：解析器异常 / 无结论落 Error 档，其余按 resolver 分级映射。 */
    private fun probeOne(domain: DataDomain, path: String): ProbeResult {
        val asset = runCatching { resolverCall(domain, path) }
            .getOrElse { err ->
                return ProbeResult(
                    domain = domain,
                    path = path,
                    status = ProbeStatus.Error(err.javaClass.simpleName),
                    expectedBytes = null,
                    actualBytes = -1L,
                    shaRegistered = false,
                    detail = err.message ?: "探针执行异常",
                )
            }

        if (asset == null) {
            return ProbeResult(
                domain = domain,
                path = path,
                status = ProbeStatus.Error("解析器未返回结论"),
                expectedBytes = null,
                actualBytes = -1L,
                shaRegistered = false,
                detail = "resolver 对该件返回 null",
            )
        }

        val expected = asset.manifest?.bytes
        val actual = asset.handle?.bytes() ?: -1L
        val shaRegistered = asset.manifest?.sha256 != null
        val status = when (asset.status) {
            ResolveStatus.Healthy -> ProbeStatus.Healthy
            ResolveStatus.Unlisted -> ProbeStatus.Unlisted
            ResolveStatus.Drifted -> ProbeStatus.Drifted
            ResolveStatus.Missing -> ProbeStatus.Missing
        }
        return ProbeResult(
            domain = domain,
            path = path,
            status = status,
            expectedBytes = expected,
            actualBytes = actual,
            shaRegistered = shaRegistered,
            detail = asset.degradeReason,
        )
    }

    companion object {
        /** 取消令牌置位收口原因。 */
        const val REASON_CANCEL: String = "cancel"

        /** 耗时预算到点收口原因。 */
        const val REASON_BUDGET: String = "budget"
    }
}
