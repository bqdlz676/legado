package io.legado.app.core.datamigrate

import io.legado.app.core.datamigrate.model.NetworkKind

/**
 * 自动迁移决策结果。
 *
 * @param allowed 是否允许自动迁移；蜂窝 / 未知 / 策略缺失一律不允许。
 * @param usesCellular 是否会消耗移动流量；同 WiFi / 热点本地直传为 false。
 * @param reason 决策说明，直接进状态文案；拦截时必须给出可行动口径。
 */
data class TransferDecision(
    val allowed: Boolean,
    val usesCellular: Boolean,
    val reason: String,
)

/**
 * 本地迁移网络策略（DL-MIGRATE-01：同 WiFi / 热点迁移不耗流量；蜂窝拦截自动迁移）。
 *
 * kill switch 口径（与 DL-NET-01 一致）：策略配置读取失败时默认不自动跑流量；
 * 网络状态取不到（null / UNKNOWN）按保守口径拦截，严禁把未知链路当 WiFi 放行。
 */
object LocalTransferPolicy {

    /**
     * 判定是否允许自动迁移。
     *
     * @param network 当前链路类型；null 按未知保守处理。
     * @param policyAvailable 策略配置是否读到；false 表示策略读取失败，走 kill switch 保守口径。
     */
    fun decide(network: NetworkKind?, policyAvailable: Boolean = true): TransferDecision {
        if (!policyAvailable) {
            return TransferDecision(
                allowed = false,
                usesCellular = false,
                reason = "迁移策略读取失败，已按保守口径不自动迁移；请检查后重试",
            )
        }
        return when (network) {
            NetworkKind.WIFI -> TransferDecision(
                allowed = true,
                usesCellular = false,
                reason = "同一 WiFi 下本地迁移，不消耗移动流量",
            )
            NetworkKind.HOTSPOT -> TransferDecision(
                allowed = true,
                usesCellular = false,
                reason = "同一热点直连备份，本地链路传输，不消耗移动流量",
            )
            NetworkKind.CELLULAR -> TransferDecision(
                allowed = false,
                usesCellular = true,
                reason = "移动网络下已拦截自动迁移，避免消耗流量；请连接同一 WiFi 或热点后重试",
            )
            NetworkKind.UNKNOWN, null -> TransferDecision(
                allowed = false,
                usesCellular = false,
                reason = "网络状态未知，按保守口径不自动迁移；请连接同一 WiFi 或热点后重试",
            )
        }
    }
}
