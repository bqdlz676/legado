package io.legado.app.core.data.budget

/**
 * 设备内存预算快照：总内存 / 堆上限 / 数据面之外需保留的字节。
 *
 * 为什么单独成缝：可用字节必须由平台侧（系统内存读数、进程堆上限）归一后注入，内核不直读
 * 系统内存 API，保证纯 JVM 单测能钉住 2 核 3G 与低端机两档边界。
 *
 * 非法口径：0 / 负值、保留超过堆上限、堆上限超过总内存，都不抛异常——入参先钳到合法区间，
 * 同时把 [sane] 标为 false，让上层在体检页与降级日志里能看到「预算快照本身不可信」，
 * 而不是拿一组被静默修好的数字继续裁决。
 *
 * @param totalMemBytes 设备总内存字节；≤ 0 视为非法
 * @param heapLimitBytes 本进程堆上限字节；≤ 0 或超过总内存视为非法
 * @param reservedBytes 数据面之外必须保留的字节（其它进程内模块、图片解码余量等）；
 *   为负或超过堆上限视为非法
 */
data class DeviceBudget(
    val totalMemBytes: Long,
    val heapLimitBytes: Long,
    val reservedBytes: Long,
) {
    /**
     * 数据面可动用字节：堆上限 − 保留，钳在 [0, 总内存]；永不为负。
     * 钳制规则：总内存先去负；堆上限钳到 [0, 总内存]；保留钳到 [0, 堆上限]；
     * 可用 = 堆上限 − 保留，再去一次负。
     */
    val availableBytes: Long

    /** 原始入参是否全部合法；任一越界即 false。钳制后仍可出裁决，但调用方须留痕提示。 */
    val sane: Boolean

    init {
        val total = totalMemBytes.coerceAtLeast(0L)
        val heap = heapLimitBytes.coerceIn(0L, total)
        val reserved = reservedBytes.coerceIn(0L, heap)
        availableBytes = (heap - reserved).coerceAtLeast(0L)
        sane = totalMemBytes > 0L &&
            heapLimitBytes > 0L &&
            reservedBytes >= 0L &&
            heapLimitBytes <= totalMemBytes &&
            reservedBytes <= heapLimitBytes
    }
}
