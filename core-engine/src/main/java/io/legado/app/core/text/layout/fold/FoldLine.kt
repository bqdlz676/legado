package io.legado.app.core.text.layout.fold

/**
 * 翻页折线：抓取点、书脊与页尺寸推导当前折边位置。
 *
 * 〔几何口径〕页矩形取 x∈[0, pageW]、y∈[0, pageH]，y 轴向下；书脊为竖边 x=spineX
 * （0 表示左书脊）。折起宽自书脊起算 = grabX − spineX；[foldX] 是折边在页内的绝对
 * 横坐标，由抓取点与书脊共同推导后钳回页内；原始折起宽越界即标 [clamped]。
 *
 * 〔无效口径〕页宽或页高 ≤0、非有限值时判 [invalid]：此时几何量不可信，上层不得拿
 * 折叠面积 / 镜像去渲染；本层不猜默认尺寸，折边回退书脊位置。
 */
data class FoldLine(
    val grabX: Double,
    val grabY: Double,
    val spineX: Double,
    val pageW: Double,
    val pageH: Double,
) {

    /** 页尺寸非法：宽或高 ≤0 或非有限值。 */
    val invalid: Boolean =
        !pageW.isFinite() || !pageH.isFinite() || pageW <= 0.0 || pageH <= 0.0

    /** 原始折起宽（自书脊向右为正）；未钳制前的抓取意图。 */
    private val rawReach: Double = grabX - spineX

    /** 折边绝对横坐标；无效尺寸时回退书脊，不产生越界几何。 */
    val foldX: Double = when {
        invalid -> spineX
        else -> {
            val upper = (pageW - spineX).coerceAtLeast(0.0)
            spineX + rawReach.coerceIn(0.0, upper)
        }
    }

    /** 原始折起宽被页宽钳过：向左穿书脊，或向右穿出页沿。 */
    val clamped: Boolean = !invalid && (rawReach < 0.0 || rawReach > pageW - spineX)

    /** 折边是否落在书脊右侧（向页内翻开）。 */
    val opensRight: Boolean = foldX > spineX
}
