package io.legado.app.core.a2.sampler2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 抽样 / 分片参数合法，落点与边界无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：等距落点间距不可整除，相邻下标按最近邻口径推定；
 *   分层余数片多载一名时，片内代表点属片内推定留痕。
 * - [CLAMPED] 越界钳制态：抽样数 k 超过源长 n，钳制为 n（取全部源位置）。
 * - [INVALID] 非法输入态：源长 / 抽样数 / 片数非正；回执留痕不参与正式抽样。
 */
enum class SampleMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单个抽样落点。
 *
 * @param ordinal 抽样位次（0 起，按抽样顺序）
 * @param sourceIndex 源序列下标（0 起，含）
 * @param mark 该落点所属回执标记
 */
data class SampleSlot2(
    val ordinal: Int,
    val sourceIndex: Int,
    val mark: SampleMark2,
)

/**
 * 抽样回执。
 *
 * @param slots 落点列表（非法回执为空表）
 * @param mark 回执总态：INVALID > CLAMPED > ASSUMED > PLAIN
 * @param seed 注入种子；等距采样为 0，分层采样原样带回以便复现对账
 */
data class SampleReport2(
    val slots: List<SampleSlot2>,
    val mark: SampleMark2,
    val seed: Long,
)

/**
 * 单条分片边界。
 *
 * @param shardId 片号（0 起）
 * @param start 起始下标（含）
 * @param endExclusive 结束下标（不含）；[start, endExclusive) 闭开区间
 * @param size 本片元素数；可为 0（片数多于源长时的空片）
 * @param carriesRemainder 是否承载余数 1（余数依次前置分给前 rem 片）
 */
data class Shard2(
    val shardId: Int,
    val start: Int,
    val endExclusive: Int,
    val size: Int,
    val carriesRemainder: Boolean,
)

/**
 * 分片规划回执。
 *
 * @param shards 分片列表，片号升序，首尾相接覆盖 [0, total)
 * @param total 源位置总数
 * @param mark 回执标记
 */
data class ShardReport2(
    val shards: List<Shard2>,
    val total: Int,
    val mark: SampleMark2,
)
