package io.legado.app.core.settings.sync

/**
 * 冲突策略：时间较新者胜 / 本机必胜 / 逐键合并。
 */
enum class ConflictStrategy { NewerWins, ThisDeviceWins, Merge }

/**
 * 本地信封与远端信封的冲突裁决器（纯 JVM 纯函数）。
 *
 * 为什么时间戳与版本号都要参与比较：不同设备时钟可能回拨、漂移或被手工改过，单凭 updatedAtMs
 * 会误判；时间相同（同毫秒写入）时再比 version 单调版本号，两者都平才兜底归本机，保证裁决结果
 * 确定可复现。
 *
 * 为什么合并要逐键而不是整包覆盖：整包 NewerWins 会丢掉另一台设备只改了一个键的结果；逐键
 * 比对把「本机独有、远端独有、两边相同、两边冲突」四类分开处理，冲突键才记入 [conflictedKeys]。
 */
object ConflictResolver {

    /** 两侧都有且值不同的键，即真正的冲突键；相同值不算冲突，独有键不算冲突。 */
    fun conflictedKeys(local: SyncEnvelope, remote: SyncEnvelope): Set<String> {
        val out = mutableSetOf<String>()
        for (key in local.values.keys) {
            val remoteValue = remote.values[key]
            if (remoteValue != null && remoteValue != local.values[key]) out += key
        }
        return out
    }

    /** 按 [strategy] 裁决出最终信封；纯函数，不改入参。 */
    fun resolve(
        local: SyncEnvelope,
        remote: SyncEnvelope,
        strategy: ConflictStrategy,
    ): SyncEnvelope = when (strategy) {
        ConflictStrategy.ThisDeviceWins -> local
        ConflictStrategy.NewerWins -> if (isRemoteNewer(local, remote)) remote else local
        ConflictStrategy.Merge -> merge(local, remote)
    }

    /** 远端是否严格更新：先比时刻，时刻平再比版本；都平归本机。 */
    private fun isRemoteNewer(local: SyncEnvelope, remote: SyncEnvelope): Boolean =
        when {
            remote.updatedAtMs > local.updatedAtMs -> true
            remote.updatedAtMs < local.updatedAtMs -> false
            else -> remote.version > local.version
        }

    private fun merge(local: SyncEnvelope, remote: SyncEnvelope): SyncEnvelope {
        val merged = mutableMapOf<String, String>()
        val allKeys = local.values.keys + remote.values.keys
        for (key in allKeys) {
            val localValue = local.values[key]
            val remoteValue = remote.values[key]
            merged[key] = when {
                localValue == null -> remoteValue!!
                remoteValue == null -> localValue
                localValue == remoteValue -> localValue
                else -> if (isRemoteNewer(local, remote)) remoteValue else localValue
            }
        }
        return SyncEnvelope(
            deviceId = local.deviceId,
            version = maxOf(local.version, remote.version),
            values = merged,
            updatedAtMs = maxOf(local.updatedAtMs, remote.updatedAtMs),
        )
    }
}
