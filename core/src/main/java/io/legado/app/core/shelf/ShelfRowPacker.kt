package io.legado.app.core.shelf

import kotlin.math.ceil

/**
 * 书架网格架位排布器（WB223，纯函数，归功能侧 core）。
 *
 * 〔职责〕把一批书架条目按「每行 [columns] 列、每页 [rowsPerPage] 行」装进页 / 行容器：
 * 算总页数、切出当前页逐行半开区间、给本页余位与末页余位；非法几何落封闭拒绝态，空集落空态。
 *
 * 〔为什么归 core〕排布规则是零 Android、零协程、零 IO 依赖的纯 JVM 规则，可在纯 JVM 下单测；
 * 视觉侧只取本件产出的区间与余位去摆卡片，不得自行切页或拆行。条目排序、分组、选择归同包
 * [ShelfOrderPolicy] / [ShelfGroupPolicy] / [ShelfBatchMachine]；列数按屏宽自适应推算归
 * `app/ui/main/GridColumnResolver`，本件只消费调用方给定的列数与行数。
 *
 * 〔纯函数约束〕不就地改动入参；同输入两次排布逐字段一致（幂等）；不读时钟、不读随机源、
 * 不起线程、不读写存储；不抛运行时异常，非法输入一律落 [ShelfRowPackState.Rejected]。
 *
 * 〔判定顺序，固定不变〕
 * 1. 总数闸：[totalCount] < 0 → [ShelfRowPackState.Rejected] 原因
 *    [ShelfRowPackRejectReason.TOTAL_COUNT_NEGATIVE]，不按 0 兜底成空集；
 * 2. 列数闸：[columns] 不在 [ShelfRowPackThresholds.COLUMNS_MIN, COLUMNS_MAX] 闭区间 →
 *    [ShelfRowPackRejectReason.COLUMNS_OUT_OF_RANGE]，越界拒绝而非静默夹到边界值；
 * 3. 行数闸：[rowsPerPage] 不在 [ShelfRowPackThresholds.ROWS_PER_PAGE_MIN, ROWS_PER_PAGE_MAX]
 *    闭区间 → [ShelfRowPackRejectReason.ROWS_PER_PAGE_OUT_OF_RANGE]；
 * 4. 空集闸：总数为 0 → [ShelfRowPackState.Empty]，无页无行；
 * 5. 夹取：请求页 < 0 夹首页、≥ 总页数夹末页，落 [ShelfRowPackState.Packed] 并显式标注方向；
 * 6. 拆行：按页容量定位本页首尾，逐行切半开区间，末行 / 尾行余位显式给出。
 */
object ShelfRowPacker {

