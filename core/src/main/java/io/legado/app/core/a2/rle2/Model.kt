package io.legado.app.core.a2.rle2

/**
 * 轻量压缩三态标记（包内自声明，不跨包引用）：
 * - PLAIN：RLE / 字典编解正常，无推定、钳制、非法情形。
 * - ASSUMED：空输入推定态；空字节串回执留空结构，不冒充有效压缩结果。
 * - CLAMPED：越界钳制态；字典候选超上限时截断到上限，超出部分按字面量落盘。
 * - INVALID：非法条目态；RLE 编码流奇数长度、零计数游程等坏结构，回执占位并标脏。
 */
enum class CompMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 一次 RLE 游程回执：字节值、重复次数、三态标记。 */
data class RleRun2(val value: Byte, val count: Int, val mark: CompMark2)

/**
 * 一次压缩回执。
 * @param kind 体例标签："RLE" 游程编码 / "DICT" 字典替换
 * @param bytes 编码后字节串
 * @param originalSize 原始字节数
 * @param compressedSize 压缩后字节数
 * @param ratio 压缩率 = 压缩后 / 原始；原始为 0 时基线 1.0
 * @param compressible 是否真正压小；压缩后体积不小于原始即不可压
 * @param mark 三态标记
 */
data class CompressOut2(
    val kind: String,
    val bytes: ByteArray,
    val originalSize: Int,
    val compressedSize: Int,
    val ratio: Double,
    val compressible: Boolean,
    val mark: CompMark2,
)

/** RLE 解码回执：游程列表、还原字节串、三态标记。 */
data class RleOut2(val runs: List<RleRun2>, val restored: ByteArray, val mark: CompMark2)
