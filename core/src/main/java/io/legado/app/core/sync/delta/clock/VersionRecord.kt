package io.legado.app.core.sync.delta.clock

/**
 * 同一实体双侧版本快照（不可变纯数据，纯 JVM）。
 *
 * @param entityId 实体标识；空白串视为非法快照，裁决时走 [ClockResult.InvalidEntity]。
 * @param localVersion 本地版本号；null 表示本端版本号缺失，缺版本号兜底为冲突。
 * @param remoteVersion 远端版本号；null 表示对端版本号缺失，缺版本号兜底为冲突。
 * @param localUpdatedAt 本地最后修改时间戳（毫秒）；只从入参取，本件不读系统时钟，须 > 0。
 * @param remoteUpdatedAt 远端最后修改时间戳（毫秒）；口径同 [localUpdatedAt]。
 */
data class VersionRecord(
    val entityId: String,
    val localVersion: Long?,
    val remoteVersion: Long?,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long,
)
