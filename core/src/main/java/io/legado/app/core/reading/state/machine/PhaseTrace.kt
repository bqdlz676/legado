package io.legado.app.core.reading.state.machine

/**
 * 单次状态转移留痕：从 / 到 / 时刻 / 触发源。不可变纯数据。
 *
 * 〔字段口径〕
 * - from / to：转移前后态；nowMs：注入时刻（纯 JVM 不读系统钟）。
 * - source：触发源描述（如 tap-select / menu-item / back-key），仅作留痕串。
 */
data class TraceEntry(
    val from: ReadPhase,
    val to: ReadPhase,
    val nowMs: Long,
    val source: String,
)

/**
 * 转移留痕环形容器：容量上限内保最旧 → 最新；超容量丢最旧。
 *
 * 〔口径〕
 * - 容量 ≤0 兜底为 1；环形覆写从最旧槽位开始，读出顺序恒为最旧 → 最新。
 * - 只追加留痕，不提供删除 / 清理；时刻由入参 nowMs 注入。
 */
class PhaseTrace(capacity: Int) {

    private val cap: Int = capacity.coerceAtLeast(1)
    private val ring = ArrayList<TraceEntry>(cap)
    private var head: Int = 0

    /** 环形容量上限。 */
    fun capacity(): Int = cap

    /** 已留痕条数（不超过容量）。 */
    fun size(): Int = ring.size

    /** 记一条转移；满员后覆写最旧一条。 */
    fun record(from: ReadPhase, to: ReadPhase, nowMs: Long, source: String) {
        val entry = TraceEntry(from, to, nowMs, source)
        if (ring.size < cap) {
            ring.add(entry)
        } else {
            ring[head] = entry
            head = (head + 1) % cap
        }
    }

    /** 全部留痕，最旧在前、最新在后。 */
    fun entries(): List<TraceEntry> {
        if (ring.size < cap) return ring.toList()
        val ordered = ArrayList<TraceEntry>(cap)
        for (i in 0 until cap) ordered.add(ring[(head + i) % cap])
        return ordered
    }

    /** 最新一条；空容器返 null。 */
    fun last(): TraceEntry? = if (ring.isEmpty()) null else entries().last()
}
