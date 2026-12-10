package io.legado.app.core.sessionrestore.conflict

import io.legado.app.core.sessionrestore.state.ReadingSession

// 冲突记录：本地快照、远端快照、胜出快照与判定原因，供冲突报告描述与配额裁剪使用
// reason 取值：LOCAL_NEWER / REMOTE_NEWER / TIE_DEVICE
data class SessionConflict(
    val local: ReadingSession,    // 本机保存的快照
    val remote: ReadingSession,  // 对端同步下来的快照
    val winner: ReadingSession,   // 裁决后胜出、应作为恢复依据的快照
    val reason: String             // 裁决原因三态，便于上层追溯判定路径
)
