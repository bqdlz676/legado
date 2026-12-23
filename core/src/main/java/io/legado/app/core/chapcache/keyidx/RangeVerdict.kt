package io.legado.app.core.chapcache.keyidx

/**
 * 区间归一规划的封闭结论（零平台依赖）。
 *
 * 为什么结论独立成 sealed 件：归一失败是「输入非法留痕」而不是「合并出空段」，两者接线层
 * 处理不同——拒绝分支要回源报错并阻断写入缓存表；正常分支才回传合并后的区间清单。
 * 三态互斥，禁 `null`、禁静默降级到默认区间。
 */
sealed interface RangeVerdict {

    /** 正常结论：相交 / 相邻区间已归一，清单按起点升序，段间既不相交也不相邻。 */
    data class Normalized(
        val merged: List<ChapterRange>,
        val inputCount: Int,
        val mergedCount: Int,
    ) : RangeVerdict

    /** 不可受理：存在空区间 / 负章号等非法输入；记录首个非法区间的端点与原因。 */
    data class Rejected(
        val reason: String,
        val start: Int,
        val endInclusive: Int,
    ) : RangeVerdict
}
