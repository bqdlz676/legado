package io.legado.app.core.a2.session2

/**
 * 会话统计只读快照：跃迁数、illegal/refreshFailed/invalid 计数、已完成会话数与平均时长。
 *
 * 不可变一帧：跃迁与轮换在决策点就地递增，直接暴露可变字段会让上层读到半更新状态；
 * 平均会话时长基于同一帧总账对账。
 */
data class SessionStats(
    val transitions: Long,
    val illegal: Long,
    val refreshFailed: Long,
    val invalid: Long,
    val completedSessions: Long,
    val avgSessionMs: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SessionStats = SessionStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 会话统计累加器：状态机跃迁、凭据轮换、会话时长三路在决策点记一笔，[snapshot] 冻结一帧。
 * 三路分账：非法跃迁不等于刷新失败，配置非法不等于业务失败，混在一起会误判会话健康度。
 */
class SessionStatsRecorder {

    private var transitions = 0L
    private var illegal = 0L
    private var refreshFailed = 0L
    private var invalid = 0L
    private var completedSessions = 0L
    private var totalSessionMs = 0L

    /** 记一次跃迁；legal=false 同时计入 illegal 账。 */
    fun recordTransition(legal: Boolean) {
        transitions++
        if (!legal) illegal++
    }

    /** 记一次轮换；刷新失败与配置非法各走各的账，不互相顶替。 */
    fun recordRotation(refreshFailed: Boolean, invalid: Boolean) {
        if (refreshFailed) this.refreshFailed++
        if (invalid) this.invalid++
    }

    /** 记一段已闭会话的净时长毫秒；负时长钳 0，不回拨总账。 */
    fun recordSession(durationMs: Long) {
        completedSessions++
        totalSessionMs += durationMs.coerceAtLeast(0L)
    }

    /** 取当前计数只读快照；平均时长按已完成会话计，空集返 0.0 不除零。 */
    fun snapshot(): SessionStats {
        val avg = if (completedSessions == 0L) 0.0 else totalSessionMs.toDouble() / completedSessions
        return SessionStats(
            transitions = transitions,
            illegal = illegal,
            refreshFailed = refreshFailed,
            invalid = invalid,
            completedSessions = completedSessions,
            avgSessionMs = avg,
        )
    }
}
