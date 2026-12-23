package io.legado.app.core.chapcache.evict

/**
 * 一条章节缓存候选快照（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 evict：淘汰判定只需要章号、占用字节、最近访问时刻三个口径；快照由接线层从缓存
 * 现状归一后注入，本件不持有缓存实例、不读时钟。
 *
 * 〔口径〕
 * - [lastAccessMs] 为最近一次访问的入参时刻（毫秒）；冷 / 热判定一律以规划器传入的 nowMs
 *   对照本字段，本件不调系统钟。
 * - 字节与时刻为负属非法快照，由规划器统一拒绝留痕；本件构造不抛异常。
 */
data class EvictEntry(
    val chapterIndex: Int,
    val bytes: Long,
    val lastAccessMs: Long,
)
