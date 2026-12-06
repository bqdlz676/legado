package io.legado.app.core.permdeepen.probe

/**
 * 单条权限探测回执：权限标识 → 归因能力 + 结论状态 + 一句留痕说明。不可变值。
 *
 * 为什么能力可空：未登记权限归因为 [null]，与 [ProbeStatus.UNKNOWN] 配套，
 * 报告层不得把 null 能力当作某一类功能去做降级裁决。
 */
data class ProbeEntry(
    /** 规范化后的权限标识（去首尾空白、转小写）；原始空白标识落空串。 */
    val permKey: String,
    /** 归因到的能力；未登记权限为 `null`。 */
    val capability: ProbeCapability?,
    /** 探测结论：已授 / 已拒 / 未知。 */
    val status: ProbeStatus,
    /** 一句留痕说明：口径固定，供报告展示回源，恒非空。 */
    val note: String,
)

/**
 * 一轮多项探测的只读快照：条目顺序与入参权限序列逐项对齐，派生计数只做统计不改写条目。
 *
 * 为什么出参只读快照而不是持有可变状态：探测是纯函数，同一份入参两次探测逐字段一致；
 * 调用方拿到快照后累计 / 展示都不会回写本对象，避免多轮探测串口径。
 */
data class ProbeReport(
    /** 探测时刻戳：由调用方注入的墙钟毫秒值，本包不读系统时钟。 */
    val atMs: Long,
    /** 探测条目；顺序 = 入参权限序列顺序，重复标识按出现次数逐条保留。 */
    val entries: List<ProbeEntry>,
) {

    /** 已授条目数；按出现次数计，重复标识重复计。 */
    val grantedCount: Int get() = entries.count { it.status == ProbeStatus.GRANTED }

    /** 已拒条目数。 */
    val deniedCount: Int get() = entries.count { it.status == ProbeStatus.DENIED }

    /** 未知条目数（未登记 + 未取得信号 + 空白标识合计）。 */
    val unknownCount: Int get() = entries.count { it.status == ProbeStatus.UNKNOWN }

    /** 按规范化标识查条目；重复标识时取首见，查不到返回 `null`。 */
    fun entryFor(permKey: String): ProbeEntry? {
        val normalized = permKey.trim().lowercase()
        return entries.firstOrNull { it.permKey == normalized }
    }

    /** 便捷判定：该标识本轮探测为已授权；未查到按 `false` 收口。 */
    fun isGranted(permKey: String): Boolean =
        entryFor(permKey)?.status == ProbeStatus.GRANTED
}
