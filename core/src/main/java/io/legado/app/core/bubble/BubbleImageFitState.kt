package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；规格无条目在此写兜底理由，集中在 [BubbleImageFitBudget]） ----

/**
 * 气泡内图片占位尺寸计算的阈值集中处；计算器与测试只引用本对象，不在分支内散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md` 全篇只给气泡正文篇幅口径（:6
 * 「气泡内 2~3 行解释」）与识别优先级条文（:18「同优先级取更长词」），未给气泡内图片的
 * 尺寸上限、最小 / 最大占位高度与极端宽高比阈值；其余规格切片亦无气泡图片几何条目。本件三项
 * 阈值均为兜底，取值理由见各常量 KDoc；B 段接线若规格补图片几何口径，只改本对象一处。
 */
object BubbleImageFitBudget {

    /**
     * 原始图片单边像素上限：原始宽或高超过本值即落 [BubbleImageFitRejectReason.SIZE_EXCEEDS_LIMIT]
     * 拒绝，不在内核压缩放行超大图。
     *
     * 兜底理由：规格未给气泡图片尺寸档；参照移动端缩略占位常见长边档 4096px。同仓解码超长边
     * 守卫 `core/src/main/java/io/legado/app/core/port/LayoutThemePortContracts.kt:444`
     * `MAX_SIDE_PX = 100_000` 属解码防炸口径，与占位预算不是一回事，本件不挪用其数值。
     */
    const val MAX_SIDE_PX: Int = 4096

    /**
     * 极端宽高比阈值：结果占位宽 / 高 严格大于本值记横宽长条，高 / 宽严格大于本值记竖长
     * 长条；恰等于本值不算极端（临界不夹取）。
     *
     * 兜底理由：规格未给长条判定线；按任务书示例「16:1 以上」取 16.0。同仓封面格形瘦长先例
     * `core/src/main/java/io/legado/app/core/cover/CoverPlaceholderPlanner.kt:95`
     * `EXTREME_ASPECT = 10.0` 属书封格形分类，气泡长条按 16:1 另立口径，不并入。
     */
    const val EXTREME_RATIO: Float = 16.0f

    /** 浮点比较容差：浮点累计误差约 1e-6，留此容差避免「恰好压到边界线」被误判溢出；与同域排版件同口径。 */
    const val FIT_EPSILON: Float = 1e-6f
}

/**
 * 图片占位尺寸计算输入：原始宽高像素、容器可用宽、最大高度、最小高度，全部为非负整数像素口径。
 *
 * @property originalWidth 图片原始宽度（像素）；必须 > 0，否则走拒绝分支。
 * @property originalHeight 图片原始高度（像素）；必须 > 0，否则走拒绝分支。
 * @property containerWidth 容器可用宽（像素）；必须 > 0，占位宽不超过此值。
 * @property maxHeight 占位最大高度（像素）；必须 > 0，换算高度超此值按此值反算宽度。
 * @property minHeight 占位最小高度（像素）；必须 ≥ 0 且 ≤ [maxHeight]，换算高度低于此值按此值反算宽度。
 */
data class BubbleImageFitRequest(
    val originalWidth: Int,
    val originalHeight: Int,
    val containerWidth: Int,
    val maxHeight: Int,
    val minHeight: Int,
)

/** 拒绝原因码：输入几何非法或尺寸超上限，不补默认尺寸、不静默降级。 */
enum class BubbleImageFitRejectReason {

    /** 原始宽度非正（≤ 0）：没有可等比换算的宽度基准。 */
    ORIGIN_WIDTH_NON_POSITIVE,

    /** 原始高度非正（≤ 0）：没有可等比换算的高度基准。 */
    ORIGIN_HEIGHT_NON_POSITIVE,

    /** 容器可用宽非正（≤ 0）：无法把图片收进气泡宽度预算。 */
    CONTAINER_WIDTH_NON_POSITIVE,

    /** 最大高度非正（≤ 0）：占位高度上限不存在。 */
    MAX_HEIGHT_NON_POSITIVE,

    /** 最小高度为负（< 0）：高度下限不能落在负像素区间。 */
    MIN_HEIGHT_NON_POSITIVE,

    /** 最小高度大于最大高度：高度区间为空，没有合法占位高度。 */
    MIN_HEIGHT_EXCEEDS_MAX,

    /** 原始宽或高超 [BubbleImageFitBudget.MAX_SIDE_PX]：尺寸超上限，交上层降采样后再算。 */
    SIZE_EXCEEDS_LIMIT,
}

