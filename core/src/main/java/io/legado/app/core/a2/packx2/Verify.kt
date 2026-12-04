package io.legado.app.core.a2.packx2

/**
 * 单块校验结果。[corrupt] 为校验值不一致，[missing] 为块体缺失；
 * 两类都只标记，不中断其余块的校验。[actualCrc] 缺失时记 0。
 */
data class BlockVerification(
    val index: Int,
    val corrupt: Boolean,
    val missing: Boolean,
    val expectedCrc: Long,
    val actualCrc: Long,
)

/**
 * 校验清单：逐块结果 + 缺块号汇总。[missing] 为缺失块号有序列表，
 * [corruptCount] / [missingCount] 为两类计数，供统计与上层决定是否回源补块。
 */
data class VerifyManifest(
    val results: List<BlockVerification>,
    val missing: List<Int>,
    val corruptCount: Long,
    val missingCount: Long,
)

/**
 * 块校验器。校验值用标准 CRC32 逐项手算：内核不引压缩包工具类，
 * 保持纯 JVM、可在无平台依赖环境下复算同一结果。
 */
object Verifier {

    /** CRC32 查表：生成一次复用，避免每块重复算多项式。 */
    private val table: IntArray = IntArray(256) { i ->
        var c = i
        repeat(8) {
            c = if ((c and 1) == 1) 0xEDB88320L.toInt() xor (c ushr 1) else c ushr 1
        }
        c
    }

    /** 按字节序列算 CRC32，返无符号 32 位值（Long 承载，避免 Int 符号位干扰比较）。 */
    fun crc32(bytes: List<Int>): Long {
        var crc = 0xFFFFFFFFL.toInt()
        for (raw in bytes) {
            val byte = raw and 0xFF
            crc = table[(crc xor byte) and 0xFF] xor (crc ushr 8)
        }
        return (crc xor 0xFFFFFFFFL.toInt()).toLong() and 0xFFFFFFFFL
    }

    /**
     * 校验单块。[bytes] 为 null 判缺块 missing；块体在则比对 CRC，不一致标 corrupt。
     * 任何异常都不抛出：结论落在标记上，由上层决定重试或丢弃。
     */
    fun verify(index: Int, expectedCrc: Long, bytes: List<Int>?): BlockVerification {
        if (bytes == null) {
            return BlockVerification(index, corrupt = false, missing = true, expectedCrc, actualCrc = 0L)
        }
        val actual = crc32(bytes)
        return BlockVerification(
            index = index,
            corrupt = actual != expectedCrc,
            missing = false,
            expectedCrc = expectedCrc,
            actualCrc = actual,
        )
    }

    /** 汇总逐块结果：缺块号进清单，corrupt / missing 分别计数；顺序与入参一致。 */
    fun summarize(results: List<BlockVerification>): VerifyManifest {
        val missing = results.filter { it.missing }.map { it.index }
        val corruptCount = results.count { it.corrupt }.toLong()
        return VerifyManifest(
            results = results,
            missing = missing,
            corruptCount = corruptCount,
            missingCount = missing.size.toLong(),
        )
    }
}
