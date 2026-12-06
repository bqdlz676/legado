package io.legado.app.core.settings.sync

/**
 * 一次同步载荷的不可变信封：哪台设备、第几版、键值快照、最近修改时刻。
 *
 * @param deviceId 设备身份标识；本层不生成、不校验身份，由上层注入。
 * @param version 单调递增的本地版本号；时间戳相同或不可信时作为第二裁决依据。
 * @param values 键值快照。
 * @param updatedAtMs 最近修改毫秒戳；纯数据，时钟由调用方注入，本层不读系统时钟。
 */
data class SyncEnvelope(
    val deviceId: String,
    val version: Long,
    val values: Map<String, String>,
    val updatedAtMs: Long,
)
