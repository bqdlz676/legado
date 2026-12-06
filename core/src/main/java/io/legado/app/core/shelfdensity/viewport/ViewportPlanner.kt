package io.legado.app.core.shelfdensity.viewport

import kotlin.math.max
import kotlin.math.min

/**
 * 可见窗口门面 · 书脊布局 + 原始窗口 → 钳制区间、半露吸附与可见清单（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出窗口区间与可见序号；窗口滚动、半露动画归接线层另单。
 *
 * 口径顺序：内容宽闸 → 窗口端点归一 → 越界钳制 → 重叠判定 → 半露吸附（过半纳入 / 不足剔除）
 * → 切片归并。窗口恒钳在 [0, contentWidthPx]；不读系统钟、不引随机源。
 */
object ViewportPlanner {

    /**
     * 算单窗口可见切片。
     * @param spines 书脊布局快照；列表本身不被改写（纯函数）。
     * @param rawStartPx 原始窗口左缘（像素）。
     * @param rawEndPx 原始窗口右缘（像素）。
     * @param contentWidthPx 整条书架内容宽（像素）；越界窗口以此钳制。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun plan(
        spines: List<ViewportSpine>,
        rawStartPx: Int,
        rawEndPx: Int,
        contentWidthPx: Int,
    ): ViewportResult {
        // 内容宽闸：内容宽为负说明布局口径错乱；不按 0 宽静默兜底。
        if (contentWidthPx < 0) {
            return ViewportResult.InsufficientData(
                "内容宽 ${contentWidthPx}px（负），布局口径非法；须上层回传非负内容宽",
            )
        }

        // 端点归一：起点终点倒挂先交换，钳制判定以归一后区间为准。
        val start0 = min(rawStartPx, rawEndPx)
        val end0 = max(rawStartPx, rawEndPx)

        // 越界钳制：窗口双向钳到 [0, contentWidthPx]；触边置 clamped，不回弹不留越界区间。
        val start = start0.coerceIn(0, contentWidthPx)
        val end = end0.coerceIn(0, contentWidthPx)
        val clamped = start != start0 || end != end0

        val kept = mutableListOf<ViewportSpine>()
        var snapIn = false
        var snapOut = false
        var snapStart = start
        var snapEnd = end

        spines.forEach { spine ->
            // 非法脊剔除：宽度 ≤0 不参与重叠与吸附。
            if (spine.widthPx <= 0) return@forEach
            val right = spine.leftPx + spine.widthPx
            // 重叠判定：脊区间与窗口区间相交即候选；不相交直接跳过。
            val overlaps = spine.leftPx < end && right > start
            if (!overlaps) return@forEach

            val portion = min(right, end) - max(spine.leftPx, start)
            val revealRatio = portion.toFloat() / spine.widthPx.toFloat()

            // 半露判定：露出不足整幅即跨边；过半吸附进窗，不足半幅吸出窗口。
            val halfExposed = portion < spine.widthPx
            if (halfExposed && revealRatio >= ViewportConstants.HALF_REVEAL_RATIO - ViewportConstants.VIEW_EPS) {
                snapIn = true
                kept += spine
                // 吸附进窗：窗口边缘外扩到该脊外缘；外扩后再由内容宽钳制一道。
                snapStart = min(snapStart, spine.leftPx)
                snapEnd = max(snapEnd, right)
            } else if (halfExposed) {
                snapOut = true
                // 吸附出窗：半露不足幅，不进可见清单。
            } else {
                kept += spine
            }
        }

        // 吸附外扩后的窗口再钳制一道，防止吸附把窗口推出内容边界。
        val finalStart = snapStart.coerceIn(0, contentWidthPx)
        val finalEnd = snapEnd.coerceIn(finalStart, contentWidthPx)

        val snap = when {
            snapIn -> ViewportSnap.SNAP_IN
            snapOut -> ViewportSnap.SNAP_OUT
            else -> ViewportSnap.NONE
        }

        val visibleIds = kept.map { it.id }
        val firstIndex = kept.firstOrNull()?.index ?: -1
        val lastIndex = kept.lastOrNull()?.index ?: -1

        return ViewportResult.Computed(
            ViewportSlice(
                window = ViewportWindow(startPx = finalStart, endPx = finalEnd),
                firstIndex = firstIndex,
                lastIndex = lastIndex,
                visibleIds = visibleIds,
                snap = snap,
                clamped = clamped,
            ),
        )
    }

    /**
     * 批量算窗口切片；非法请求（内容宽为负）不出现在结果列表。
     * @param spines 书脊布局快照。
     * @param requests 原始窗口清单。
     * @param contentWidthPx 整条书架内容宽（像素）。
     * @return 逐窗口切片，次序与输入请求一致。
     */
    fun planBatch(
        spines: List<ViewportSpine>,
        requests: List<ViewportRequest>,
        contentWidthPx: Int,
    ): List<ViewportSlice> = requests.mapNotNull { request ->
        when (val result = plan(spines, request.startPx, request.endPx, contentWidthPx)) {
            is ViewportResult.Computed -> result.slice
            is ViewportResult.InsufficientData -> null
        }
    }
}
