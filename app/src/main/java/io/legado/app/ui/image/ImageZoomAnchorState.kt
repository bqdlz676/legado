package io.legado.app.ui.image

/**
 * WB284 · 图片查看器双击缩放锚点几何状态机模型（纯 Kotlin，不接 Compose / Canvas / View，不引平台类型）。
 *
 * 为什么存在：图片双击缩放在「适配基准 → 锚点放大 → 贴边夹取 → 双击回落 → 拒绝」之间有确定出口。
 * 若用一个可变倍率加可空平移量，锚点换算误差、边界夹取方向与拒绝原因会藏进可空字段；本件把每条
 * 出口钉成 sealed 分支，当前帧（倍率 / 平移 / 内容尺寸 / 视口尺寸）随状态携带，消费方按态穷尽分支，
 * 禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义视口模型、状态、事件与集中阈值；锚点反算、边界夹取、回落归零规则见
 * [ImageZoomAnchorResolver]。本件只算双击锚点几何换算：不碰双指捏合边界（core/ink 的
 * `ZoomBoundFitter`）、不碰关系图视口缩放平移（ui/association 的 `ZoomPanPolicy`）、
 * 不碰二维码静区边长（ui/qrcode 的 `QrQuietZoneFitter`）。
 *
 * 坐标口径：屏幕坐标系，原点左上；`offsetX`/`offsetY` 为内容左上角在视口上的偏移，放大后偏移
 * 通常为负。帧不可变，Resolver 每次迁移返回新帧，不改旧帧。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/**
 * 矩形尺寸：内容（未变换）宽高 [width]/[height] 或视口可视宽高；退化尺寸在入口被拒。
 *
 * @property width 宽，必须为正有限。
 * @property height 高，必须为正有限。
 */
data class ImageZoomAnchorSize(
    val width: Double,
    val height: Double,
) {
    /** 宽高必须为正且有限；零、负、NaN、±Infinity 一律判非法，不进状态机。 */
    fun isValid(): Boolean =
        width.isFinite() && height.isFinite() && width > 0.0 && height > 0.0
}

/**
 * 一帧视口快照：当前 [scale] 与平移 [offsetX]/[offsetY]，以及本轮内容与视口尺寸。
 *
 * 快照不可变；策略每次迁移返回新帧，不改旧帧。
 */
data class ImageZoomAnchorFrame(
    val scale: Double,
    val offsetX: Double,
    val offsetY: Double,
    val content: ImageZoomAnchorSize,
    val viewport: ImageZoomAnchorSize,
) {
    /** 内容在当前缩放下的可视宽。 */
    val visibleWidth: Double get() = content.width * scale

    /** 内容在当前缩放下的可视高。 */
    val visibleHeight: Double get() = content.height * scale
}

// ─────────────────────────── 原因码与方向码 ───────────────────────────

/** 视口拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class ImageZoomAnchorRejectReason {
    /** 内容宽高为零 / 负 / 非有限，无图可放。 */
    CONTENT_SIZE_INVALID,

    /** 视口宽高为零 / 负 / 非有限，无可视区可放。 */
    VIEWPORT_SIZE_INVALID,

    /** 当前倍率为零、负值或非有限，锚点反算无分母，未静默改写为 1.0。 */
    SCALE_NON_POSITIVE,

    /** 点击点越出视口矩形（含边界容差），锚点下没有内容点，未按最近点强行落位。 */
    ANCHOR_OUT_OF_BOUNDS,
}

/** 平移越界方向：夹取后内容贴住的视口边，多向同时贴边时携带集合，不静默吞掉任一方向。 */
enum class ImageZoomAnchorEdge {
    /** 内容左边贴视口左边（偏移到上界 0），继续向左拖动被挡住。 */
    LEFT,

    /** 内容右边贴视口右边（偏移到下界），继续向右拖动被挡住。 */
    RIGHT,

    /** 内容上边贴视口上边（偏移到上界 0），继续向上拖动被挡住。 */
    TOP,

    /** 内容下边贴视口下边（偏移到下界），继续向下拖动被挡住。 */
    BOTTOM,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 双击缩放集中阈值：魔法数只在此处出现一次，改口径只改本对象，函数体与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的档位按兜底理由取值。
 */
object ImageZoomAnchorLimits {

    /**
     * 基准倍率：图片适配基准 1.0。锚既有件
     * `app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:32` 的 `fitCenterUpscale`
     * 适配倍率 `coerceAtLeast(1f)`，基准下限同为 1.0。
     */
    const val BASE_SCALE: Double = 1.0

