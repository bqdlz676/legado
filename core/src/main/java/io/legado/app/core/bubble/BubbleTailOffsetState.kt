package io.legado.app.core.bubble

// ---- 阈值锚点（只锚既有件行号；无锚点条目在此写兜底理由，集中在 [BubbleTailOffsetBudget]） ----

/**
 * 气泡尾尖（尖角）水平偏移与对齐夹取的阈值集中处；计算器与测试只引用本对象，不在分支内散落魔法数。
 *
 * 〔回源〕尖角宽与左右最小边距口径取自接线层既有件，core 侧不引其类型，只在 KDoc 锚定行号：
 *  - 尖角宽 12dp：`app/src/main/java/io/legado/app/ui/book/read/ink/InkTokens.kt:138`
 *    `BUBBLE_ARROW_WIDTH: Dp = 12.dp`；
 *  - 左右最小边距 12dp：`app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:99`
 *    `val marginPx = with(density) { 12.dp.toPx() }`。
 * 〔兜底〕规格切片-02 只给「箭头对准原字水平中心」与「上方 8dp 气口」（:21），未给尖角宽与
 * 边距数值；本对象两项默认值沿用上述接线层口径，B 段接线若规格补气泡几何条目，只改本对象一处。
 */
object BubbleTailOffsetBudget {

    /**
     * 尖角宽默认值（dp）。锚点：`InkTokens.kt:138` `BUBBLE_ARROW_WIDTH = 12.dp`。
     * 计算器以请求入参为准，本值仅作接线层缺省口径与测试基准。
     */
    const val DEFAULT_ARROW_WIDTH_DP: Float = 12f

    /**
     * 气泡左右离可视区边的最小边距默认值（dp）。锚点：`InkBubble.kt:99`
     * `marginPx = 12.dp.toPx()`。计算器以请求入参为准，本值仅作缺省口径与测试基准。
     */
    const val DEFAULT_MIN_MARGIN_DP: Float = 12f

    /** 浮点比较容差（dp）：恰好压边不算溢出，避免临界值被误判夹取或越界；与同域排版件同口径。 */
    const val FIT_EPSILON: Float = 1e-6f
}

/**
 * 尾尖水平偏移计算输入（纯数值 dp 口径，可视区本地坐标；x 向右，原点在可视区左上）。
 *
 * @property anchorCenterX 锚点（原字）水平中心 x；必须落在 [0, viewportWidth] 内，否则走拒绝分支。
 * @property bubbleWidth 气泡宽度（dp）；必须 > 0，否则走拒绝分支。
 * @property arrowWidth 尖角宽（dp）；必须 > 0 且 ≤ [bubbleWidth]，否则走拒绝分支。
 * @property minMargin 气泡左右离可视区边的最小边距（dp）；必须 ≥ 0，否则走拒绝分支。
 * @property viewportWidth 可视区宽度（dp）；必须 > 0，否则走拒绝分支。
 */
data class BubbleTailOffsetRequest(
    val anchorCenterX: Float,
    val bubbleWidth: Float,
    val arrowWidth: Float,
    val minMargin: Float,
    val viewportWidth: Float,
)

/** 拒绝原因码：输入几何非法或左右避让后仍越界；不补默认偏移、不静默降级。 */
enum class BubbleTailOffsetRejectReason {

    /** 气泡宽度非正（≤ 0）：没有可摆放尾尖的气泡宽度基准。 */
    BUBBLE_WIDTH_NON_POSITIVE,

    /** 尖角宽非正（≤ 0）：没有尖角内缩半宽基准。 */
    ARROW_WIDTH_NON_POSITIVE,

    /** 尖角宽超过气泡宽：尖角内边线区间为空，尾尖无处可落。 */
    ARROW_WIDTH_EXCEEDS_BUBBLE,

    /** 可视区宽度非正（≤ 0）：没有可夹取的水平区间。 */
    VIEWPORT_WIDTH_NON_POSITIVE,

    /** 最小边距为负（< 0）：边距下限不能落在负 dp 区间。 */
    MIN_MARGIN_NEGATIVE,

    /** 锚点水平中心越出可视区：锚点在 [0, viewportWidth] 之外，尾尖无法对回屏内原字。 */
    ANCHOR_OUTSIDE_VIEWPORT,

    /**
     * 左右避让（翻转到另一侧）后气泡仍越界：`bubbleWidth + 2 * minMargin > viewportWidth`，
     * 气泡在任一水平位置都压边，内核不强行贴边硬放。
     */
    UNFITTABLE_AFTER_MARGIN_FIT,
}

/** 尾尖在气泡内的对齐侧别：居中对准 / 钉左内边线 / 钉右内边线。 */
enum class BubbleTailSide {

    /** 尾尖落在锚点正下方（气泡内尖角内缩区间中段），无需水平镜像。 */
    CENTER,

