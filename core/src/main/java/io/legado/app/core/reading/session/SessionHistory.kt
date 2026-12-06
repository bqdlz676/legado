package io.legado.app.core.reading.session

import io.legado.app.core.reading.model.ReadingPosition

/**
 * 会话位置环形历史：记录最近翻过的阅读位置，支持回退一页。
 *
 * 容量满了丢最旧一条，保留最近 [capacity] 条；只存位置快照，不做跨章合并、不去重
 * 连续同点（重复翻页重复留痕是有意为之，回退层级由调用方控制）。历史是纯内存结构，
 * 不持久化、不碰 IO。
 *
 * @param capacity 保留条数；非正记 1，保证环形至少能存一条
 */
class SessionHistory(capacity: Int = 20) {

    private val capacity: Int = capacity.coerceAtLeast(1)

    /** 环形缓冲：队首最旧，队尾最新。 */
    private val ring: ArrayDeque<ReadingPosition> = ArrayDeque()

    /** 记录一条位置；超容量时先挤掉最旧一条。 */
    fun push(pos: ReadingPosition) {
        if (ring.size >= capacity) ring.removeFirst()
        ring.addLast(pos)
    }

    /** 最新一条位置；空历史返 null。 */
    fun last(): ReadingPosition? = ring.lastOrNull()

    /**
     * 回退一页：弹出当前页，返回上一页位置。
     *
     * 只有一条（或空）时原地返回该条，不把历史掏空；回退到上一页后，当前页不再
     * 留在缓冲尾端，重复 back 可逐级往回走。
     */
    fun back(): ReadingPosition? {
        if (ring.size <= 1) return ring.lastOrNull()
        ring.removeLast()
        return ring.lastOrNull()
    }
}
