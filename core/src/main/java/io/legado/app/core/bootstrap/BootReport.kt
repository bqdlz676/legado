package io.legado.app.core.bootstrap

/**
 * 单域装配三态。
 *
 * 为什么三态互斥：接上 / 主动跳过 / 装配失败是三类不同结论，体检页与重试策略各走各的出口；
 * 用 sealed 收口，禁止用一个带空字段的类把三态揉在一起，避免上层误判「跳过」为「失败」。
 */
sealed interface DomainStatus {

    /** 装配成功，门面字段已持有真实实例。 */
    object Wired : DomainStatus

    /** 主动跳过：接缝未就绪、前置域缺失或预算超限；不带失败留痕。 */
    data class Skipped(val reason: String) : DomainStatus

    /** 装配失败：构造过程抛异常；原因记异常类名与消息，供体检页回源。 */
    data class Failed(val reason: String) : DomainStatus
}

/**
 * 单域装配结论。
 *
 * @param domain 域标识，与 [CoreWiringTable] 常量一致
 * @param status 三态之一，互斥
 * @param elapsedMs 本域装配实测耗时毫秒；预算跳过未执行构造时记 0
 */
data class DomainReport(
    val domain: String,
    val status: DomainStatus,
    val elapsedMs: Long,
)

/**
 * 整轮装配报告：逐域结论 + 总耗时。
 *
 * 不写百分比口径：预算 / 覆盖率归体检页另算，本件只留原始毫秒与三态事实。
 */
data class BootReport(
    val domains: List<DomainReport>,
    val totalElapsedMs: Long,
) {

    /** 按域取三态；未登记域返回 null，调用方不得假定在场。 */
    fun statusOf(domain: String): DomainStatus? =
        domains.firstOrNull { it.domain == domain }?.status

    /** 已接上的域标识清单，按装配顺序。 */
    fun wiredDomains(): List<String> =
        domains.filter { it.status is DomainStatus.Wired }.map { it.domain }

    /** 域标识 → 三态快照；外部改不动内部列表。 */
    fun statusMap(): Map<String, DomainStatus> =
        domains.associate { it.domain to it.status }
}
