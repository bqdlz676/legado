package io.legado.app.core.a2.syncx2

/**
 * 同步条目：键 + 版本 + 时间戳 + 删除标记 + 载荷。
 *
 * 版本是单调历史号，时间戳是写入时刻，两路都要留：版本判旧写回灌，
 * 时间戳判同版本下谁更新；单看一路会把旧设备迟到的更新盖掉新写。
 *
 * 删除条目保留为墓碑（deleted=true、载荷置空）：删除本身也是一种状态，
 * 不能因载荷空就被当成从未同步过的新条目。
 */
data class SyncItem(
    val key: String,
    val version: Long,
    val timestampMs: Long,
    val deleted: Boolean = false,
    val payload: String? = null,
) {

    /** 远端版本低于本地：旧写回灌，标 staleVersion 拒绝覆盖。 */
    fun isStaleAgainst(local: SyncItem): Boolean = version < local.version

    /** 两条是否实质分歧：键内任一字段不同即需要裁决，全同不算冲突。 */
    fun differsFrom(other: SyncItem): Boolean =
        version != other.version ||
            timestampMs != other.timestampMs ||
            deleted != other.deleted ||
            payload != other.payload
}
