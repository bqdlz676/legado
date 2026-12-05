package io.legado.app.core.a2.bitpack2

/**
 * 位打包三态标记（包内自声明，不跨包引用）：
 * - PLAIN：位域 / 整数字段 / varint 正常读写，无推定、钳制、非法情形。
 * - ASSUMED：空输入推定态；缓冲区为空时回执留基线 0，不冒充有效读出值。
 * - CLAMPED：越界钳制态；数值超出位域无符号范围，按位掩码截断后落盘。
 * - INVALID：非法条目态；位宽越界、偏移越界、varint 续接截断 / 64 位溢出，回执占位不写入。
 */
enum class PackMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 位序：LSB_FIRST 域内低位先填（标准紧凑打包）；MSB_FIRST 域内高位先填。 */
enum class BitOrder2 { LSB_FIRST, MSB_FIRST }

/** 整数字节序：LE 小端（低字节在前）；BE 大端（高字节在前）。 */
enum class Endian2 { LE, BE }

/** 一次定长位域读出回执：读出的无符号长值 + 三态标记。 */
data class FieldRead2(val value: Long, val mark: PackMark2)

/** 一次 varint 读出回执：解码值、本次消费字节数、三态标记。 */
data class VarintRead2(val value: Long, val consumed: Int, val mark: PackMark2)
