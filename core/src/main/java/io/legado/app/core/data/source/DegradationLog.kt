package io.legado.app.core.data.source

/** 一条降级记录：路径 + 分级原因 + 时间戳（时钟由注入 lambda 给，内核不取系统时钟随机）。 */
data class DegradationRecord(
    val path: String,
    val reason: String,
    val at: String,
)

/**
 * 进程内环形降级缓冲：固定容量，记最近 N 次降级；不写磁盘、不依赖日志框架。
 *
 * 为什么环形：「数据体检」页只需最近一批问题，全量留内存会随长会话膨胀；
 * 超容量挤掉最旧条目。线程安全由 [synchronized] 收口，记录不参与业务排序口径。
 */
class DegradationLog(
    val capacity: Int = DEFAULT_CAPACITY,
    private val clock: () -> String = { System.currentTimeMillis().toString() },
) {
    private val entries = ArrayDeque<DegradationRecord>()

    /** 记一条降级；超容量时从队首挤掉最旧条目。 */
    @Synchronized
    fun record(path: String, reason: String) {
        entries.addLast(DegradationRecord(path, reason, clock()))
        while (entries.size > capacity) entries.removeFirst()
    }

    /** 全量快照（队首最旧 → 队尾最新）；返回不可变副本，外部改不动内部缓冲。 */
    @Synchronized
    fun snapshot(): List<DegradationRecord> = entries.toList()

    /** 当前缓冲条数；供体检页与测试断言容量口径。 */
    @Synchronized
    fun size(): Int = entries.size

    /** 清空缓冲；装配期复位用，不写磁盘痕迹。 */
    @Synchronized
    fun clear() = entries.clear()

    companion object {
        /** 默认容量：256 条，覆盖一屏体检列表加翻页余量。 */
        const val DEFAULT_CAPACITY: Int = 256
    }
}
