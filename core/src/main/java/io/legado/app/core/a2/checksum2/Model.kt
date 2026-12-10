package io.legado.app.core.a2.checksum2

/**
 * 校验和三态标记（包内自声明，不跨包引用）：
 * - PLAIN：CRC32 / Adler-32 / 累加校验 / 差异定位正常完成。
 * - ASSUMED：空输入推定态；回执留基线值（CRC 0、Adler 1、累加 0），不冒充有效校验值。
 * - CLAMPED：本包无越界入参口径，枚举行保留以对齐三态约定，当前不落值。
 * - INVALID：非法条目态；两段输入长度不一致等不可比对情形，差异回执占位空表。
 */
enum class ChecksumMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 一次 CRC32 回执：无符号 32 位值（Long 低 32 位）+ 三态标记。 */
data class Crc32Read2(val value: Long, val mark: ChecksumMark2)

/** 一次 Adler-32 回执：无符号 32 位值（Long 低 32 位）+ 三态标记。 */
data class AdlerRead2(val value: Long, val mark: ChecksumMark2)

/** 一次累加校验回执：校验值 + 三态标记。 */
data class SumRead2(val value: Int, val mark: ChecksumMark2)

/** 一次差异定位回执：相异下标列表 + 三态标记。 */
data class DiffReport2(val differing: List<Int>, val mark: ChecksumMark2)
