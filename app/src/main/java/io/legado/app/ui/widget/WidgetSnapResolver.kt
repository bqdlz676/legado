package io.legado.app.ui.widget

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 部件吸附落位解析器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（沿 [WidgetSnapState] 状态件分工边界）：
 *  - 吸附：归一化中心点按到槽心距离裁决最近槽位，列 / 行各取所在格与相邻格中距槽心更近者，
 *    等距保留低索引格；裁决确定、不依赖调用次序与 hash 序；
 *  - 重排：源件抽出后插入目标槽位，被拖件落位索引等于目标槽位；源在前目标在后，中间邻件
 *    朝前端平移一位，源在后目标在前，中间邻件朝后端平移一位；
 *  - 拒绝：槽位数为零、列数非正、拖拽点为负、目的槽位越界、同槽位重复落位、重排索引倒挂
 *    各落封闭拒绝分支，不抛裸异常、不返回 `null`、不静默兜底默认槽位；
 *  - 幂等确定：同输入两次解析逐字段一致；纯算术，不读全局状态、不保留跨次可变状态。
 *
 * 纯函数：不碰平台 / 网络 / Compose，不取系统时钟。
 */
object WidgetSnapResolver {

    /**
     * 解析一次吸附落位请求 → 结论快照；校验失败落 [WidgetSnapState.Rejected]，接受路径为
     * [WidgetSnapState.Landed]。
     *
     * @param request 吸附落位输入快照
     * @return 两族 sealed 结论之一；非法输入不带默认槽位兜底
     */
    fun resolve(request: WidgetSnapRequest): WidgetSnapState {
        validate(request)?.let { return it }

        val rows = ceil(request.itemCount.toDouble() / request.columns).toInt()
        val snapColumn = nearestAxisIndex(request.centerX, request.columns)
        val snapRow = nearestAxisIndex(request.centerY, rows)
        val targetSlot = snapRow * request.columns + snapColumn

        if (snapColumn < 0 || snapColumn >= request.columns ||
            snapRow < 0 || snapRow >= rows ||
            targetSlot < 0 || targetSlot >= request.itemCount
        ) {
            return reject(
                reason = WidgetSnapRejectReason.TARGET_SLOT_OUT_OF_BOUNDS,
                detail = "目的槽位 $targetSlot 越界：合法列 [0, ${request.columns - 1}]、" +
                    "合法行 [0, ${rows - 1}]、合法槽位 [0, ${request.itemCount - 1}]；" +
                    "裁决行列为 ($snapRow, $snapColumn)。",
                request = request,
            )
        }

        if (targetSlot == request.sourceIndex) {
            return reject(
                reason = WidgetSnapRejectReason.SAME_SLOT_DROP,
                detail = "目的槽位 $targetSlot 与源槽位 ${request.sourceIndex} 相同：" +
                    "同槽位重复落位不产生重排。",
                request = request,
            )
        }

        val landIndex = targetSlot
        if (landIndex < 0 || landIndex >= request.itemCount) {
            return reject(
                reason = WidgetSnapRejectReason.REORDER_INDEX_INVERTED,
                detail = "重排落位索引 $landIndex 倒挂：合法槽位区间 " +
                    "[0, ${request.itemCount - 1}]。",
                request = request,
            )
        }

        val shiftDirection = when {
            request.sourceIndex < targetSlot -> WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_FRONT
            else -> WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_BACK
        }
        val shiftedRange = when {
            request.sourceIndex < targetSlot -> (request.sourceIndex + 1)..targetSlot
            else -> targetSlot..(request.sourceIndex - 1)
        }
        val firmSnap = isFirmSnap(request, snapRow, snapColumn, rows)

        return WidgetSnapState.Landed(
            sourceIndex = request.sourceIndex,
            targetSlot = targetSlot,
            targetRow = snapRow,
            targetColumn = snapColumn,
            landIndex = landIndex,
            shiftDirection = shiftDirection,
            shiftedRange = shiftedRange,
            firmSnap = firmSnap,
            request = request,
        )
    }

