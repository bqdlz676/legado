package io.legado.app.core.render

/**
 * 行内图片占位与基线对齐状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一张骑进行盒的图片：按目标宽度等比换算占位高度、高度超出
 * 行高上限倍率时等比压缩、再按基线 / 居中 / 顶对齐三档给出图片顶偏移」的决策模型与
 * 状态 / 事件序列；不解码位图、不读字形度量、不做折行分页、不绘像素。图版块跨页断开、
 * 图注归属与编号延续归 `core/compute/PlateTextFlowArbiter.kt`，整页插图归一归
 * `core/compute/HorizontalPaginationBudget.kt`，本件只管行盒内这一张小图的占位与落位。
 *
 * 〔单位口径〕宽、高、行高、顶偏移同一抽象单位（格或 px 由接线层口径统一），本件不做
 * px / dp / sp 换算；决策数据不可变，与输入逐字段对齐，不静默丢尺寸。无法合法落位走
 * 封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕行高上限倍率、浮点容差全部收在 [InlineImageThresholds]，分支内不散落
 * 魔法数；取值依据见各常量 KDoc。
 */
object InlineImageThresholds {

    /**
     * 行高上限倍率：图片按目标宽换算后的高度，超过 行高 × 本倍率 即等比压缩到上限内。
     *
     * 兜底理由：规格切片未给行内图尺寸档（`docs/落文-规格切片/切片-09-阅读页竖排.md:7`
     * 只给「行距 = 字号 × 1.8」，未给图片占行倍数）；参照同域先例
     * `PlateTextFlowArbiter.INLINE_BAND_MAX_CELLS` 两行字身内骑进行内带的口径，
     * 取两倍行高为压缩上沿，超出即压、不静默放行超高大图。
     */
    const val MAX_HEIGHT_MULTIPLIER: Float = 2.0f

    /** 浮点比较容差：浮点累计误差约 1e-6，留此容差避免「恰好顶到上限」被误判溢出；与同域排版件同口径。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f
}

/**
 * 行内图片输入模型：原始宽高与目标宽度。
 *
 * @property originalWidth 图片原始宽度（与 [originalHeight] 同单位）；必须 > 0，否则走拒绝分支。
 * @property originalHeight 图片原始高度；必须 > 0，否则走拒绝分支。
 * @property targetWidth 排版目标宽度：图片先按此宽等比换算占位高度；必须 > 0。
 */
data class InlineImageModel(
    val originalWidth: Float,
    val originalHeight: Float,
    val targetWidth: Float,
)

/** 行盒内竖向对齐档位：决定图片顶偏移的落点基准。 */
enum class InlineAlign {
    /** 基线对齐：图片底边贴正文基线落点；本件不读字形下行度量，基线落点按行盒底兜底，真实 descent 由接线层度量端口回填。 */
    BASELINE,

    /** 居中对齐：图片在行盒内竖向居中。 */
    CENTER,

    /** 顶对齐：图片顶边贴行盒顶，顶偏移为 0。 */
    TOP,
}

/** 拒绝原因码：输入几何非法，不补默认尺寸、不补默认对齐。 */
enum class RejectReason {
    /** 原始宽度非正（≤ 0）：没有可等比换算的宽度基准。 */
    ORIGIN_WIDTH_NON_POSITIVE,

    /** 原始高度非正（≤ 0）：没有可等比换算的高度基准。 */
    ORIGIN_HEIGHT_NON_POSITIVE,

    /** 目标宽度非正（≤ 0）：无法把图片收进行盒宽度预算。 */
    TARGET_WIDTH_NON_POSITIVE,

    /** 行高非法（≤ 0）：行盒高度不存在，对齐与压缩上限都无从落位。 */
    LINE_HEIGHT_INVALID,
}

/**
 * 行内图片落位的封闭状态集：三态互斥，覆盖「直接落位 / 超限压缩后落位 / 拒绝」全部出口。
 */
sealed class InlineImageState {

    /**
     * 已定位：图片高度未超行高上限倍率，按给定对齐档落位。
     *
     * @property lineHeight 行盒行高（输入口径，原样带回）。
     * @property imageWidth 落位宽度（等于目标宽度，未压缩）。
     * @property imageHeight 落位高度（按目标宽等比换算所得，未压缩）。
     * @property topOffset 图片顶边相对行盒顶的偏移（y 向下）；图片高于行盒时可为负，表示向上溢出。
     * @property align 实际采用的对齐档。
     */
    data class Located(
        val lineHeight: Float,
        val imageWidth: Float,
        val imageHeight: Float,
        val topOffset: Float,
        val align: InlineAlign,
    ) : InlineImageState()

    /**
     * 已按行高缩放：换算后高度超出上限倍率，等比压缩到上限内；携带原尺寸与被压后的尺寸，压缩不静默。
     *
     * @property originalWidth 压缩前原始宽度（输入口径，原样带回）。
     * @property originalHeight 压缩前原始高度。
     * @property compressedWidth 压缩后宽度（保持原始宽高比）。
     * @property compressedHeight 压缩后高度（落在 行高 × [InlineImageThresholds.MAX_HEIGHT_MULTIPLIER] 上限内）。
     * @property lineHeight 行盒行高（输入口径，原样带回）。
     * @property topOffset 压缩后图片顶边相对行盒顶的偏移；图片高于行盒时可为负。
     * @property align 实际采用的对齐档。
     */
    data class ScaledDown(
        val originalWidth: Float,
        val originalHeight: Float,
        val compressedWidth: Float,
        val compressedHeight: Float,
        val lineHeight: Float,
        val topOffset: Float,
        val align: InlineAlign,
    ) : InlineImageState()

    /**
     * 拒绝：输入几何非法，携带拒绝原因；不补默认图片尺寸、不补默认对齐档。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: RejectReason,
    ) : InlineImageState()
}

/**
 * 状态机事件序列：按落位顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。
 */
sealed class InlineImageEvent {

    /** 收到一张行内图片的落位请求。 */
    data class ImageReceived(
        val model: InlineImageModel,
        val lineHeight: Float,
        val align: InlineAlign,
    ) : InlineImageEvent()

    /** 已按目标宽度等比换算出占位宽高，尚未判定是否超上限。 */
    data class ProportionalHeightComputed(val width: Float, val height: Float) : InlineImageEvent()

    /** 高度超上限倍率，已等比压缩；记录压缩前高度与压缩后宽高，便于排障核对压缩幅度。 */
    data class HeightCapped(
        val originalHeight: Float,
        val compressedWidth: Float,
        val compressedHeight: Float,
    ) : InlineImageEvent()

    /** 落位结论落定，携带最终状态。 */
    data class PlacementRecorded(val state: InlineImageState) : InlineImageEvent()
}
