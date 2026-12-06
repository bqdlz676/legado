package io.legado.app.core.reading.pagecache.cache

/**
 * 设备档内存预算：低 / 中 / 高三档；保底 1 页。
 *
 * 〔口径〕
 * - [forTier] 取档位基础字节数；若基础预算小于单页估算 [pageSizeBytes]，抬到单页大小
 *   （保底 1 页，避免一页都装不下的死局）；页大小 ≤ 0 时不抬档，返基础值。
 * - [classifyMb] 按设备内存（MB）分档：< [LOW_MAX_MB] 低，< [MEDIUM_MAX_MB] 中，
 *   其余高；负值夹到低档，不抛异常。
 * - 档位基础值为纯数值常量，不读系统属性、不做 IO。
 */
enum class CacheBudget(val baseBytes: Long) {
    LOW(256L * 1024),
    MEDIUM(512L * 1024),
    HIGH(1024L * 1024);

    companion object {
        const val LOW_MAX_MB = 256
        const val MEDIUM_MAX_MB = 512

        /** 按设备内存 MB 分档；负值落低档。 */
        fun classifyMb(memoryMb: Long): CacheBudget = when {
            memoryMb < LOW_MAX_MB -> LOW
            memoryMb < MEDIUM_MAX_MB -> MEDIUM
            else -> HIGH
        }

        /** 档位预算；低于单页大小时保底抬到单页大小。 */
        fun forTier(tier: CacheBudget, pageSizeBytes: Long): Long {
            val base = tier.baseBytes
            if (pageSizeBytes <= 0) return base
            return if (base < pageSizeBytes) pageSizeBytes else base
        }
    }
}