    /**
     * 排布入口：由条目总数、列数、每页行数与请求页索引推出架位状态。
     *
     * @param totalCount 全量条目总数；< 0 拒绝，= 0 落空态。
     * @param columns 每行列数；合法区间见 [ShelfRowPackThresholds.COLUMNS_MIN] ..
     *   [ShelfRowPackThresholds.COLUMNS_MAX]。
     * @param rowsPerPage 每页行数；合法区间见 [ShelfRowPackThresholds.ROWS_PER_PAGE_MIN] ..
     *   [ShelfRowPackThresholds.ROWS_PER_PAGE_MAX]。
     * @param pageIndex 请求页索引；越界夹取，不硬失败（取舍见
     *   [ShelfRowPackClampDirection] KDoc）。
     * @return 封闭状态 [ShelfRowPackState]；非法输入不返回 null、不抛异常。
     */
    fun pack(
        totalCount: Int,
        columns: Int,
        rowsPerPage: Int,
        pageIndex: Int,
    ): ShelfRowPackState {
        if (totalCount < 0) {
            return ShelfRowPackState.Rejected(
                reason = ShelfRowPackRejectReason.TOTAL_COUNT_NEGATIVE,
                detail = "条目总数 $totalCount 为负：总数不可为负，交调用方修正数据源。",
                totalCount = totalCount,
                columns = columns,
                rowsPerPage = rowsPerPage,
                requestedPage = pageIndex,
            )
        }
        if (columns < ShelfRowPackThresholds.COLUMNS_MIN ||
            columns > ShelfRowPackThresholds.COLUMNS_MAX
        ) {
            return ShelfRowPackState.Rejected(
                reason = ShelfRowPackRejectReason.COLUMNS_OUT_OF_RANGE,
                detail = "每行列数 $columns 不在闭区间 " +
                    "[${ShelfRowPackThresholds.COLUMNS_MIN}, ${ShelfRowPackThresholds.COLUMNS_MAX}]：" +
                    "列数非法，交调用方修正。",
                totalCount = totalCount,
                columns = columns,
                rowsPerPage = rowsPerPage,
                requestedPage = pageIndex,
            )
        }
        if (rowsPerPage < ShelfRowPackThresholds.ROWS_PER_PAGE_MIN ||
            rowsPerPage > ShelfRowPackThresholds.ROWS_PER_PAGE_MAX
        ) {
            return ShelfRowPackState.Rejected(
                reason = ShelfRowPackRejectReason.ROWS_PER_PAGE_OUT_OF_RANGE,
                detail = "每页行数 $rowsPerPage 不在闭区间 " +
                    "[${ShelfRowPackThresholds.ROWS_PER_PAGE_MIN}, " +
                    "${ShelfRowPackThresholds.ROWS_PER_PAGE_MAX}]：行数非法，交调用方修正。",
                totalCount = totalCount,
                columns = columns,
                rowsPerPage = rowsPerPage,
                requestedPage = pageIndex,
            )
        }
        if (totalCount == 0) {
            return ShelfRowPackState.Empty
        }

        val capacityPerPage = columns * rowsPerPage
        val pageCount = ceil(totalCount.toDouble() / capacityPerPage).toInt()

        val clampDirection = when {
            pageIndex < 0 -> ShelfRowPackClampDirection.TO_FIRST
            pageIndex >= pageCount -> ShelfRowPackClampDirection.TO_LAST
            else -> ShelfRowPackClampDirection.NONE
        }
        val currentPage = pageIndex.coerceIn(0, pageCount - 1)
        val clamped = clampDirection != ShelfRowPackClampDirection.NONE

        val pageStart = currentPage * capacityPerPage
        val pageEnd = minOf(pageStart + capacityPerPage, totalCount)
        val pageFilledCount = pageEnd - pageStart

        val rows = buildList {
            for (rowIndex in 0 until rowsPerPage) {
                val rowStart = pageStart + rowIndex * columns
                val rowEnd = minOf(rowStart + columns, pageEnd)
                val filled = maxOf(0, rowEnd - rowStart)
                val intervalStart = minOf(rowStart, pageEnd)
                add(
                    ShelfRowPackRowInterval(
                        rowIndexInPage = rowIndex,
                        startIndex = intervalStart,
                        endIndex = intervalStart + filled,
                        filledCount = filled,
                        capacity = columns,
                        emptySlots = columns - filled,
                    ),
                )
            }
        }

        val lastPageFilledCount = totalCount - (pageCount - 1) * capacityPerPage
        val lastPageTrailingSlots = capacityPerPage - lastPageFilledCount

        return ShelfRowPackState.Packed(
            totalCount = totalCount,
            columns = columns,
            rowsPerPage = rowsPerPage,
            capacityPerPage = capacityPerPage,
            pageCount = pageCount,
            requestedPage = pageIndex,
            currentPage = currentPage,
            clamped = clamped,
            clampDirection = clampDirection,
            rows = rows,
            pageFilledCount = pageFilledCount,
            pageTrailingSlots = capacityPerPage - pageFilledCount,
            lastPageTrailingSlots = lastPageTrailingSlots,
        )
    }
}
