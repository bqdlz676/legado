package io.legado.app.core.emptystate.skeleton.shape

/**
 * 字号档：行高与行距（块间距）都按档取定，不随字号浮点抖动；新增一档只需在此补一行常量。
 */
enum class BoneTextTier(val lineHeight: Int, val rowGap: Int) {

    /** 小字档：密集列表行内骨架，行距最紧。 */
    Small(12, 8),

    /** 中字档：默认正文骨架行距。 */
    Medium(16, 10),

    /** 大字档：标题页 / 详情页骨架。 */
    Large(20, 12),
}

/**
 * 一块骨架的落位几何。
 *
 * @param kind 块身份，取 [BoneKind] 四型之一。
 * @param row 所在行序，0 起始；同栏内自上而下递增。
 * @param x 块左缘横坐标，抽象像素。
 * @param y 块上缘纵坐标，抽象像素。
 * @param width 块宽；非法负值由布局层钳到 [BoneLayout.MIN_BLOCK_WIDTH]。
 * @param height 块高，取所属字号档行高。
 */
data class BoneBlock(
    val kind: BoneKind,
    val row: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 骨架栏布局：由可用宽高与行数排出骨架块，间距、行高按字号档取定。
 *
 * 为什么宽度走固定比例序列而不引随机：同屏重排若用随机宽，滚屏或复绘时骨架忽宽忽窄，
 * 观感跳动；序列可复现，同一份输入两次排出的块宽完全一致。块数不足补行、超出裁尾整块由
 * [BoneFit] 对账，本类只负责给定行数的几何落位，不碰时间 / 随机 / IO。
 */
object BoneLayout {

    /** 单块允许的最小宽，比例算出来过窄时钳到此值，避免画出细线残块。 */
    const val MIN_BLOCK_WIDTH: Int = 24

    /** 标题条占可用宽的比例，短于正文首行。 */
    const val TITLE_RATIO: Float = 0.55f

    /** 正文行宽度固定比例序列，按行序循环取用；改序列即改整套骨架节奏，单测同步回源。 */
    val BODY_RATIOS: List<Float> = listOf(0.96f, 0.88f, 0.74f, 0.84f, 0.62f, 0.78f)

    /**
     * 排出 [rows] 个竖排骨架块：首行可作标题条，其余为正文行。
     *
     * @param availableWidth 栏可用宽；≤0 按最小宽兜底，不抛异常。
     * @param availableHeight 栏可用高；本类不据此裁块，容量对账见 [BoneFit]。
     * @param rows 期望行数；≤0 返回空表。
     * @param tier 字号档，决定行高与行间距。
     * @param withTitle 首行是否画标题条；false 时全行按正文行排。
     */
    fun plan(
        availableWidth: Int,
        availableHeight: Int,
        rows: Int,
        tier: BoneTextTier = BoneTextTier.Medium,
        withTitle: Boolean = true,
    ): List<BoneBlock> {
        if (rows <= 0) return emptyList()
        val width = availableWidth.coerceAtLeast(MIN_BLOCK_WIDTH)
        val slot = tier.lineHeight + tier.rowGap
        val titleCount = if (withTitle) 1 else 0

        return List(rows) { row ->
            val isTitle = withTitle && row == 0
            val ratio = if (isTitle) TITLE_RATIO else {
                val bodyIndex = if (withTitle) row - 1 else row
                BODY_RATIOS[bodyIndex % BODY_RATIOS.size]
            }
            val blockWidth = (width * ratio).toInt().coerceIn(MIN_BLOCK_WIDTH, width)
            BoneBlock(
                kind = if (isTitle) BoneKind.TitleBar else BoneKind.BodyLine,
                row = row,
                x = 0,
                y = row * slot,
                width = blockWidth,
                height = tier.lineHeight,
            )
        }
    }
}
