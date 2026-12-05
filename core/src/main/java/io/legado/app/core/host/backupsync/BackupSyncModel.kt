package io.legado.app.core.host.backupsync

/**
 * 备份同步模型（包 B）。
 *
 * 解决什么：比对本地与远端两条修订版本线，裁决上传 / 下载 / 冲突 / 跳过，累加搬运字节数。
 * 纯 JVM 纯数据，不碰文件系统与网络，纯靠事件携带两侧清单，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - localRev > remoteRev 需上传；remoteRev > localRev 需下载；相等且 hash 不同判 CONFLICT；
 *   相等且 hash 相同判 skip（判据①）；
 * - CONFLICT 未解决前，Upload / Download 一律 rejected（判据②）；
 * - bytesMoved 累加，负数或超上限计 clamped（判据③）；
 * - 全部无待办直接 DONE，计 noop（判据④）；
 * - ResolveConflict 解决后移出 conflicts，剩 0 时回 IDLE（判据⑤）；
 * - 六态 IDLE / UPLOADING / DOWNLOADING / CONFLICT / DONE / FAILED；有 skip 或钳制为 Degraded（判据⑥）。
 */

/** 同步阶段：空闲 / 上传中 / 下载中 / 冲突待决 / 全部完成 / 失败。 */
enum class SyncPhase {
    IDLE,
    UPLOADING,
    DOWNLOADING,
    CONFLICT,
    DONE,
    FAILED,
}

/**
 * 单条目两侧修订快照。
 *
 * @property key 条目标识。
 * @property localRev 本地修订号；本地缺侧记 -1L。
 * @property remoteRev 远端修订号；远端缺侧记 -1L。
 * @property hash 内容指纹；缺侧为空串。
 */
data class SyncEntry(
    val key: String,
    val localRev: Long,
    val remoteRev: Long,
    val hash: String,
)

/**
 * 同步快照（不可变，外部只读）。
 *
 * @property phase 当前阶段。
 * @property entries 全部比对条目。
 * @property conflicts 未解决冲突的 key 列表。
 * @property bytesMoved 已搬运字节累计值；钳在 [BYTES_CAP] 以内。
 */
data class SyncState(
    val phase: SyncPhase,
    val entries: List<SyncEntry>,
    val conflicts: List<String>,
    val bytesMoved: Long,
) {

    companion object {
        /** 空快照：IDLE、空条目、零字节。 */
        val Empty: SyncState = SyncState(
            phase = SyncPhase.IDLE,
            entries = emptyList(),
            conflicts = emptyList(),
            bytesMoved = 0L,
        )
    }
}

/** 同步事件封闭集合：迁移规则收口在 [BackupSyncHost]。 */
sealed interface SyncEvent {

    /** 携带本地清单与远端清单，按 key 归并比对；单侧缺侧修订号记 -1L。 */
    data class Scan(val local: List<SyncEntry>, val remote: List<SyncEntry>) : SyncEvent

    /** 上传单条目；bytes 为本次搬运字节数，默认 0L，越界由 Host 钳制。 */
    data class Upload(val key: String, val bytes: Long = 0L) : SyncEvent

    /** 下载单条目；bytes 为本次搬运字节数，默认 0L，越界由 Host 钳制。 */
    data class Download(val key: String, val bytes: Long = 0L) : SyncEvent

    /** 解决冲突；takeLocal=true 本地胜出，否则远端胜出。 */
    data class ResolveConflict(val key: String, val takeLocal: Boolean) : SyncEvent

    /** 同步失败；落 FAILED，保留既有条目不清空。 */
    data class Fail(val reason: String) : SyncEvent

    /** 回到初始空快照；累计统计不清零。 */
    data object Reset : SyncEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class SyncMark {
    PLAIN,
    UPLOAD,
    DOWNLOAD,
    CONFLICT,
    SKIPPED,
    CLAMPED,
    REJECTED,
    RESOLVED,
    NOOP,
    INVALID,
    FAILED,
}

/** 单次搬运字节累计上限：1 GiB = 1_073_741_824 字节。 */
const val BYTES_CAP: Long = 1_073_741_824L