    /**
     * 双击放大步长倍率：目标倍率 = 当前倍率 × 本系数。兜底：规格切片未给图片双击放大档位
     * （检索 `docs/落文-规格切片/` 无图片双击倍率条目）；既有件均无双击放大档——
     * `PhotoView.kt` 无 `onDoubleTap`；`PdfZoom.kt:37` 的 `[1f, 5f]` 是捏合区间而非双击档。
     * 取 2.0：基准 1.0 双击到 2.0，与关系图吸附档 1.0 / 2.0 的参考刻度对齐。
     */
    const val DOUBLE_TAP_ZOOM_FACTOR: Double = 2.0

    /**
     * 倍率上限：锚既有件 `app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:49`
     * `val MAX_SCALE = 2.5f`；目标倍率超出此值夹取到本值并记夹取标记，不静默改写。
     */
    const val MAX_SCALE: Double = 2.5

    /**
     * 贴边 / 边界判定容差：夹后偏移与边界之差小于此值即视为贴边，规避浮点抖动误判方向。
     * 兜底取 1e-6，对齐既有视口件 `ZoomPanLimits.BOUND_EPS`
     * （`app/src/main/java/io/legado/app/ui/association/ZoomPanState.kt:94`）。
     */
    const val BOUND_EPS: Double = 1e-6
}

// ─────────────────────────── 五态 ───────────────────────────

/** 双击缩放状态机五态（调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。 */
sealed interface ImageZoomAnchorState {

    /**
     * 已适配（内容大于视口）：按短边等比收进视口，居中摆放；适配倍率通常 ≤ 1.0。
     *
     * @property frame 适配后的视口帧。
     */
    data class Fitted(val frame: ImageZoomAnchorFrame) : ImageZoomAnchorState

    /**
     * 内容小于视口：宽高均未超出视口，按基准倍率 1.0 居中，不产生放大平移。
     *
     * @property frame 居中后的视口帧。
     */
    data class FitsSmall(val frame: ImageZoomAnchorFrame) : ImageZoomAnchorState

    /**
     * 锚点放大：以双击点为不动点换算后的新帧，已做可视区平移夹取；[clampedScale] 标记目标倍率
     * 是否被上限夹取；[edges] 显式标贴边方向集合。
     *
     * @property frame 放大并夹取后的视口帧。
     * @property clampedScale 目标倍率曾超 [ImageZoomAnchorLimits.MAX_SCALE] 并被夹取时为 true。
     * @property edges 贴边方向集合；可视宽高不超视口时水平 / 垂直方向不标边。
     */
    data class ZoomedAtAnchor(
        val frame: ImageZoomAnchorFrame,
        val clampedScale: Boolean,
        val edges: Set<ImageZoomAnchorEdge>,
    ) : ImageZoomAnchorState

    /**
     * 双击回落：从放大态退回基准适配帧；[resetTranslation] 为 true 表示回落倍率为基准 1.0，
     * 平移已归零（offsetX / offsetY 均为 0）。
     *
     * @property frame 回落之后的视口帧。
     * @property resetTranslation 回落倍率为 1.0 且平移归零时为 true。
     */
    data class FallbackToFit(
        val frame: ImageZoomAnchorFrame,
        val resetTranslation: Boolean,
    ) : ImageZoomAnchorState

    /**
     * 拒绝：入口非法（尺寸非法 / 倍率非正 / 锚点越界），按口径不改写输入、不出降级帧。
     *
     * @property reason 拒绝原因码。
     * @property detail 可展示的拒绝说明，带上非法尺寸、倍率或锚点数值。
     */
    data class Rejected(
        val reason: ImageZoomAnchorRejectReason,
        val detail: String,
    ) : ImageZoomAnchorState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 状态机事件：布局适配一帧基准；双击点一次触发锚点放大或回落裁决。 */
sealed interface ImageZoomAnchorEvent {

    /**
     * 布局适配：提交内容与视口尺寸，落 [ImageZoomAnchorState.Fitted] / [ImageZoomAnchorState.FitsSmall]
     * 基准帧；尺寸非法走拒绝分支。
     *
     * @property content 内容未变换尺寸。
     * @property viewport 视口可视尺寸。
     */
    data class LayoutFit(
        val content: ImageZoomAnchorSize,
        val viewport: ImageZoomAnchorSize,
    ) : ImageZoomAnchorEvent

    /**
     * 双击点：在当前帧上以屏幕坐标 ([tapX], [tapY]) 为锚做一次双击裁决——未放大则锚点放大，
     * 已放大则退回基准；锚点越界走拒绝分支。
     *
     * @property tapX 点击点屏幕 x 坐标。
     * @property tapY 点击点屏幕 y 坐标。
     */
    data class DoubleTap(
        val tapX: Double,
        val tapY: Double,
    ) : ImageZoomAnchorEvent
}
