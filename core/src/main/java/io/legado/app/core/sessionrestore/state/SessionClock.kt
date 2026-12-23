package io.legado.app.core.sessionrestore.state

// 会话时钟：只依据传入的 nowMs 计算陈旧时长，不读系统时钟，保证测试可重复、多端时间可比对
object SessionClock {

    // 返回快照距现在经过的毫秒数；nowMs 早于 updatedAtMs（时钟回拨/脏数据）时归 0，避免负陈旧时长
    fun staleMs(s: ReadingSession, nowMs: Long): Long {
        val diff = nowMs - s.updatedAtMs
        return if (diff < 0L) 0L else diff
    }
}
