package io.legado.app.ui.map.replay.timeline

/**
 * 入口点击结果（kill switch 收口）。
 *
 * - Enter：数据可用，允许起播。
 * - Disabled：入口置灰被点击；不得进入 Playing、不得记录起播，[reason] 为置灰原因。
 */
sealed interface EntryClick {

    /** 允许进入回放。 */
    data object Enter : EntryClick

    /** 置灰点击，显式拒绝起播。 */
    data class Disabled(val reason: String) : EntryClick
}

/**
 * 回放入口可用性判定。
 *
 * kill switch（MAP-REPLAY-01）：回放数据缺失 / 解析失败 / 时间轴空 → 入口置灰（enabled=false），
 * 触发点击返回显式 [EntryClick.Disabled]，不假点、不返回成功、不进入 Playing；
 * 数据恢复可用后重新可点。
 */
data class ReplayEntryState(
    val enabled: Boolean,
    val reason: String?,
) {

    /** 入口点击分流：可用 → [EntryClick.Enter]；置灰 → [EntryClick.Disabled] 带原因。 */
    fun onClick(): EntryClick =
        if (enabled) {
            EntryClick.Enter
        } else {
            EntryClick.Disabled(reason ?: "回放数据不可用")
        }

    companion object {

        /** 数据可用：入口可点。 */
        fun available(): ReplayEntryState = ReplayEntryState(true, null)

        /** 数据不可用：入口置灰，带可读原因。 */
        fun unavailable(reason: String): ReplayEntryState = ReplayEntryState(false, reason)

        /** 按装配结果判定入口：Ready 可点，Unavailable 置灰并带原因。 */
        fun assess(result: ReplayResult<ReplayTimeline>): ReplayEntryState = when (result) {
            is ReplayResult.Ready -> available()
            is ReplayResult.Unavailable -> unavailable(result.reason)
        }
    }
}
