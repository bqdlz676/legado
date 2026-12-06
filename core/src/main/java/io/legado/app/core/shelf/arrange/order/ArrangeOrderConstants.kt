package io.legado.app.core.shelf.arrange.order

/**
 * 书架排序 · 常量档（纯 JVM，零 Android / ui / 时间 / 随机 / IO 依赖）。
 *
 * 为什么集中在本件：缺失字段哨兵值是排序沉底口径的唯一来源，集中一处便于单测反例回源；
 * 本件只载不可变哨兵，不做比较、不读系统钟（时间戳一律由入参注入）。
 */
object ArrangeOrderConstants {

    /**
     * 缺失阅读时间哨兵：`lastReadAt <= MISSING_TIME` 视为从未阅读，排最近阅读档时沉底。
     * 为什么用负数哨兵而不是 0：历元 0（1970-01-01）是合法时间戳，不能当缺失；负数不可达，作缺失标记。
     */
    const val MISSING_TIME: Long = -1L

    /**
     * 缺失手动序哨兵：`manualOrder == MISSING_MANUAL` 视为未排手动序，手动序档时沉底。
     * 为什么用 Int.MIN_VALUE：手动序从 0 起排，MIN_VALUE 不可达，不会与真实序号相撞。
     */
    const val MISSING_MANUAL: Int = Int.MIN_VALUE
}
