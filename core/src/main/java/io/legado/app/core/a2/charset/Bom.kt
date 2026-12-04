package io.legado.app.core.a2.charset

/**
 * 字节序标记（BOM）识别（纯 JVM 内核，零平台依赖）。
 * 为什么先认 BOM 再打分：BOM 是文件头自带的显式编码声明，优先级高于字节统计推断；
 * 一旦命中，编码口径不应再被后续启发式打分推翻。本件只看头部字节，不读流、不引字符集库。
 *
 * 〔冲突口径〕文件上层若另带声明编码（HTML meta / 书名配置），与 BOM 不一致时不静默选边：
 * 标 [Result.bomsConflict] 留痕，但返回编码仍以 BOM 为准——BOM 写在字节流里，比上层声明
 * 更贴近真实字节；声明与 BOM 一致则不标冲突。
 */
object Bom {

    /** 无 BOM 时的编码名占位：与真实编码名区分开，下游可据此走打分支路。 */
    const val NONE: String = "none"

    /**
     * BOM 识别结果（不可变纯数据）。
     * @param present 是否命中 BOM；未命中时 [encoding] = [NONE]、[bomLength] = 0。
     * @param encoding BOM 声明的规范编码名（UTF-8 / UTF-16LE / UTF-16BE / UTF-32LE / UTF-32BE）。
     * @param bomLength BOM 占用的字节数；解码正文时应跳过这一截。
     * @param bomsConflict 上层声明编码与 BOM 不一致；true 时返回编码仍以 BOM 为准。
     */
    data class Result(
        val present: Boolean,
        val encoding: String,
        val bomLength: Int,
        val bomsConflict: Boolean,
    )

    private val UTF8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private val UTF32LE = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00)
    private val UTF32BE = byteArrayOf(0x00, 0x00, 0xFE.toByte(), 0xFF.toByte())
    private val UTF16LE = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val UTF16BE = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    /**
     * 识别文件头 BOM。
     * 为什么先比 4 字节再比 2 字节：UTF-32LE 的 FF FE 00 00 以 FF FE 起头，
     * 若先匹配 UTF-16LE 会把 4 字节 BOM 截成 2 字节，漏判 UTF-32；长前缀优先才不串味。
     * @param bytes 文件字节样本（可为空；空样本判无 BOM）。
     * @param declared 上层声明编码；空白视为未声明，不参与冲突判定。
     */
    fun detect(bytes: ByteArray, declared: String? = null): Result {
        val match = matchPrefix(bytes) ?: return Result(present = false, NONE, bomLength = 0, bomsConflict = false)
        val conflict = declaredConflict(match.encoding, declared)
        return Result(present = true, encoding = match.encoding, bomLength = match.length, bomsConflict = conflict)
    }

    private fun matchPrefix(bytes: ByteArray): Mark? {
        if (bytes.isEmpty()) return null
        if (startsWith(bytes, UTF32LE)) return Mark("UTF-32LE", UTF32LE.size)
        if (startsWith(bytes, UTF32BE)) return Mark("UTF-32BE", UTF32BE.size)
        if (startsWith(bytes, UTF16LE)) return Mark("UTF-16LE", UTF16LE.size)
        if (startsWith(bytes, UTF16BE)) return Mark("UTF-16BE", UTF16BE.size)
        if (startsWith(bytes, UTF8)) return Mark("UTF-8", UTF8.size)
        return null
    }

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (index in prefix.indices) {
            if (bytes[index] != prefix[index]) return false
        }
        return true
    }

    /**
     * 冲突判定：声明归一化后既不等于 BOM 编码名，也不等于去掉端后缀的家族名（UTF-16 属族），
     * 才算冲突。为什么留族名相容：上层只写「UTF-16」不标大小端时，BOM 才负责补端，
     * 二者不矛盾，不应误标冲突。
     */
    private fun declaredConflict(encoding: String, declared: String?): Boolean {
        val declaredName = declared?.trim().orEmpty().uppercase()
        if (declaredName.isEmpty()) return false
        if (declaredName == encoding.uppercase()) return false
        val family = encoding.uppercase().replace("LE", "").replace("BE", "")
        return declaredName != family
    }

    private data class Mark(val encoding: String, val length: Int)
}
