package io.legado.app.core.a2.zipx2

/** 压缩方式；来源未标明时落 UNKNOWN，不替条目猜压缩算法。 */
enum class Method { STORED, DEFLATED, UNKNOWN }

/**
 * 压缩包条目。[unsafe] 为上级跳转嫌疑，[oversized] 为超过大小上限；
 * [reason] 留痕：命中哪一类、为什么标记，供上层拒绝或单独审计，不就地抛异常。
 */
data class ZipEntry(
    val path: String,
    val size: Long,
    val method: Method,
    val unsafe: Boolean,
    val oversized: Boolean,
    val reason: String,
)

/**
 * 条目装配与标记判定。只做路径与大小的静态核对，不读包体、不解压——
 * 内核层先把危险与超限条目拦在选取之前，避免拿可疑路径去落盘。
 */
object EntryFactory {

    /** 单条目默认上限：64 MiB。为什么给上限：恶意包可用超大条目撑爆内存或磁盘。 */
    const val DEFAULT_MAX_SIZE: Long = 64L * 1024L * 1024L

    /**
     * 装配一条条目。[maxSize] 可按装配场景收紧；大小为负在 [reason] 留痕但不单列标记，
     * 因为非法尺寸属于上游来源问题，本层不据此改变选取口径。
     */
    fun parse(path: String?, size: Long, method: Method, maxSize: Long = DEFAULT_MAX_SIZE): ZipEntry {
        val cleanPath = path ?: ""
        val unsafe = isUnsafe(cleanPath)
        val oversized = size >= 0L && size > maxSize
        val reasons = ArrayList<String>()
        if (unsafe) reasons.add("路径含上级跳转段")
        if (size < 0L) reasons.add("大小为负")
        else if (size > maxSize) reasons.add("大小超过条目上限")
        return ZipEntry(
            path = cleanPath,
            size = size,
            method = method,
            unsafe = unsafe,
            oversized = oversized,
            reason = reasons.joinToString("；"),
        )
    }

    /**
     * 上级跳转判定：按 `/` 与 `\` 切段，任一段为独立 `..` 即判 unsafe。
     * 为什么只认独立段：形如 `a..b.epub` 的点号文件名不含跳转语义，整串搜 `..` 会误伤；
     * 真正的目录穿越靠独立 `..` 段实现，切段判定既拦住穿越又放过合法文件名。
     */
    fun isUnsafe(path: String): Boolean {
        if (path.isEmpty()) return false
        val segments = path.split("/", "\\")
        return segments.any { segment -> segment == ".." }
    }
}
