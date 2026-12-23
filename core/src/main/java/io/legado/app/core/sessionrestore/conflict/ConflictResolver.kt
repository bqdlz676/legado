package io.legado.app.core.sessionrestore.conflict

import io.legado.app.core.sessionrestore.state.ReadingSession

// 多端冲突裁决：时间戳新者胜；时间相同按设备标签字典序大者胜，规则确定、结果可复现
object ConflictResolver {

    private const val REASON_LOCAL_NEWER = "LOCAL_NEWER"
    private const val REASON_REMOTE_NEWER = "REMOTE_NEWER"
    private const val REASON_TIE_DEVICE = "TIE_DEVICE"

    // 先比 updatedAtMs；平手再比 deviceTag 字典序；设备标签也相同则保留本地，仍记 TIE_DEVICE
    fun resolve(local: ReadingSession, remote: ReadingSession): SessionConflict {
        return when {
            local.updatedAtMs > remote.updatedAtMs ->
                SessionConflict(local, remote, local, REASON_LOCAL_NEWER)
            remote.updatedAtMs > local.updatedAtMs ->
                SessionConflict(local, remote, remote, REASON_REMOTE_NEWER)
            else -> {
                // 平手：字典序大者胜；String.compareTo 为全序，避免同时间快照裁决漂移
                if (local.deviceTag >= remote.deviceTag) {
                    SessionConflict(local, remote, local, REASON_TIE_DEVICE)
                } else {
                    SessionConflict(local, remote, remote, REASON_TIE_DEVICE)
                }
            }
        }
    }
}
