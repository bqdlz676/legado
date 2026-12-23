package io.legado.app.core.host.permplan.ask

/** 单次申请结果分型；与平台弹窗回调解耦，接线层翻译后落痕。 */
enum class AskResult {

    /** 用户允许。 */
    GRANTED,

    /** 用户拒绝。 */
    DENIED,

    /** 弹窗被取消（未做选择）。 */
    CANCELED,

    /** 本轮未直接弹，转去设置页建议。 */
    SETTINGS_SUGGESTED,
}

/**
 * 一条申请留痕：种类 / 时机 / 结果 / 时刻。不可变，时刻由入参注入，不读系统钟。
 *
 * @property kind 申请的权限种类。
 * @property timing 本次评估时采用的时机档。
 * @property result 申请结果分型。
 * @property atMs 申请时刻（毫秒），由调用方传入。
 */
data class AskRecord(
    val kind: PermKind,
    val timing: AskTiming,
    val result: AskResult,
    val atMs: Long,
)

/**
 * 申请留痕环形容器：只保留最近 [capacity] 条，超容量丢最旧。
 *
 * 为什么环形而不是无限列表：留痕只服务「最近问过没有 / 何时问的」判断，长列表无
 * 业务价值还会撑内存；容量 ≤0 兜底为 1，避免构造出不存任何记录的空环。
 *
 * @property capacity 环形容量；非法值（≤0）归一为 1。
 */
class AskTrace(private val capacity: Int) {

    private val ring: MutableList<AskRecord> = ArrayList()
    private val effectiveCapacity: Int = if (capacity <= 0) 1 else capacity

    /** 追加一条留痕；返回当前环内快照（最旧在前）。 */
    fun record(record: AskRecord): List<AskRecord> {
        ring.add(record)
        while (ring.size > effectiveCapacity) {
            ring.removeAt(0)
        }
        return snapshot()
    }

    /** 当前环内快照（最旧在前）；外部只读，改不动内部环。 */
    fun snapshot(): List<AskRecord> = ring.toList()

    /** 某种类最近一条留痕；没有返回 `null`。 */
    fun lastFor(kind: PermKind): AskRecord? {
        var i = ring.size - 1
        while (i >= 0) {
            val rec = ring[i]
            if (rec.kind == kind) return rec
            i--
        }
        return null
    }

    /** 环内条数。 */
    fun size(): Int = ring.size
}