/** 占位夹取方向：标记占位尺寸被哪条边界夹住，或结果落入哪一类极端长条；未夹取为 [NONE]。 */
enum class BubbleImageClampDirection {

    /** 未被任何边界夹住，也不属极端长条；占位宽高按等比换算直接落位。 */
    NONE,

    /** 宽向夹取：占位宽被容器可用宽上限压住（原图比容器宽更宽，等比缩到容器宽）。 */
    BY_WIDTH,

    /** 高向夹取：占位高被最大高度压下，或被最小高度向上托底。 */
    BY_HEIGHT,

    /** 横宽长条：结果宽 / 高严格大于 [BubbleImageFitBudget.EXTREME_RATIO]，方向标宽。 */
    EXTREME_WIDE,

    /** 竖长长条：结果高 / 宽严格大于 [BubbleImageFitBudget.EXTREME_RATIO]，方向标高。 */
    EXTREME_TALL,
}

/**
 * 图片占位尺寸计算的封闭状态集：两态互斥，覆盖「已计算出占位宽高 / 输入非法拒绝」全部出口。
 *
 * 上层 `when(state)` 须穷尽两分支；拒绝态携带原因码与实测取值，不允许读成默认空占位。
 */
sealed class BubbleImageFitState {

    /**
     * 已计算：占位宽高落定，携带是否被夹取与夹取方向；宽高为四舍五入到整数像素后的最终值。
     *
     * @property placeholderWidth 占位宽度（整数像素，四舍五入 half-up）。
     * @property placeholderHeight 占位高度（整数像素，四舍五入 half-up）。
     * @property clamped 是否被夹取：宽 / 高触边界线，或结果落入极端长条，恒显式留痕，禁静默缩图。
     * @property direction 夹取方向；未夹取时为 [BubbleImageClampDirection.NONE]。
     * @property originalWidth 原始宽度（输入口径，原样带回）。
     * @property originalHeight 原始高度（输入口径，原样带回）。
     */
    data class Computed(
        val placeholderWidth: Int,
        val placeholderHeight: Int,
        val clamped: Boolean,
        val direction: BubbleImageClampDirection,
        val originalWidth: Int,
        val originalHeight: Int,
    ) : BubbleImageFitState()

    /**
     * 拒绝：输入几何非法或尺寸超上限，携带拒绝原因；不补默认图片尺寸、不补默认边界。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: BubbleImageFitRejectReason,
    ) : BubbleImageFitState()
}

/**
 * 占位计算状态机事件序列：按判定顺序记录观测与落定节点，供接线层追溯「为什么出这个态」；
 * 事件只留痕，不参与几何计算。
 */
sealed class BubbleImageFitEvent {

    /** 收到一次图片占位尺寸计算请求。 */
    data class RequestReceived(val request: BubbleImageFitRequest) : BubbleImageFitEvent()

    /** 已按容器宽等比换算出占位宽高，尚未判定触最大 / 最小高度边界。 */
    data class ProportionalFit(val width: Float, val height: Float) : BubbleImageFitEvent()

    /** 换算高度超最大高度，已按最大高度反算宽度；记录压限前高度与压限后宽高。 */
    data class HeightCappedToMax(
        val beforeHeight: Float,
        val width: Float,
        val height: Float,
    ) : BubbleImageFitEvent()

    /** 换算高度低于最小高度，已按最小高度反算宽度；记录托底前高度与托底后宽高。 */
    data class HeightRaisedToMin(
        val beforeHeight: Float,
        val width: Float,
        val height: Float,
    ) : BubbleImageFitEvent()

    /** 高度调整后宽度再次超出容器可用宽，已压回容器宽；记录压限前宽度与压限后宽高。 */
    data class WidthCappedToContainer(
        val beforeWidth: Float,
        val width: Float,
        val height: Float,
    ) : BubbleImageFitEvent()

    /** 结果占位宽高比落入极端长条，已标记方向；非极端长条不发本事件。 */
    data class ExtremeRatioMarked(val direction: BubbleImageClampDirection) : BubbleImageFitEvent()

    /** 计算结论落定，携带最终状态。 */
    data class FitRecorded(val state: BubbleImageFitState) : BubbleImageFitEvent()
}

/**
 * 计算结果打包：最终状态 + 按序记录的事件序列；只取状态用 `fit`，需追溯判定路径用 `fitWithEvents`。
 *
 * @property state 最终状态（已计算 / 拒绝二选一）。
 * @property events 按判定顺序排列的事件清单；同一输入重复计算，清单逐项相等。
 */
data class BubbleImageFitOutcome(
    val state: BubbleImageFitState,
    val events: List<BubbleImageFitEvent>,
)
