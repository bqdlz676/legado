package io.legado.app.core.host.thumb.cache

import io.legado.app.core.host.thumb.size.ThumbQuality
import io.legado.app.core.host.thumb.size.ThumbSpec

/**
 * 缩略图缓存键：书 id + 目标规格 + 内容版本。
 *
 * 为什么带版本：同一本书换了封面源 / 书内容更新后，旧位图必须整体失效；
 * 只看书 id 会把新封面画进旧缓存。为什么串化要稳定：磁盘文件名、内存索引键、
 * 去重判据都靠这份字符串，字段顺序与分隔符一旦改动，旧缓存全部错位。
 *
 * @property bookId 书稳定标识；空白 id 在构造期拒收。
 * @property spec 目标宽高与质量档，见 [ThumbSpec]。
 * @property version 封面 / 内容版本号；非正版本视为未发布，拒收。
 */
data class ThumbKey(
    val bookId: String,
    val spec: ThumbSpec,
    val version: Int,
) {
    init {
        require(bookId.isNotBlank()) { "bookId must not be blank" }
        require(version > 0) { "version must be positive, got $version" }
    }

    /** 稳定串化：`bookId|宽x高|质量档|v版本`；同字段同值必得同串。 */
    fun serialize(): String =
        "$bookId|${spec.width}x${spec.height}|${spec.quality.name}|v$version"

    override fun toString(): String = serialize()

    companion object {
        private const val SEP = "|"

        /**
         * 反解 [serialize] 的串；格式不符或数值非法返回 null（不抛异常，便于缓存清扫兜底）。
         */
        fun parse(raw: String?): ThumbKey? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split(SEP)
            if (parts.size != 4) return null
            val bookId = parts[0]
            val size = parts[1].lowercase().split("x")
            if (size.size != 2) return null
            val width = size[0].toIntOrNull() ?: return null
            val height = size[1].toIntOrNull() ?: return null
            val quality = ThumbQuality.entries.firstOrNull { it.name == parts[2] } ?: return null
            val version = parts[3].removePrefix("v").toIntOrNull() ?: return null
            return runCatching { ThumbKey(bookId, ThumbSpec(width, height, quality), version) }
                .getOrNull()
        }
    }
}
