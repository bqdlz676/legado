package io.legado.app.core.a2.quant2

/**
 * quant2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么量化必须标态：原值正常落级、越界值先钳回 0..255、退化口径无法成级，
 * 三类回执口径不同；类型化标记防止上层把「钳回值」或「兜底占位」当成有证据的量化。
 */
enum class Quant2Mark2 {
    /** 正常量化：输入合法且落在通道定义域内。 */
    PLAIN,

    /** 兜底推定态：单点 / 退化样本按持平口径处理（本包批量汇总时可达）。 */
    ASSUMED,

    /** 越界钳制态：标量输入 <0 或 >255，先钳回最近端点再量化。 */
    CLAMPED,

    /** 非法输入态：级数 <2、位深越界等退化口径；回执占位 0，不进正式统计与渲染。 */
    INVALID,
}

/**
 * 单通道标量量化回执。
 *
 * @param reconstructed 量化后回代的通道代表值 0..255
 * @param level 命中的级号 0..levels-1；非法为 0
 * @param error 原值减回代值（source - reconstructed）
 * @param mark 三态标记
 */
data class ScalarQuant2(
    val reconstructed: Int,
    val level: Int,
    val error: Int,
    val mark: Quant2Mark2,
)

/**
 * 单通道均匀量化明细。
 *
 * @param source 原始通道值（钳制前口径仅在回执备注，本件不存原文）
 * @param level 命中级号
 * @param reconstructed 回代代表值
 * @param error 原值减回代值
 */
data class ChannelOut2(
    val source: Int,
    val level: Int,
    val reconstructed: Int,
    val error: Int,
)

/**
 * 三维色量化回执（RGB 三轴均匀量化，Alpha 原样保留不参与量化）。
 *
 * @param argb 量化后回代的 ARGB 整数
 * @param sourceArgb 原始 ARGB 整数
 * @param channelErrors R/G/B 三通道逐项误差（source - reconstructed）
 * @param mark 三态标记
 */
data class ArgbQuant2(
    val argb: Int,
    val sourceArgb: Int,
    val channelErrors: List<Int>,
    val mark: Quant2Mark2,
)

/**
 * 位深降级回执（每通道保留高 bits 位，低位丢弃）。
 *
 * @param argb 降级后 ARGB 整数
 * @param sourceArgb 原始 ARGB 整数
 * @param keptBits 每通道保留的高位位数
 * @param channelErrors R/G/B 三通道逐项误差（source - reconstructed）
 * @param mark 三态标记
 */
data class DepthDowngrade2(
    val argb: Int,
    val sourceArgb: Int,
    val keptBits: Int,
    val channelErrors: List<Int>,
    val mark: Quant2Mark2,
)
