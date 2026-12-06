package io.legado.app.core.backup.verify.hash

/**
 * 摘要算法标识与摘要长度（纯数据，不持实例、不读时钟、不碰落盘）。
 *
 * 为什么把长度随算法一起登记：比对前先按长度排掉截断 / 拼接错误，宽度不对的摘要继续
 * 逐字节比对没有意义；长度口径冻结在本规格里，更换算法即历史备份不可校验，禁调常数。
 *
 * @param algorithm JDK 摘要算法名（如 "SHA-256"）；空串不是合法标识。
 * @param digestBytes 摘要字节长度；必须为正数。
 */
data class DigestSpec(
    val algorithm: String,
    val digestBytes: Int,
) {

    /** 规格自洽：算法名非空白、长度为正；不自洽的规格不得进清单、不得进比对。 */
    fun isValid(): Boolean = algorithm.isNotBlank() && digestBytes > 0

    companion object {
        /** SHA-256：32 字节，备份条目摘要默认口径。 */
        val SHA_256: DigestSpec = DigestSpec("SHA-256", 32)

        /** MD5：16 字节，仅用于兼容旧备份指纹，新备份不推荐使用。 */
        val MD5: DigestSpec = DigestSpec("MD5", 16)
    }
}