    /** 尾尖被钉到左侧尖角内边线（锚点相对气泡偏左，再偏会穿出气泡左边）。 */
    PINNED_LEFT,

    /** 尾尖被钉到右侧尖角内边线（锚点相对气泡偏右，再偏会穿出气泡右边）。 */
    PINNED_RIGHT,
}

/**
 * 尾尖偏移计算的封闭状态集：两态互斥，覆盖「已算出尾尖偏移 / 输入非法或不可排布」全部出口。
 *
 * 上层 `when(state)` 须穷尽两分支；拒绝态携带原因码与实测取值，不允许读成默认偏移兜底。
 */
sealed class BubbleTailOffsetState {

    /**
     * 已计算：气泡水平位置与尾尖偏移落定，携带夹取标记、夹取量与对齐侧别。
     *
     * @property bubbleLeft 气泡左边界 x（视口本地坐标，已按最小边距夹取）。
     * @property bubbleRight 气泡右边界 x（= [bubbleLeft] + 气泡宽）。
     * @property tailLocalX 尾尖水平中心相对气泡左边界的本地偏移；落在尖角内缩区间内。
     * @property tailCenterX 尾尖水平中心视口坐标（= [bubbleLeft] + [tailLocalX]）。
     * @property tailSide 对齐侧别：居中 / 钉左 / 钉右。
     * @property mirrored 尾尖是否需水平镜像：钉侧别时绘制端按侧别镜像三角尖；居中为 false。
     * @property clamped 气泡是否被可视区边距夹住：理想居中位置越界，被左右边距压回。
     * @property clampDelta 夹取量（带符号 dp）：气泡左边界相对理想居中位置的位移；0 表示未夹取。
     * @property anchorCenterX 锚点水平中心（输入口径，原样带回）。
     * @property bubbleWidth 气泡宽（输入口径，原样带回）。
     * @property arrowWidth 尖角宽（输入口径，原样带回）。
     * @property minMargin 最小边距（输入口径，原样带回）。
     * @property viewportWidth 可视区宽（输入口径，原样带回）。
     */
    data class Computed(
        val bubbleLeft: Float,
        val bubbleRight: Float,
        val tailLocalX: Float,
        val tailCenterX: Float,
        val tailSide: BubbleTailSide,
        val mirrored: Boolean,
        val clamped: Boolean,
        val clampDelta: Float,
        val anchorCenterX: Float,
        val bubbleWidth: Float,
        val arrowWidth: Float,
        val minMargin: Float,
        val viewportWidth: Float,
    ) : BubbleTailOffsetState()

    /**
     * 拒绝：输入几何非法或左右避让后仍越界；携带拒绝原因与原因码，不补默认气泡位置或尾尖偏移。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: BubbleTailOffsetRejectReason,
    ) : BubbleTailOffsetState()
}

/**
 * 尾尖偏移状态机事件序列：按判定顺序记录观测与落定节点，供接线层追溯「为什么出这个态」；
 * 事件只留痕，不参与几何计算。
 */
sealed class BubbleTailOffsetEvent {

    /** 收到一次尾尖偏移计算请求。 */
    data class RequestReceived(val request: BubbleTailOffsetRequest) : BubbleTailOffsetEvent()

    /** 已按锚点水平中心算出气泡理想居中左边界，尚未判视口边距夹取。 */
    data class IdealCentered(val idealLeft: Float) : BubbleTailOffsetEvent()

    /** 气泡理想位置越界，已按左右最小边距夹回；记录夹取前左边界、夹取后左边界与夹取量。 */
    data class BubbleClamped(
        val beforeLeft: Float,
        val afterLeft: Float,
        val clampDelta: Float,
    ) : BubbleTailOffsetEvent()

    /** 尾尖本地偏移落在尖角内缩区间中段，居中对准锚点，未钉侧别。 */
    data class TailCentered(val localX: Float) : BubbleTailOffsetEvent()

    /** 尾尖本地偏移越出左内边线，已钉到左侧尖角内边线。 */
    data class TailPinnedLeft(val localX: Float) : BubbleTailOffsetEvent()

    /** 尾尖本地偏移越出右内边线，已钉到右侧尖角内边线。 */
    data class TailPinnedRight(val localX: Float) : BubbleTailOffsetEvent()

    /** 计算结论落定，携带最终状态。 */
    data class OffsetRecorded(val state: BubbleTailOffsetState) : BubbleTailOffsetEvent()
}

/**
 * 计算结果打包：最终状态 + 按序记录的事件序列；只取状态用 `fit`，需追溯判定路径用 `fitWithEvents`。
 *
 * @property state 最终状态（已计算 / 拒绝二选一）。
 * @property events 按判定顺序排列的事件清单；同一输入重复计算，清单逐项相等。
 */
data class BubbleTailOffsetOutcome(
    val state: BubbleTailOffsetState,
    val events: List<BubbleTailOffsetEvent>,
)
