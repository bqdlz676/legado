package io.legado.app.core.shelfdensity.density

import kotlin.math.max

/**
 * 书架密度门面 · 书脊清单 + 条宽 → 单位宽度书脊数与档位（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出密度数值、档位与降级色带 / 留白余量；色带绘制、留白渲染归接线层另单。
 *
 * 口径顺序：条宽闸 → 非法窄脊剔除 → 占宽合计 → 单位宽度密度折算 → 阈值分档
 * → 过密出色带 / 稀疏算留白。密度恒按固定单位宽度折算；不读系统钟、不引随机源。
 */
object DensityAnalyzer {

    /**
     * 算单条书架密度。
     * @param spines 输入书脊快照；列表本身不被改写（纯函数）。
     * @param stripWidthPx 本条条宽（像素）。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun compute(spines: List<DensitySpine>, stripWidthPx: Int): DensityResult {
        // 条宽闸：条宽未就绪时不做 count/width 除法，避免除零或负宽产生伪密度。
        if (stripWidthPx < DensityConstants.MIN_STRIP_PX) {
            return DensityResult.InsufficientData(
                "条宽 ${stripWidthPx}px 低于下限 ${DensityConstants.MIN_STRIP_PX}px；须上层回传有效布局宽度",
            )
        }

        // 非法窄脊剔除：宽度 ≤0 不参与占宽合计与计数；剔除数量由批量报告留痕。
        val valid = spines.filter { it.widthPx > 0 }
        val spineCount = valid.size
        val occupiedWidthPx = valid.sumOf { it.widthPx }

        // 密度折算：书脊数 / 条宽 × 单位宽度；空条密度为 0，落入稀疏档而非抛空。
        val spinesPerUnit = spineCount.toFloat() / stripWidthPx.toFloat() *
            DensityConstants.UNIT_WIDTH_PX.toFloat()

        // 分档：过密优先于稀疏判定；阈值比较带容差，避免临界浮点抖动误换档。
        val tier = when {
            spinesPerUnit >= DensityConstants.CROWD_PER_UNIT - DensityConstants.DENSITY_EPS -> DensityTier.CROWDED
            spinesPerUnit < DensityConstants.SPARSE_PER_UNIT -> DensityTier.SPARSE
            else -> DensityTier.NORMAL
        }

        // 过密降级：逐本书脊让位为一条色带；段数与总宽取合法脊合计，不保留逐本排布。
        val band = if (tier == DensityTier.CROWDED) {
            DensityBand(
                segmentCount = spineCount,
                totalWidthPx = occupiedWidthPx,
                reason = "过密降级：书脊数 ≥ ${DensityConstants.CROWD_PER_UNIT}/单位宽，逐本书脊让位色带",
            )
        } else {
            null
        }

        // 留白余量：条宽减占宽；占宽超条宽（排版溢出）钳 0，不留负留白。
        val reservedGapPx = max(0, stripWidthPx - occupiedWidthPx)

        return DensityResult.Computed(
            DensityRow(
                stripWidthPx = stripWidthPx,
                spineCount = spineCount,
                occupiedWidthPx = occupiedWidthPx,
                spinesPerUnit = spinesPerUnit,
                tier = tier,
                band = band,
                reservedGapPx = reservedGapPx,
            ),
        )
    }

    /**
     * 批量算密度并出报告；输入列表本身不被改写（纯函数）。
     * @param strips 多条书架；非法条不出现在 `rows`，其书脊不计入剔除留痕。
     * @return 报告：逐行结果 + 非法窄脊总数。
     */
    fun computeAll(strips: List<DensityStrip>): DensityReport {
        val rows = mutableListOf<DensityRow>()
        var droppedCount = 0
        strips.forEach { strip ->
            // 非法窄脊（宽度 ≤0）逐条计数留痕；无论所在条是否合法条，剔除口径一致。
            droppedCount += strip.spines.count { it.widthPx <= 0 }
            when (val result = compute(strip.spines, strip.stripWidthPx)) {
                is DensityResult.Computed -> rows += result.row
                // 非法条（条宽未就绪）整条不进报告；其非法脊仍计入上一行剔除数。
                is DensityResult.InsufficientData -> Unit
            }
        }
        return DensityReport(rows = rows, droppedCount = droppedCount)
    }
}
