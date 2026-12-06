package io.legado.app.core.backup.verify.hash

import java.security.MessageDigest

/**
 * 摘要计算器：对字节数组做摘要的纯函数；不碰文件、不读时钟、不取随机。
 *
 * 为什么输入只收 [ByteArray]：校验层拿到的是接线层已读入内存的条目字节，本层不打开
 * 任何流；截断、缺字节由上游在取字节阶段兜底。同一份输入在任何 JVM 上算出逐位一致。
 */
object DigestCalc {

    /**
     * 按 [spec] 计算 [bytes] 的摘要。
     *
     * @return 摘要字节；算法不可用、规格不自洽或产出宽度与规格不符时返回 null。null
     *   摘要按「未校验」支路落结论，禁当通过放行。
     */
    fun digest(spec: DigestSpec, bytes: ByteArray): ByteArray? {
        if (!spec.isValid()) return null
        val md = runCatching { MessageDigest.getInstance(spec.algorithm) }.getOrNull() ?: return null
        val out = md.digest(bytes)
        return if (out.size == spec.digestBytes) out else null
    }

    /** 摘要转小写十六进制；null 入参返回空串，供报告行展示兜底。 */
    fun toHex(bytes: ByteArray?): String {
        if (bytes == null) return ""
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
