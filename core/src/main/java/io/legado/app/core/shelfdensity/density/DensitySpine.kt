package io.legado.app.core.shelfdensity.density

/**
 * 密度分析输入快照（不可变纯数据；core 侧不读系统钟，时间由上层注入）。
 *
 * @param id 稳定标识；仅用于结果回传核对，不参与密度计算。
 * @param widthPx 书脊占宽（像素）；≤0 视为非法书脊，批量分析时剔除留痕，不混入占宽合计。
 */
data class DensitySpine(
    val id: String,
    val widthPx: Int,
)
