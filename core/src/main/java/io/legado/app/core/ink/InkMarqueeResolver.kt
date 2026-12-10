package io.legado.app.core.ink

/**
 * 画板「框选命中」纯函数裁决器（core 侧纯 JVM：只做选框与包围盒的几何比较，不引 Android / ui 类型，
 * 不抛检查异常，所有边界进 [InkMarqueeState] sealed 分支）。
 *
 * 〔口径〕[resolve] 对一批笔迹逐笔裁决：先按包围盒做几何关系判定，再按 [InkMarqueeStrategy] 收口；
 * 命中键列表按笔画键字典序稳定排列（`sortedBy` 稳定，不依赖 hash 序），同一入参逐次复现同一结果，
 * 裁决器不持有可变成员、不读系统时钟。所有几何边界按闭区间处理——包围盒边 / 中心点正好落在选框边上
 * 视为命中。
 *
 * 〔校验顺序〕笔画集空闸 → 笔画数上限闸 → 选框坐标有限性 / 区间闸 → 选框退化闸 → 逐笔点数为零闸 →
 * 逐笔坐标有限性 / 区间闸 → 包围盒粗筛 → 策略判定。非法输入原值随拒绝态回显，不静默夹取、不裸抛、
 * 不留空白态；无命中是合法命中态（空列表、计数 0），不降级成拒绝。
 */
object InkMarqueeResolver {

    /**
     * 批量裁决入口：按选框与策略判定一批笔迹，回封闭结论。
     *
     * @param strokes 待选笔迹列表；准入失败时整批落对应拒绝态，不逐条回结论。
     * @param rect 选框矩形；退化 / 越界落对应拒绝态。
     * @param strategy 命中策略；切换策略后整批按新策略重算。
     * @param config 坐标 / 批次 / 退化阈值配置；默认 [InkMarqueeConfig.Default]。
     * @return [InkMarqueeState.Hit]（命中键列表 + 计数 + 策略）或 [InkMarqueeState.Rejected]（原因码 + 定位说明）。
     */
    fun resolve(
        strokes: List<InkMarqueeStroke>,
        rect: InkMarqueeRect,
        strategy: InkMarqueeStrategy,
        config: InkMarqueeConfig = InkMarqueeConfig.Default,
    ): InkMarqueeState {
        if (strokes.isEmpty()) {
            return InkMarqueeState.Rejected(
                reason = InkMarqueeRejectReason.EMPTY_STROKES,
                detail = "待选笔迹序列为空，无可判定对象，不静默返回空命中列表",
            )
        }
        if (strokes.size > config.maxStrokes) {
            return InkMarqueeState.Rejected(
                reason = InkMarqueeRejectReason.TOO_MANY_STROKES,
                detail = "笔画数 ${strokes.size} 超批次上限 ${config.maxStrokes}，整批拒绝，不裁掉靠后条目",
            )
        }
        val rectInvalid = !isCoordValid(rect.left, config) || !isCoordValid(rect.top, config) ||
            !isCoordValid(rect.right, config) || !isCoordValid(rect.bottom, config)
        if (rectInvalid) {
            return InkMarqueeState.Rejected(
                reason = InkMarqueeRejectReason.COORD_OUT_OF_RANGE,
                detail = "选框坐标非法：left=${rect.left}, top=${rect.top}, right=${rect.right}, " +
                    "bottom=${rect.bottom}，合法区间 [0, ${config.maxCoordinate}]",
            )
        }
        val width = rect.right - rect.left
        val height = rect.bottom - rect.top
        if (width <= config.degenerateMinExtent || height <= config.degenerateMinExtent) {
            return InkMarqueeState.Rejected(
                reason = InkMarqueeRejectReason.DEGENERATE_BOX,
                detail = "选框退化：宽=$width, 高=$height，不超过退化阈值 ${config.degenerateMinExtent}，无面积",
            )
        }
        strokes.forEach { stroke ->
            if (stroke.pointCount == 0) {
                return InkMarqueeState.Rejected(
                    reason = InkMarqueeRejectReason.ZERO_POINTS,
                    detail = "笔迹 ${stroke.id} 采样点序列为空，无可派生包围盒",
                )
            }
            stroke.points.forEachIndexed { index, point ->
                if (!isCoordValid(point.x, config) || !isCoordValid(point.y, config)) {
                    return InkMarqueeState.Rejected(
                        reason = InkMarqueeRejectReason.COORD_OUT_OF_RANGE,
                        detail = "笔迹 ${stroke.id} 第 $index 点坐标非法：x=${point.x}, y=${point.y}，" +
                            "合法区间 [0, ${config.maxCoordinate}]",
                    )
                }
            }
        }
        val hitIds = strokes.mapNotNull { stroke ->
            val bbox = stroke.boundingBox
            if (matches(bbox, rect, strategy)) stroke.id else null
        }.sortedBy { it }
        return InkMarqueeState.Hit(
            hitStrokeIds = hitIds,
            hitStrokeCount = hitIds.size,
            strategy = strategy,
        )
    }

    // ---- 准入与判定 ----

    /** 坐标有限且落在 [0, maxCoordinate] 闭区间内；NaN 与 ±Inf 一律不合法。 */
    private fun isCoordValid(value: Float, config: InkMarqueeConfig): Boolean =
        value.isFinite() && value >= 0f && value <= config.maxCoordinate

    /** 按策略判定包围盒是否命中选框；三档边界均按闭区间处理。 */
    private fun matches(
        bbox: InkMarqueeBBox,
        rect: InkMarqueeRect,
        strategy: InkMarqueeStrategy,
    ): Boolean = when (strategy) {
        InkMarqueeStrategy.FULLY_CONTAINED ->
            bbox.minX >= rect.left && bbox.maxX <= rect.right &&
                bbox.minY >= rect.top && bbox.maxY <= rect.bottom

        InkMarqueeStrategy.PARTIAL_INTERSECT ->
            bbox.minX <= rect.right && bbox.maxX >= rect.left &&
                bbox.minY <= rect.bottom && bbox.maxY >= rect.top

        InkMarqueeStrategy.CENTER_INSIDE ->
            bbox.centerX >= rect.left && bbox.centerX <= rect.right &&
                bbox.centerY >= rect.top && bbox.centerY <= rect.bottom
    }
}
