package io.legado.app.core.permdeepen.probe

/**
 * 能力探测入口：一轮调用探测多项权限，权限串 → 能力归因 → 已授 / 已拒 / 未知结论。
 *
 * 〔口径〕
 * 1. 权限标识先去首尾空白并转小写再归因；空白标识落未知，不抛越界 / 空指针；
 * 2. 未登记标识不归因任何能力，状态固定 [ProbeStatus.UNKNOWN]；
 * 3. 已授权、已拒绝两组信号由调用方注入；两组同时命中同一标识时拒绝优先收口
 *    （最小权限口径：矛盾信号不得被当成已授权）；
 * 4. 条目顺序与入参序列逐项对齐，重复标识逐条保留，不做去重合并；
 * 5. 纯函数：同一组入参两次探测逐字段一致；不联网、不读时钟、不持随机源、不记日志。
 */
object ProbeRunner {

    /**
     * 批量探测。
     *
     * @param keys 本轮要探测的权限标识序列；顺序原样回写进报告条目
     * @param granted 已取得授权信号的标识集合（原始串，内部统一规范化）
     * @param denied 已取得拒绝信号的标识集合（原始串，内部统一规范化）
     * @param nowMs 探测时刻戳，由调用方注入；本包不读系统时钟
     */
    fun probe(
        keys: List<String>,
        granted: Set<String>,
        denied: Set<String>,
        nowMs: Long,
    ): ProbeReport {
        val grantedNorm = granted.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val deniedNorm = denied.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        val entries = keys.map { raw ->
            val normalized = raw.trim().lowercase()
            val capability = ProbeCapability.fromKey(raw)
            when {
                normalized.isEmpty() -> ProbeEntry(
                    permKey = normalized,
                    capability = null,
                    status = ProbeStatus.UNKNOWN,
                    note = "空白权限标识，未参与归因。",
                )

                capability == null -> ProbeEntry(
                    permKey = normalized,
                    capability = null,
                    status = ProbeStatus.UNKNOWN,
                    note = "未登记权限，按未知处理。",
                )

                normalized in deniedNorm -> ProbeEntry(
                    permKey = normalized,
                    capability = capability,
                    status = ProbeStatus.DENIED,
                    note = "已拒绝：${capability.label}需走降级路径。",
                )

                normalized in grantedNorm -> ProbeEntry(
                    permKey = normalized,
                    capability = capability,
                    status = ProbeStatus.GRANTED,
                    note = "已授权：可使用${capability.label}。",
                )

                else -> ProbeEntry(
                    permKey = normalized,
                    capability = capability,
                    status = ProbeStatus.UNKNOWN,
                    note = "未取得授权或拒绝信号，按未知处理。",
                )
            }
        }

        return ProbeReport(atMs = nowMs, entries = entries)
    }
}
