package io.legado.app.core.library.cache

/**
 * 缓存准入策略：条目数 / 字节数 / 存活时长三条阈值，任一越界即不准入。
 *
 * 纯数值判定，不读时钟、不碰 IO；时间戳由接线层以 Long 传入，本件只做差值比较。
 * 三条规则相互独立：条目数超、字节数超、写入后存活超过 ttlMs，命中任意一条 [allowed] 返回 false；
 * 全部守住才返回 true。
 *
 * @param maxEntries 条目数硬上限（含）
 * @param ttlMs 存活时长上限（毫秒，含）；写入时间戳到当前时间戳之差超过它即过期
 * @param maxBytes 字节数硬上限（含）
 */
data class CachePolicy(
    val maxEntries: Int,
    val ttlMs: Long,
    val maxBytes: Long,
) {

    /**
     * 判断当前占用是否仍守在策略内。
     *
     * @param entries 当前条目数
     * @param bytes 当前占用字节数
     * @param nowMs 当前时间戳（接线层传入，本件不获取时钟）
     * @param lastWriteMs 最近一次写入时间戳
     * @return 三条阈值全部守住返回 true；任一越界返回 false
     *
     * 时钟倒挂兜底：`nowMs < lastWriteMs` 时存活龄为负，不判过期，避免回拨时钟误杀热缓存。
     */
    fun allowed(entries: Int, bytes: Long, nowMs: Long, lastWriteMs: Long): Boolean {
        if (entries > maxEntries) return false
        if (bytes > maxBytes) return false
        val age = nowMs - lastWriteMs
        if (age > ttlMs) return false
        return true
    }
}
