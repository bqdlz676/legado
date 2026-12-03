package io.legado.app.core.ink

import kotlin.math.hypot

/**
 * 最小间距丢点纯函数裁决器（core 侧纯 JVM，零视觉依赖）。
 *
 * 〔干什么〕对一笔采样点列做批量事后抽稀：以「与上一保留点的欧氏距离 ≥ [InkSampleDropConfig]
 * 最小间距」为唯一丢点判据，首点无条件保留、末点强制保留，间距不足的内部点丢弃并计数。
 * 本件不判方向、不做平滑、不派生笔宽、不读时钟；着色与路径绘制接线另单。
 *
 * 〔校验顺序〕间距非正闸 → 点数闸 → 坐标有限 / 区间闸 → 相邻重合闸 → 轨迹里程闸 →
 * 内部点贪心保留 → 末点强制并入。任一闸未过即落对应 sealed 分支，非法原值随结论回显，
 * 不静默夹取、不裸抛、不留空白态。
 *
 * 〔确定性口径〕纯函数：同一入参逐次复现同一结论；数学只引 `kotlin.math`，不引外部几何库；
 * 不持有可变成员、不读系统时钟。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */
object InkSampleDropFilter {

    /**
     * 对一笔采样点列做最小间距丢点判据。
     *
     * @param points 待判采样点列；顺序即上报顺序，本件保序输出。
     * @param config 间距与坐标上界阈值；非法间距落 [InkSampleDropResult.SpacingInvalid]。
     * @return 七分支之一；合法路径返回 [InkSampleDropResult.Kept]。
     */
    fun filter(
        points: List<InkDropSample>,
        config: InkSampleDropConfig = InkSampleDropConfig.Default,
    ): InkSampleDropResult {
        // 间距闸：非有限或 ≤ 0 直接拒，不进入几何计算；不静默夹取为默认档。
        if (!config.minSpacing.isFinite() || config.minSpacing <= 0f) {
            return InkSampleDropResult.SpacingInvalid(config.minSpacing)
        }
        // 点数闸：两点才能构成间距判据；空列 / 单点落点数不足拒绝态。
        if (points.size < 2) {
            return InkSampleDropResult.TooFewPoints(points.size)
        }
        // 坐标闸：NaN / ±Inf 一律拒；合法区间 [0, maxCoordinate] 闭区间，越界回显首处下标。
        points.forEachIndexed { index, point ->
            val coordValid = point.x.isFinite() && point.y.isFinite() &&
                point.x >= 0f && point.y >= 0f &&
                point.x <= config.maxCoordinate && point.y <= config.maxCoordinate
            if (!coordValid) {
                return InkSampleDropResult.CoordinateOutOfRange(index, point, config.maxCoordinate)
            }
        }
        // 相邻重合闸：相邻两点距离为 0 即连续重复点，拒收并回显重复点下标。
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            if (hypot(current.x - previous.x, current.y - previous.y) == 0f) {
                return InkSampleDropResult.DuplicatePoint(index, current)
            }
        }
        // 轨迹里程闸：阈值大于整条轨迹长度时，任何内部点都达不到间距档，落退化轨迹态。
        val trajectoryLength = travelLength(points)
        if (config.minSpacing > trajectoryLength) {
            return InkSampleDropResult.SpacingExceedsTrajectory(
                spacing = config.minSpacing,
                trajectoryLength = trajectoryLength,
                endpoints = listOf(points.first(), points.last()),
            )
        }

        // 贪心抽稀：首点保护无条件入列；内部点与上一保留点比间距，达标保留、不足丢弃计数。
        val retained = ArrayList<InkDropSample>(points.size)
        retained.add(points.first())
        var dropped = 0
        for (index in 1 until points.size - 1) {
            val current = points[index]
            val lastRetained = retained.last()
            val gap = hypot(current.x - lastRetained.x, current.y - lastRetained.y)
            if (gap >= config.minSpacing) {
                retained.add(current)
            } else {
                dropped++
            }
        }
        // 末点保护：强制并入收口；与末保留点坐标重合时不重复入列（相邻重合已由重复闸拒收）。
        val lastInput = points.last()
        if (retained.last() != lastInput) {
            retained.add(lastInput)
        }
        // 防御性兜底：正常路径首末必留，保留列不足两点即落全点丢弃态，不返回空占位。
        if (retained.size < 2) {
            return InkSampleDropResult.AllDropped(points.size)
        }
        return InkSampleDropResult.Kept(
            retained = retained,
            retainedCount = retained.size,
            droppedCount = dropped,
        )
    }

    /**
     * 轨迹里程：相邻段欧氏长度之和（坐标单位）。
     *
     * 〔为什么存在〕「间距阈值大于整条轨迹长度」的退化判定需要一个可复现的全长口径；取折线
     * 累计里程而非首末直线距离，平直段与折返段口径一致，避免阈值判定随走线形状漂移。
     */
    private fun travelLength(points: List<InkDropSample>): Float {
        var total = 0f
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            total += hypot(current.x - previous.x, current.y - previous.y)
        }
        return total
    }
}
