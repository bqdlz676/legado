package io.legado.app.core.shelfdensity.density

/**
 * 书架密度 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；色带绘制、留白渲染归接线层另单。
 */

/** 密度档位：正常排布 / 过密降级色带 / 稀疏补留白；三态互斥。 */
enum class DensityTier {
    /** 密度落在稀疏阈值与过密阈值之间，逐本书脊正常排布。 */
    NORMAL,

    /** 密度 ≥ 过密阈值：逐本书脊让位为连续色带，避免书脊挤成墨团。 */
    CROWDED,

    /** 密度 < 稀疏阈值：书脊偏少，剩余条宽补留白，避免单侧贴边。 */
    SPARSE,
}

/**
 * 过密降级色带（不可变）。
 * @param segmentCount 被合并进色带的书脊数量；供接线层按段切分色带明暗。
 * @param totalWidthPx 被合并书脊占宽合计（像素）；色带总宽以此为准。
 * @param reason 降级原因留痕；固定口径，便于接线层与日志核对。
 */
data class DensityBand(
    val segmentCount: Int,
    val totalWidthPx: Int,
    val reason: String,
)

/**
 * 单条书架排布结果（不可变）。
 * @param stripWidthPx 本条条宽（像素）；已通过有效条宽闸。
 * @param spineCount 参与排布的合法书脊数；非法窄脊不计入。
 * @param occupiedWidthPx 合法书脊占宽合计（像素）。
 * @param spinesPerUnit 每单位宽度书脊数；按 [DensityConstants.UNIT_WIDTH_PX] 折算。
 * @param tier 密度档位；NORMAL / CROWDED / SPARSE 三态互斥。
 * @param band 过密色带；仅 CROWDED 档非空，其余档为 `null`。
 * @param reservedGapPx 待补留白（像素）；条宽减占宽，负值钳 0；稀疏档按此值留白。
 */
data class DensityRow(
    val stripWidthPx: Int,
    val spineCount: Int,
    val occupiedWidthPx: Int,
    val spinesPerUnit: Float,
    val tier: DensityTier,
    val band: DensityBand?,
    val reservedGapPx: Int,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class DensityResult {

    /** 已算成：单条排布结果齐备。 */
    data class Computed(
        val row: DensityRow,
    ) : DensityResult()

    /** 数据不足 / 规格非法：条宽未就绪等；上层须先补数据，不得猜默认密度兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : DensityResult()
}

/**
 * 批量密度输入：一条书架条及其书脊清单。
 * @param spines 本条书脊；次序即排布次序。
 * @param stripWidthPx 本条条宽（像素）。
 */
data class DensityStrip(
    val spines: List<DensitySpine>,
    val stripWidthPx: Int,
)

/**
 * 批量密度报告（不可变）。
 * @param rows 逐条形排布结果，次序与输入一致；非法条不进 `rows`。
 * @param droppedCount 全批量被剔除的非法书脊数（宽度 ≤0），留痕供观测打点。
 */
data class DensityReport(
    val rows: List<DensityRow>,
    val droppedCount: Int,
)
