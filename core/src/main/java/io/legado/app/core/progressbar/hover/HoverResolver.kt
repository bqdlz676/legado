package io.legado.app.core.progressbar.hover

/**
 * 悬停反查结果（不可变纯数据）。
 *
 * @param chapterIndex 命中 / 回退章节序号；未命中为 -1
 * @param title 命中 / 回退章名；未命中为空串
 * @param position 原始悬停位置（归一化，原样带回供上层画锚点）
 * @param matched 是否直接落在章节区间内；回退 / 未命中为 false
 * @param fallback 是否经最近章回退给出身份；直接命中为 false
 */
data class HoverResult(
    val chapterIndex: Int,
    val title: String,
    val position: Float,
    val matched: Boolean,
    val fallback: Boolean,
)

/**
 * 反查产出：结果 + 统计留痕。
 */
data class HoverOutcome(
    val result: HoverResult,
    val report: HoverReport,
)

/**
 * 悬停位置到章名反查纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：位置 → 章名的二分定位、章间空隙与越界回退都是给定章节参照后的纯规则
 * 计算，不读时钟、不读全局状态、不持有视图状态；弹窗渲染、长按归属接线层另单。
 *
 * 〔口径冻结〕
 * - 参照清单按起点确定性排序后再二分；二分找「起点 <= 落点 + 容差」的最后一章。
 * - 命中口径：落点 <= 该章终点 + 容差；端点贴边按命中处理（容差见 HoverPolicy 注释）。
 * - 越界回退：落点早于首章起点 / 晚于末章终点，回最近首尾章，记 outOfRange 与 fallback。
 * - 章间空隙：落点不在任何章内时，按到左右章界的距离取最近章；回退开关关闭则判未命中。
 * - 空参照：出空身份（chapterIndex=-1、title=""），不抛异常。
 */
object HoverResolver {

    /**
     * 反查入口：空参照兜底 → 越界判定 → 二分定位 → 命中 / 空隙回退。
     *
     * 为什么收口在本入口：章节参照清单只由上层注入，本入口不就地改写；二分、越界与
     * 空隙回退只随本入口推进，同输入重复反查结论一致。
     *
     * @param refs 章节参照清单；空表出空身份，不抛运行时异常
     * @param position 悬停位置（归一化）
     * @param nowMs 反查时刻（毫秒，入参化，禁读系统钟）
     * @param policy 反查口径策略；缺省走 [HoverPolicy.defaultPolicy]
     */
    fun resolve(
        refs: List<ChapterRef>,
        position: Float,
        nowMs: Long,
        policy: HoverPolicy = HoverPolicy.defaultPolicy(),
    ): HoverOutcome {
        val traces = mutableListOf<HoverTrace>()
        var hit = 0
        var fallback = 0
        var outOfRange = 0

        // 空参照兜底：无章节可反查，出空身份留痕。
        if (refs.isEmpty()) {
            traces += HoverTrace(position, -1, "", "参照清单为空，回空身份", nowMs)
            val report = HoverReport(1, 0, 1, 0, traces, nowMs)
            return HoverOutcome(HoverResult(-1, "", position, matched = false, fallback = true), report)
        }

        // 确定性排序：起点 → 章序；排序只影响二分下标，不改写参照内容。
        val sorted = refs.sortedWith(compareBy({ it.start }, { it.chapterIndex }))
        val first = sorted.first()
        val last = sorted.last()
        val tol = policy.tolerance

        // 越界判定：早于首章 / 晚于末章，直接回最近首尾章。
        if (position < first.start - tol) {
            outOfRange++
            fallback++
            traces += HoverTrace(position, first.chapterIndex, first.title, "落点早于首章起点，回退首章", nowMs)
            val report = HoverReport(1, 0, fallback, outOfRange, traces, nowMs)
            return HoverOutcome(
                HoverResult(first.chapterIndex, first.title, position, matched = false, fallback = true),
                report,
            )
        }
        if (position > last.end + tol) {
            outOfRange++
            fallback++
            traces += HoverTrace(position, last.chapterIndex, last.title, "落点晚于末章终点，回退末章", nowMs)
            val report = HoverReport(1, 0, fallback, outOfRange, traces, nowMs)
            return HoverOutcome(
                HoverResult(last.chapterIndex, last.title, position, matched = false, fallback = true),
                report,
            )
        }

        // 二分定位：找起点 <= 落点 + 容差的最后一章。
        val idx = binarySearchLastStart(sorted, position, tol)

        if (idx >= 0 && position <= sorted[idx].end + tol) {
            val ref = sorted[idx]
            hit++
            traces += HoverTrace(position, ref.chapterIndex, ref.title, "二分定位直接命中章节区间", nowMs)
            val report = HoverReport(1, hit, 0, 0, traces, nowMs)
            return HoverOutcome(
                HoverResult(ref.chapterIndex, ref.title, position, matched = true, fallback = false),
                report,
            )
        }

        // 章间空隙：按到左右章界距离取最近章；开关关闭判未命中。
        val nearest = nearestInGap(sorted, idx, position)
        if (!policy.fallbackToNearest || nearest == null) {
            traces += HoverTrace(position, -1, "", "章间空隙且回退开关关闭，判未命中", nowMs)
            val report = HoverReport(1, 0, 0, 0, traces, nowMs)
            return HoverOutcome(HoverResult(-1, "", position, matched = false, fallback = false), report)
        }
        fallback++
        traces += HoverTrace(position, nearest.chapterIndex, nearest.title, "章间空隙，回退最近章", nowMs)
        val report = HoverReport(1, 0, fallback, 0, traces, nowMs)
        return HoverOutcome(
            HoverResult(nearest.chapterIndex, nearest.title, position, matched = false, fallback = true),
            report,
        )
    }

    /**
     * 手写二分：返回起点 <= 落点 + 容差的最后一章下标；不存在返回 -1。
     * 为什么手写：不依赖标准库二分扩展的下标约定，边界口径在此一处可见可复核。
     */
    private fun binarySearchLastStart(sorted: List<ChapterRef>, position: Float, tol: Float): Int {
        var lo = 0
        var hi = sorted.lastIndex
        var idx = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (sorted[mid].start <= position + tol) {
                idx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return idx
    }

    /**
     * 空隙最近章：左章界距离 vs 右章界距离，取近者；等距取左章。
     * @param idx 二分落到的左章下标；-1 时只可能靠右章（越界已在前面拦截，此处兜底）。
     */
    private fun nearestInGap(sorted: List<ChapterRef>, idx: Int, position: Float): ChapterRef? {
        val left = sorted.getOrNull(idx)
        val right = sorted.getOrNull(idx + 1)
        if (left == null) return right
        if (right == null) return left
        val leftGap = position - left.end
        val rightGap = right.start - position
        return if (rightGap < leftGap) right else left
    }
}
