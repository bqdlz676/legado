package io.legado.app.audio.sfx

/**
 * 按资产键分别计时的连点去抖（判定项 B4）。
 *
 * 语义：
 * - 同一键距上一次**放行**事件不足 [intervalMs] 即判本次丢弃（返回 false，且不刷新时间戳）；
 * - 不同键各自独立计时，互不影响；
 * - [reset] 清表，清表后下一次调用直接放行。
 *
 * 约束：纯 JVM，不依赖 Android 类；时钟由 [nowMsSupplier] 注入，本类内部不直接取系统时间；
 * 不启线程 / 协程；状态为普通可变 Map，触发点为单线程 UI 线程，跨线程使用由调用方加锁。
 *
 * @param intervalMs 同键最小间隔，默认 [DEFAULT_INTERVAL_MS]；可按需配置。
 * @param nowMsSupplier 当前时钟毫秒数；测试注入可推进的假时钟，不 sleep 真实时间。
 */
class SfxDebounce(
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val nowMsSupplier: () -> Long,
) {
    private val lastAllowedMs = mutableMapOf<String, Long>()

    /**
     * 判断 [key] 本次触发是否放行。
     *
     * 放行：记录该键本次时间戳并返回 true；间隔内重复：返回 false，**不刷新**时间戳
     * （丢弃事件不占用下一次窗口，窗口始终从上一次真实放行时刻起算）。
     */
    fun shouldAllow(key: String): Boolean {
        val now = nowMsSupplier()
        val last = lastAllowedMs[key]
        if (last != null && now - last < intervalMs) return false
        lastAllowedMs[key] = now
        return true
    }

    /** 清掉全部键的时间戳；之后任意键下一次调用直接放行。 */
    fun reset() {
        lastAllowedMs.clear()
    }

    companion object {
        /** 默认最小间隔 60ms：覆盖 Tab 切换 / 按钮连点的重复触发窗口，不挡正常节奏的点按。 */
        const val DEFAULT_INTERVAL_MS = 60L
    }
}
