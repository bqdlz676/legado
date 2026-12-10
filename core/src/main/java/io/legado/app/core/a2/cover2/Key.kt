package io.legado.app.core.a2.cover2

/**
 * 封面缓存键：书 ID + 版本 + 尺寸三元组。
 * 为什么版本缺项只标 [assumed] 不阻断：离线镜像先到封面、版本后补的场景常见；缺版本仍可入
 * 缓存，只是命中比对时版本支路不参与，宁可宽命中也不把半截键丢弃。
 */
data class CoverKey(
    val bookId: String?,
    val version: String?,
    val width: Int,
    val height: Int,
    val assumed: Boolean,
) {

    /** 书 ID 是否在场；null / 空白记缺。 */
    val bookIdPresent: Boolean get() = !bookId.isNullOrBlank()

    /** 版本是否在场；null / 空白记缺。 */
    val versionPresent: Boolean get() = !version.isNullOrBlank()

    /**
     * 两键能否互命中：双方都有的支路必须相等；只有一侧有的支路不要求对齐。
     * 为什么不用 data class 自动 equals：null 支路会被硬判不等，半截键永远撞不上全键，
     * 与「缺字段仍可命中」的口径相反。尺寸是物理路，两侧都必须对齐。
     */
    fun matches(other: CoverKey): Boolean {
        if (bookIdPresent && other.bookIdPresent && bookId != other.bookId) return false
        if (versionPresent && other.versionPresent && version != other.version) return false
        return width == other.width && height == other.height
    }

    /** 稳定落盘串：缺项留空段位，同书同尺寸同版本必出同串。 */
    fun cacheTag(): String = "${bookId.orEmpty()}|${version.orEmpty()}|${width}x${height}"

    companion object {

        /**
         * 建键。
         * @param bookId 书 ID；空白视为缺。
         * @param version 封面版本；空白视为缺并标 [CoverKey.assumed]。
         * @param width 缓存目标宽（px）。
         * @param height 缓存目标高（px）。
         */
        fun build(bookId: String?, version: String?, width: Int, height: Int): CoverKey {
            // 空白版本归一为空段：避免同书同尺寸因版本串带空格出两个缓存键。
            val normalized = version?.trim().orEmpty()
            val assumed = normalized.isEmpty()
            return CoverKey(
                bookId = bookId,
                version = normalized.ifEmpty { null },
                width = width,
                height = height,
                assumed = assumed,
            )
        }
    }
}
