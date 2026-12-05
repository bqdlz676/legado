package io.legado.app.core.a2.rle2

/**
 * 轻量游程编码内核（纯算：只吃 ByteArray，无 IO / 流 / 线程 / 可变全局）。
 *
 * 编码体例：每段游程落一对 (count: UByte, value: Byte)；单段计数上限 [MAX_RUN]，
 * 超长游程拆成多段续接，避免计数字节溢出。解码逐对还原，坏结构就地标脏不崩。
 */
object Rle2 {

    /** 单段计数上限：计数字节为无符号 8 位，0..255。 */
    private const val MAX_RUN = 255

    /** 分析字节串游程；空输入返回空列表。 */
    fun analyze(bytes: ByteArray): List<RleRun2> {
        if (bytes.isEmpty()) return emptyList()
        val runs = ArrayList<RleRun2>()
        var i = 0
        while (i < bytes.size) {
            var j = i
            while (j < bytes.size && bytes[j] == bytes[i]) j++
            runs.add(RleRun2(bytes[i], j - i, CompMark2.PLAIN))
            i = j
        }
        return runs
    }

    /** RLE 编码；空输入标 ASSUMED，不可压。 */
    fun encode(bytes: ByteArray): CompressOut2 {
        if (bytes.isEmpty()) {
            return CompressOut2("RLE", ByteArray(0), 0, 0, 1.0, false, CompMark2.ASSUMED)
        }
        val out = ArrayList<Byte>()
        for (run in analyze(bytes)) {
            var remaining = run.count
            while (remaining > 0) {
                val chunk = minOf(MAX_RUN, remaining)
                out.add(chunk.toByte())
                out.add(run.value)
                remaining -= chunk
            }
        }
        val compressed = out.toByteArray()
        val ratio = compressed.size.toDouble() / bytes.size
        return CompressOut2(
            kind = "RLE",
            bytes = compressed,
            originalSize = bytes.size,
            compressedSize = compressed.size,
            ratio = ratio,
            compressible = compressed.size < bytes.size,
            mark = CompMark2.PLAIN,
        )
    }

    /**
     * RLE 解码。
     * 奇数长度流判 INVALID 且还原为空；零计数游程跳过并把整批复文号标 INVALID，其余游程照常还原。
     */
    fun decode(bytes: ByteArray): RleOut2 {
        if (bytes.isEmpty()) return RleOut2(emptyList(), ByteArray(0), CompMark2.ASSUMED)
        if (bytes.size % 2 != 0) return RleOut2(emptyList(), ByteArray(0), CompMark2.INVALID)

        val runs = ArrayList<RleRun2>()
        val restored = ArrayList<Byte>()
        var invalid = false
        var i = 0
        while (i + 1 < bytes.size) {
            val count = bytes[i].toInt() and 0xFF
            val value = bytes[i + 1]
            if (count == 0) {
                invalid = true
            } else {
                runs.add(RleRun2(value, count, CompMark2.PLAIN))
                repeat(count) { restored.add(value) }
            }
            i += 2
        }
        val mark = if (invalid) CompMark2.INVALID else CompMark2.PLAIN
        return RleOut2(runs, restored.toByteArray(), mark)
    }
}
