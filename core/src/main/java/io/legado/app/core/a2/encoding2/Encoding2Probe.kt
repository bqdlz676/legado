package io.legado.app.core.a2.encoding2

/**
 * 编码判定回执（不可变纯数据）。
 *
 * @param encoding 采用编码名；无法判定为 [Encoding2Probe.UNKNOWN]
 * @param bomLength 文件头 BOM 占用字节数；无 BOM 为 0
 * @param state 三态 [Encoding2State]
 * @param halfCharCount 尾部半截多字节字符个数
 * @param invalidByteCount 落不进任何合法序列的字节个数
 * @param noSample 空样本兜底；此时编码为 UNKNOWN、状态 INVALID
 */
data class Encoding2Result(
    val encoding: String,
    val bomLength: Int,
    val state: Encoding2State,
    val halfCharCount: Int,
    val invalidByteCount: Int,
    val noSample: Boolean,
)

/**
 * 编码与 BOM 判定内核：BOM 识别 → UTF-8 严格校验 → GBK 双字节校验 → 半截字符标记。
 *
 * 纯函数口径：只吃 [ByteArray]，不读流、不引字符集库、无线程、无可变全局。
 * 优先级：BOM 显式证据 > UTF-8 严格合法 > GBK  plausible 双字节；都不成立判 INVALID。
 */
object Encoding2Probe {

    /** 无法判定时的编码占位，与真实编码名区分开。 */
    const val UNKNOWN: String = "UNKNOWN"

    private data class BomMark(val bytes: ByteArray, val encoding: String)

    private val BOMS: List<BomMark> = listOf(
        BomMark(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), "UTF-8"),
        BomMark(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00), "UTF-32LE"),
        BomMark(byteArrayOf(0x00, 0x00, 0xFE.toByte(), 0xFF.toByte()), "UTF-32BE"),
        BomMark(byteArrayOf(0xFF.toByte(), 0xFE.toByte()), "UTF-16LE"),
        BomMark(byteArrayOf(0xFE.toByte(), 0xFF.toByte()), "UTF-16BE"),
    )

    /**
     * 判定一段字节样本的编码。
     * 空样本直接返 INVALID + noSample=true；调用方不应把 UNKNOWN 当编码解码。
     */
    fun probe(bytes: ByteArray): Encoding2Result {
        if (bytes.isEmpty()) {
            return Encoding2Result(UNKNOWN, 0, Encoding2State.INVALID, 0, 0, noSample = true)
        }

        // 长前缀优先：UTF-32LE 的 FF FE 00 00 以 FF FE 起头，先匹配 4 字节免得被 2 字节 BOM 截走。
        BOMS.forEach { mark ->
            if (startsWith(bytes, mark.bytes)) {
                return Encoding2Result(
                    encoding = mark.encoding,
                    bomLength = mark.bytes.size,
                    state = Encoding2State.ASSUMED,
                    halfCharCount = 0,
                    invalidByteCount = 0,
                    noSample = false,
                )
            }
        }

        val utf8 = Encoding2ByteGram.scanUtf8(bytes)
        if (utf8.valid) {
            return Encoding2Result("UTF-8", 0, Encoding2State.ASSUMED, 0, 0, false)
        }
        if (utf8.invalidByteCount == 0 && utf8.halfCharCount > 0) {
            return Encoding2Result(
                encoding = "UTF-8",
                bomLength = 0,
                state = Encoding2State.CLAMPED,
                halfCharCount = utf8.halfCharCount,
                invalidByteCount = 0,
                noSample = false,
            )
        }

        val gbk = Encoding2ByteGram.scanGbk(bytes)
        if (gbk.valid) {
            return Encoding2Result("GBK", 0, Encoding2State.ASSUMED, 0, 0, false)
        }
        if (gbk.invalidByteCount == 0 && gbk.halfCharCount > 0) {
            return Encoding2Result(
                encoding = "GBK",
                bomLength = 0,
                state = Encoding2State.CLAMPED,
                halfCharCount = gbk.halfCharCount,
                invalidByteCount = 0,
                noSample = false,
            )
        }

        return Encoding2Result(
            encoding = UNKNOWN,
            bomLength = 0,
            state = Encoding2State.INVALID,
            halfCharCount = utf8.halfCharCount + gbk.halfCharCount,
            invalidByteCount = utf8.invalidByteCount + gbk.invalidByteCount,
            noSample = false,
        )
    }

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        prefix.forEachIndexed { i, b -> if (bytes[i] != b) return false }
        return true
    }
}
