package io.legado.app.core.a2.bitset2

/**
 * bitset2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「负下标、越界 rank、空集密度」这类兜底路径。
 */
enum class BitMark2 {
    /** 正常置位 / 运算 / rank / select，无兜底痕迹。 */
    PLAIN,

    /** 兜底推定态：空集无跨度可估密度，形态按稀疏占位，口径为推定而非实测。 */
    ASSUMED,

    /** 越界钳制态：rank 下标越出词表容量，夹回末位计数；密度阈值越界 [0,1] 夹回端点。 */
    CLAMPED,

    /** 非法输入态：负下标、select 位次 <0 或越出基数；结果不进正式统计口径。 */
    INVALID,
}

/** 稀疏 / 稠密两种落盘形态；阈值之上落稠密位图，阈值之下落序号列表。 */
enum class BitForm2 { SPARSE, DENSE }

/**
 * 集合运算回执。
 *
 * @param op 运算名：AND 交 / OR 并 / DIFF 差
 * @param cardinality 结果置位总数
 * @param mark 三态标记
 */
data class BitOp2(
    val op: String,
    val cardinality: Int,
    val mark: BitMark2,
)

/**
 * 前缀计数回执。
 *
 * @param index 原始请求下标
 * @param rank [0, index] 内置位数；非法回执回 0
 * @param mark 三态标记
 */
data class Rank2(
    val index: Int,
    val rank: Int,
    val mark: BitMark2,
)

/**
 * 第 k 个置位回执。
 *
 * @param k 位次（0 起）
 * @param index 置位下标；未命中回 -1
 * @param mark 三态标记
 */
data class Select2(
    val k: Int,
    val index: Int,
    val mark: BitMark2,
)

/**
 * 密度与形态推定回执。
 *
 * @param cardinality 置位总数
 * @param span 跨度 = 最大置位下标 +1；空集为 0
 * @param density 密度 = cardinality / span；空集为 0.0
 * @param form 阈值推定形态
 * @param mark 三态标记
 */
data class Density2(
    val cardinality: Int,
    val span: Int,
    val density: Double,
    val form: BitForm2,
    val mark: BitMark2,
)
