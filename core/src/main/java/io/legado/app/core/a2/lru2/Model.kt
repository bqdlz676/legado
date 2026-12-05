package io.legado.app.core.a2.lru2

/**
 * 三态标记（包内自声明，不跨包引用）：
 * - PLAIN：正常访问 / 入账 / 重排。
 * - ASSUMED：空缓存基线态；无条目时的空快照口径。
 * - CLAMPED：越界钳制态；容量 ≤0 钳为 1，缩容负值夹回 1。
 * - INVALID：非法键态；空 / 纯空白键留痕，不入队列。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 置换策略：LRU 单队访问序；TWO_Q 双队（热队 Am + 新入队 A1）。 */
enum class Policy2 { LRU, TWO_Q }

/** 2Q 队列归属：Am 热队（重复访问提升），A1 新入队（首次进入）。 */
enum class Queue2 { AM, A1 }

/**
 * 条目记录：键、累计命中次数、最近访问序号（单调递增，越大越新）、2Q 队列归属。
 * LRU 策略下队列归属恒为 AM。
 */
data class EntryRecord2(
    val key: String,
    val hits: Long,
    val lastSeq: Long,
    val queue: Queue2,
)

/**
 * 重排 / 淘汰回执。
 * @param evicted 本轮被淘汰的键（按淘汰先后顺序）
 * @param retained 保留下来的键（按当前新旧顺序）
 * @param policy 本轮使用的置换策略
 * @param mark 三态标记
 */
data class EvictOutcome2(
    val evicted: List<String>,
    val retained: List<String>,
    val policy: Policy2,
    val mark: Mark2,
)