    /**
     * 事件归约入口：把一串解析事件依次喂给 [resolve]；空序列返回 `null`，上游初始态口径由
     * 宿主决定，本件只做纯映射，不持有状态。
     *
     * @param events 事件序列；顺序固定按入参排列，不依赖 hash 序
     * @return 最后一条事件对应的结论；空序列返回 `null`
     */
    fun resolveAll(events: List<WidgetSnapEvent>): WidgetSnapState? {
        var current: WidgetSnapState? = null
        for (event in events) {
            current = when (event) {
                is WidgetSnapEvent.Snap -> resolve(event.request)
            }
        }
        return current
    }

    /**
     * 输入校验：按「槽位数 → 列数 → 拖拽点 → 源索引」固定顺序闸；合法返回 `null`。
     * 校验顺序写死以保证拒绝原因确定可复现，不随调用面漂移。
     */
    private fun validate(request: WidgetSnapRequest): WidgetSnapState.Rejected? = when {
        request.itemCount <= 0 -> reject(
            reason = WidgetSnapRejectReason.SLOT_COUNT_ZERO,
            detail = "槽位数 ${request.itemCount} ≤ 0：网格没有可落位槽位，不按空网格推算吸附。",
            request = request,
        )
        request.columns <= 0 -> reject(
            reason = WidgetSnapRejectReason.COLUMNS_NOT_POSITIVE,
            detail = "列数 ${request.columns} ≤ 0：行列网格无法闭合，交调用方修正布局口径。",
            request = request,
        )
        request.centerX < 0.0 || request.centerY < 0.0 -> reject(
            reason = WidgetSnapRejectReason.DRAG_POINT_NEGATIVE,
            detail = "拖拽点 (${request.centerX}, ${request.centerY}) 为负：坐标在网格起点之外。",
            request = request,
        )
        request.sourceIndex < 0 || request.sourceIndex >= request.itemCount -> reject(
            reason = WidgetSnapRejectReason.REORDER_INDEX_INVERTED,
            detail = "源索引 ${request.sourceIndex} 倒挂：合法槽位区间 " +
                "[0, ${request.itemCount - 1}]，重排序关系无法闭合。",
            request = request,
        )
        else -> null
    }

    /**
     * 一维最近槽位裁决：取中心点所在单元格，与相邻下一格比较到槽心距离，更近者胜出；
     * 等距保留所在格（低索引），裁决确定可复现。
     */
    private fun nearestAxisIndex(point: Double, span: Int): Int {
        val containing = floor(point * span).toInt()
        val currentCenter = (containing + 0.5) / span
        val nextCenter = (containing + 1.5) / span
        return if (abs(point - nextCenter) < abs(point - currentCenter)) {
            containing + 1
        } else {
            containing
        }
    }

    /**
     * 稳固吸附判定：中心点到目标槽位单元格中心的横纵距离，均不超过容差带比例的单元格跨度。
     * 容差带比例集中在 [WidgetSnapThresholds.DEFAULT_SNAP_BAND_FRACTION]，规则代码内不散落。
     */
    private fun isFirmSnap(
        request: WidgetSnapRequest,
        row: Int,
        column: Int,
        rows: Int,
    ): Boolean {
        val band = WidgetSnapThresholds.DEFAULT_SNAP_BAND_FRACTION
        val centerColumnX = (column + 0.5) / request.columns
        val centerRowY = (row + 0.5) / rows
        val dx = abs(request.centerX - centerColumnX)
        val dy = abs(request.centerY - centerRowY)
        return dx <= band / request.columns && dy <= band / rows
    }

    /** 组装拒绝结论；明细与输入原样保留，便于追溯是哪一处入参触发非法分支。 */
    private fun reject(
        reason: WidgetSnapRejectReason,
        detail: String,
        request: WidgetSnapRequest,
    ): WidgetSnapState.Rejected = WidgetSnapState.Rejected(
        reason = reason,
        detail = detail,
        request = request,
    )
}
