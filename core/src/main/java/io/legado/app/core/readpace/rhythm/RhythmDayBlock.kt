package io.legado.app.core.readpace.rhythm

/**
 * 日内合并块：同一本书在同一个本地自然日内的多个连续段合并成一块。
 *
 * 为什么按「书 + 日」双维合并：跨书节奏不可加，跨日属于两次阅读；只有同日同书的多段
 * 才代表当天的连续阅读节奏，合并后供日内节奏曲线与目标进度取用。
 *
 * @param bookId 块所属书
 * @param dayKey 本地自然日键（yyyy-MM-dd，纯算术公历换算，不引 java.time）
 * @param segmentCount 合并进本块的连续段条数；> 1 说明日内有多段，合并动作已留痕
 * @param startMs 块内最早段首时刻（epoch 毫秒）
 * @param endMs 块内最晚段末时刻（epoch 毫秒）
 * @param activeMs 块内各段跨度之和（毫秒）；不含段间间隙
 * @param wordCount 块内字数汇总
 */
data class RhythmDayBlock(
    val bookId: String,
    val dayKey: String,
    val segmentCount: Int,
    val startMs: Long,
    val endMs: Long,
    val activeMs: Long,
    val wordCount: Long,
)
