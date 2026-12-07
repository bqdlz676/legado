package io.legado.app.core.readingmap.hotcell

/**
 * 落格累加结果：一个槽位的计数、累计权重、最近采样时刻（不可变快照）。
 *
 * 〔累加口径〕同一格重复采样：count 逐笔 +1，totalWeight 逐笔累加；
 * lastMs 取最近一笔（入参时间戳比较，不读系统钟）；时间戳打平时不覆盖先值，保持确定性。
 */
data class CellBucket(
    val col: Int,
    val row: Int,
    val count: Int,
    val totalWeight: Long,
    val lastMs: Long,
)

/**
 * 越界 / 非法样本留痕：被丢弃的一笔采样连同原因，供上层核对丢弃口径。
 *
 * @property reason 丢弃原因码：OOB 越界 / NOT_FINITE 非有限 / NEG_WEIGHT 负权重 / NEG_MS 时间戳为负
 */
data class DroppedSample(
    val x: Double,
    val y: Double,
    val weight: Long,
    val atMs: Long,
    val reason: String,
)

/**
 * 落格成品：槽位累加表 + 丢弃留痕；空输入时两张表皆为空。
 *
 * @property cols 网格列数（回自几何件，便于下游不再反查）
 * @property rows 网格行数
 * @property buckets 有采样的槽位，按首见次序排列
 * @property dropped 被丢弃样本留痕，按出现次序排列
 */
data class CellMap(
    val cols: Int,
    val rows: Int,
    val buckets: List<CellBucket>,
    val dropped: List<DroppedSample>,
)
