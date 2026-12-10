package io.legado.app.ui.main

import kotlin.math.floor

/**
 * 书架网格列数自适应解析器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（沿 [GridColumnState] 状态件分工边界）：
 *  - 列数：`floor((屏宽 + 间距) / (目标卡宽 + 间距))`，即 n 张目标宽卡片加 n−1 个间距
 *    刚好不超出屏宽的最大整数；
 *  - 夹取：原算列数夹到 [GridColumnRequest.minColumns] .. [GridColumnRequest.maxColumns]，
 *    越界落 [GridColumnState.Clamped] 并带原算列数与方向，等于区间边界不记夹取；
 *  - 实际卡宽：按剩余宽反算 `(屏宽 − (列数−1)×间距) / 列数`，补偿量 = 实际卡宽 − 目标卡宽；
 *  - 拒绝：屏宽非正、目标卡宽非正、间距为负、列数区间非法（下限 ≤ 0 或下限 > 上限）各落
 *    封闭拒绝分支，不抛裸异常、不返回 null、不静默兜底默认列数；
 *  - 幂等确定：同输入两次解析逐字段一致；纯算术，不读全局状态、不保留跨次可变状态，
 *    不依赖集合遍历序与 hash 序。
 *
 * 纯函数：不碰平台 / 网络 / Compose，不取系统时钟。
 */
object GridColumnResolver {

    /**
     * 解析一次列数推算请求 → 结论快照；校验失败落 [GridColumnState.Rejected]，接受路径
     * 分 [GridColumnState.Resolved] / [GridColumnState.Clamped] 两态。
     *
     * @param request 列数推算输入快照
     * @return 三族 sealed 结论之一；非法输入不带默认列数兜底
     */
    fun resolve(request: GridColumnRequest): GridColumnState {
        validate(request)?.let { return it }

        val rawColumns = rawColumnCount(request)
        val finalColumns = rawColumns.coerceIn(request.minColumns, request.maxColumns)
        val actualCardWidth = actualCardWidth(request.screenWidth, finalColumns, request.spacing)
        val cardWidthDelta = actualCardWidth - request.targetCardWidth

        return if (finalColumns == rawColumns) {
            GridColumnState.Resolved(
                columns = finalColumns,
                actualCardWidth = actualCardWidth,
                cardWidthDelta = cardWidthDelta,
                request = request,
            )
        } else {
            val direction = if (finalColumns < rawColumns) {
                ClampDirection.CLAMPED_TO_MAX
            } else {
                ClampDirection.CLAMPED_TO_MIN
            }
            GridColumnState.Clamped(
                rawColumns = rawColumns,
                finalColumns = finalColumns,
                direction = direction,
                actualCardWidth = actualCardWidth,
                cardWidthDelta = cardWidthDelta,
                request = request,
            )
        }
    }

    /**
     * 事件归约入口：把一串解析事件依次喂给 [resolve]；空序列返回 null 上游初始态口径由
     * 宿主决定，本件只做纯映射，不持有状态。
     *
     * @param events 事件序列；顺序固定按入参排列，不依赖 hash 序
     * @return 最后一条事件对应的结论；空序列返回 null
     */
    fun resolveAll(events: List<GridColumnEvent>): GridColumnState? {
        var current: GridColumnState? = null
        for (event in events) {
            current = when (event) {
                is GridColumnEvent.Resolve -> resolve(event.request)
            }
        }
        return current
    }

    /**
     * 输入校验：按「屏宽 → 目标卡宽 → 间距 → 列数区间」固定顺序闸；合法返回 null。
     * 校验顺序写死以保证拒绝原因确定可复现，不随调用面漂移。
     */
    private fun validate(request: GridColumnRequest): GridColumnState.Rejected? = when {
        request.screenWidth <= 0.0 -> reject(
            reason = GridColumnRejectReason.SCREEN_WIDTH_NOT_POSITIVE,
            detail = "屏宽 ${request.screenWidth} ≤ 0：宽度测量值非法，不按零宽推算列数。",
            request = request,
        )
        request.targetCardWidth <= 0.0 -> reject(
            reason = GridColumnRejectReason.TARGET_CARD_WIDTH_NOT_POSITIVE,
            detail = "目标卡宽 ${request.targetCardWidth} ≤ 0：卡片规格无法成立。",
            request = request,
        )
        request.spacing < 0.0 -> reject(
            reason = GridColumnRejectReason.NEGATIVE_SPACING,
            detail = "间距 ${request.spacing} 为负：卡片间距不可为负。",
            request = request,
        )
        request.minColumns <= 0 || request.minColumns > request.maxColumns -> reject(
            reason = GridColumnRejectReason.INVALID_COLUMN_RANGE,
            detail = "列数区间 [${request.minColumns}, ${request.maxColumns}] 非法：" +
                "下限须 ≥ 1 且 ≤ 上限。",
            request = request,
        )
        else -> null
    }

    /** 原算列数：向下取整；输入已过非正闸，分子分母非负。 */
    private fun rawColumnCount(request: GridColumnRequest): Int {
        val numerator = request.screenWidth + request.spacing
        val denominator = request.targetCardWidth + request.spacing
        return floor(numerator / denominator).toInt()
    }

    /** 反算实际卡宽：总宽扣掉 (列数−1) 个间距后均分到各列；列数 ≥ 1，不存在零除。 */
    private fun actualCardWidth(screenWidth: Double, columns: Int, spacing: Double): Double {
        val reservedGaps = (columns - 1) * spacing
        return (screenWidth - reservedGaps) / columns
    }

    /** 组装拒绝结论；明细与输入原样保留，便于追溯是哪一处入参触发非法分支。 */
    private fun reject(
        reason: GridColumnRejectReason,
        detail: String,
        request: GridColumnRequest,
    ): GridColumnState.Rejected = GridColumnState.Rejected(
        reason = reason,
        detail = detail,
        request = request,
    )
}
