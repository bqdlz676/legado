package io.legado.app.core.a2.bitfield2

/**
 * 位域三态标记（包内自声明，不跨包引用）：
 * - [PLAIN] 正常：位区间读写 / 全零全一校验直出，无推定、钳制、非法情形。
 * - [ASSUMED] 推定：空位域基线，未读出任何位，回执留空态不冒充有效读出值。
 * - [CLAMPED] 钳制：位域超出字节序列末尾，宽度夹取到剩余可用位。
 * - [INVALID] 非法：起始位越界、位宽小于 1，回执占位不写入。
 */
enum class BitMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 位域填充状态：空位 / 全零 / 全一 / 混合；全零与全一互斥，不可同态。 */
enum class FieldState2 { EMPTY, ALL_ZERO, ALL_ONE, MIXED }

/**
 * 一次位域读出回执。
 *
 * @param value 读出的无符号长值（位内低位先拼）
 * @param width 实际生效的位宽
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class BitRead2(
    val value: Long,
    val width: Int,
    val mark: BitMark2,
    val issue: String?,
)

/**
 * 一次位域写入回执。
 *
 * @param bytes 写入后的字节序列副本（0..255，只读）；非法时原样返回入参副本
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class BitWrite2(
    val bytes: List<Int>,
    val mark: BitMark2,
    val issue: String?,
)

/**
 * 一次全零 / 全一校验回执。
 *
 * @param state 填充状态
 * @param zeroBits 域内零位个数
 * @param oneBits 域内一位个数
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class BitFieldCheck2(
    val state: FieldState2,
    val zeroBits: Int,
    val oneBits: Int,
    val mark: BitMark2,
    val issue: String?,
)
