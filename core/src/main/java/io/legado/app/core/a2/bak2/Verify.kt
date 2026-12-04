package io.legado.app.core.a2.bak2

/**
 * 一张表的备份留痕：表名与其内容校验和。
 *
 * @param table 表名；与期望清单按同名对齐
 * @param checksum 内容校验和，口径见 [BackupVerifier.CHECKSUM_ALGORITHM]
 */
data class VerifiedTable(
    val table: String,
    val checksum: String,
)

/**
 * 备份校验回执：是否完整，以及缺表、校验和不一致的明细表。
 *
 * 为什么明细要逐表列出而不是只给一个布尔：上层恢复失败时必须知道是哪几张表坏了，
 * 布尔回执只会触发「整包重备」，重备代价与用户等待都更大；留清单可做单表补备。
 *
 * @param incomplete 存在缺表或校验和不一致即为 true
 * @param missingTables 期望存在但实际清单中缺失的表名
 * @param mismatchTables 两边都在但校验和对不上的表名
 */
data class VerificationResult(
    val incomplete: Boolean,
    val missingTables: List<String>,
    val mismatchTables: List<String>,
)

/**
 * 备份校验：条数对账 + 逐表校验和比对；不一致标 incomplete 并列出缺表。
 *
 * 为什么校验和只做对账不做防篡改：备份完整性回答「数据有没有丢、有没有变」，
 * 被蓄意篡改的证明属签名层职责；本层不引入密码学库，保持纯标准库口径。
 */
object BackupVerifier {

    /**
     * 校验和算法标签：FNV-1a 32 位。
     *
     * 为什么选它：本层是零平台依赖的纯 JVM 内核，`java.util.zip.CRC32` 与
     * `java.security.MessageDigest` 都属平台/扩展库，引入会破 core 纯净口径；
     * FNV-1a 单轮「异或字符码再乘质数」即可复算，32 位碰撞概率对备份对账足够，
     * 任何标准 Kotlin 实现复算结果一致，便于跨端比对。
     */
    const val CHECKSUM_ALGORITHM = "FNV1A-32"

    /** FNV-1a 32 位偏移基数；算法常量集中于此，避免散落魔法数。 */
    private const val FNV_OFFSET_BASIS = 2166136261L

    /** FNV-1a 32 位质数；与偏移基数成对出现，改其一必须同改。 */
    private const val FNV_PRIME = 16777619L

    /** 32 位掩码：保证哈希值在无符号 32 位内滚动，不随 Long 高位膨胀。 */
    private const val MASK_32 = 0xFFFFFFFFL

    /**
     * 计算一段内容的 FNV-1a 32 位校验和，返回 8 位小写十六进制串。
     *
     * 空内容有确定哈希（偏移基数自身），不返空串，避免空表对账时被判成缺校验和。
     */
    fun checksum(content: String): String {
        var hash = FNV_OFFSET_BASIS
        for (unit in content) {
            hash = hash xor unit.code.toLong()
            hash = (hash * FNV_PRIME) and MASK_32
        }
        return hash.toString(16).padStart(8, '0')
    }

    /**
     * 对账期望清单与实际清单。
     *
     * 口径：以期望清单为准逐表核对——实际缺表进 [VerificationResult.missingTables]；
     * 两边都在而校验和不同进 [VerificationResult.mismatchTables]；实际多出的表
     * 不视为不完整（多备表不破坏恢复），故不列入回执。
     */
    fun verify(expected: List<VerifiedTable>, actual: List<VerifiedTable>): VerificationResult {
        val actualByTable: Map<String, String> = actual.associate { it.table to it.checksum }
        val missing = mutableListOf<String>()
        val mismatch = mutableListOf<String>()

        for (expectedTable in expected) {
            val actualChecksum = actualByTable[expectedTable.table]
            when {
                actualChecksum == null -> missing += expectedTable.table
                actualChecksum != expectedTable.checksum -> mismatch += expectedTable.table
            }
        }

        return VerificationResult(
            incomplete = missing.isNotEmpty() || mismatch.isNotEmpty(),
            missingTables = missing,
            mismatchTables = mismatch,
        )
    }
}
