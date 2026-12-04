package io.legado.app.core.pack

/**
 * 落盘前空间预检：按待落盘字节总量预留「×2 + 余量」。
 *
 * 为什么 ×2：下载期 .part 与解包期 staging 目录会短暂共存（正式 rename 前两者都在），
 * 只按片体 ×1 预留会在解包环节顶爆磁盘；再加 [MARGIN_BYTES] 余量吸收文件系统簇大小 /
 * 目录项开销与同机其它写入。预检口径按选择集的待下总量（[PackStore.pendingBytes]），
 * 不再只看单片：用户选了多片时要一次算清整批占用，避免下到第二批才发现盘满。
 */
class StorageGuard(
    private val disk: PackDiskPort,
    private val marginBytes: Long = MARGIN_BYTES,
) {

    /** 预检结论：放行 / 拒绝（带原因与实测、所需字节数）。 */
    sealed interface GuardResult {

        /** 空间满足待落盘总量。 */
        object Ok : GuardResult

        /**
         * 空间不足，拒下。
         *
         * @param reason 推迟原因文案，直接进 Planner 的 deferred 表。
         * @param free 实测剩余字节；取不到为 -1。
         * @param need 预检所需字节（待落盘总量 ×2 + 余量）。
         */
        data class Denied(val reason: String, val free: Long, val need: Long) : GuardResult
    }

    /**
     * 预检一批待落盘字节是否落得下。
     *
     * @param pendingBytes 待落盘总量（清单字节口径，未装片求和）；≤0 按 0 处理。
     */
    fun ensure(pendingBytes: Long): GuardResult {
        val need = pendingBytes.coerceAtLeast(0L) * 2 + marginBytes
        val free = disk.freeBytes()
        if (free < 0L) {
            // 空间取不到：不臆造充足放行，按不足拒下，交装配层补真实空间源后重试。
            return GuardResult.Denied("剩余空间不可读取，保守拒下", free, need)
        }
        if (free < need) {
            return GuardResult.Denied(
                "存储不足：需 $need 字节（待落盘 ×2 + 余量），实测剩余 $free 字节",
                free,
                need,
            )
        }
        return GuardResult.Ok
    }

    companion object {
        /** 固定余量 20 MiB：吸收簇大小 / 目录项与并发写入，契约第六节前置检查口径。 */
        const val MARGIN_BYTES: Long = 20L * 1024L * 1024L
    }
}
