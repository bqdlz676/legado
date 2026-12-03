package io.legado.app.ui.sheet

/**
 * 落文 · Sheet 表头吸顶判定与偏移换算 —— 纯 JVM 状态面（无平台 / 视图依赖，可直接跑单测）。
 *
 * 〔职责边界〕本件只回答两件事：滚动帧过来时表头落在「吸顶 / 未吸顶 / 拒绝」哪一态，
 * 以及对应表头与内容的偏移换算值。面板升降开合归 `core/host/SheetHostContract.kt` 与其
 * Reducer，列宽分配归 `core/render/TableColumnWidthAllocator.kt`，分页表头重复归
 * `core/render/TablePageState.kt`；本件不碰面板开合、不碰列宽、不碰分页。
 *
 * 〔吸顶语义〕
 * - 滚动量越过表头底部（scrollOffset ≥ 表头高度）→ 吸顶，表头固定在视口顶部；
 * - 已吸顶后进入滞回带：只有滚动量回落到 [StickyHeaderTokens.RELEASE_BACK_FRACTION]
 *   比例的表头高度以下，或同帧快速上甩超过速度阈值，才解除吸顶回弹；
 * - 未吸顶时表头随内容上滑，偏移量随滚动量线性给出。
 */

/** 吸顶相位：未吸顶 / 已吸顶。拒绝帧不改写本相位（保留上一合法相位）。 */
enum class StickyHeaderPhase {

    /** 表头仍在内容流里，随滚动上滑；尚未固定到视口顶部。 */
    UNSTUCK,

    /** 表头已固定在视口顶部，内容从表头下方继续滚。 */
    STUCK,
}

/**
 * 拒绝原因码：六类非法帧 / 几何各走封闭分支，不补默认偏移、不补默认高度、不静默降级。
 */
enum class StickyHeaderRejectReason {

    /** 表头高度非正（≤ 0）：无可吸附的几何实体，属几何非法。 */
    HEADER_HEIGHT_NOT_POSITIVE,

    /** 滚动量为负（< 0）：内容被拉回起点以上，属非法帧。 */
    SCROLL_OFFSET_NEGATIVE,

    /** 滚动量超过内容总高：滚出内容尾部，属非法帧。 */
    SCROLL_OFFSET_EXCEEDS_CONTENT,

    /** 回弹 / 速度阈值越界：滞回比例不在 (0,1)，或速度阈值为负。 */
    RELEASE_THRESHOLD_OUT_OF_RANGE,

    /** 同帧重复判定：帧标识与上一合法帧相同，属重复帧，不二次迁移。 */
    DUPLICATE_FRAME,

    /** 内容为空：内容总高 ≤ 0，无表头可挂，拒绝出偏移。 */
    EMPTY_CONTENT_WHEN_STUCK,
}

/**
 * 判定输入的一帧滚动量（不可变）。
 *
 * @property frameToken 帧标识：同一渲染帧内重复判定靠它去重；必须逐帧递增，重复即
 *   [StickyHeaderRejectReason.DUPLICATE_FRAME]。
 * @property scrollOffsetPx 当前已滚动量（px，≥ 0；正值向下累积）。
 * @property velocityPxPerSec 本帧垂直速度（px/s，正值向下；向上快甩为负）。
 */
data class StickyFrame(
    val frameToken: Long,
    val scrollOffsetPx: Float,
    val velocityPxPerSec: Float,
)

/**
 * 静态几何与阈值（不可变）。
 *
 * @property headerHeightPx 表头高度（px）；必须 > 0，非正走
 *   [StickyHeaderRejectReason.HEADER_HEIGHT_NOT_POSITIVE]。
 * @property contentHeightPx 内容总高（px）；≤ 0 走 [StickyHeaderRejectReason.EMPTY_CONTENT_WHEN_STUCK]。
 * @property releaseBackFraction 解除吸顶的滞回阈值占表头高度比例，必须在 (0,1)；越界走
 *   [StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE]。
 * @property flickVelocityPxPerSec 快速上甩解除速度阈值（px/s，正值向下）；必须 ≥ 0，越界走同上。
 */
data class StickyHeaderGeometry(
    val headerHeightPx: Float,
    val contentHeightPx: Float,
    val releaseBackFraction: Float,
    val flickVelocityPxPerSec: Float,
)

/**
 * 判定结果（封闭集合）：吸顶 / 未吸顶 / 拒绝三态，偏移量随态一并给出。
 */
sealed interface StickyHeaderDecision {

    /**
     * 已吸顶：表头固定在视口顶部。
     *
     * @property pinnedHeaderOffsetPx 表头顶相对视口顶偏移；吸顶态恒为 0。
     * @property contentOffsetPx 内容原始顶相对视口顶偏移（滚动超过表头后为负，表头下方继续滚）。
     */
    data class Stuck(
        val pinnedHeaderOffsetPx: Float,
        val contentOffsetPx: Float,
    ) : StickyHeaderDecision

    /**
     * 未吸顶：表头仍随内容上滑。
     *
     * @property slidingHeaderOffsetPx 表头顶相对视口顶偏移（≤ 0；越接近 0 表头越接近入位）。
     */
    data class Unstuck(
        val slidingHeaderOffsetPx: Float,
    ) : StickyHeaderDecision

    /**
     * 拒绝：输入非法，不改相位、不给降级偏移。
     *
     * @property reason 拒绝原因码。
     * @property retainedPhase 拒绝前保留的上一合法相位；调用方不得据此二次迁移。
     */
    data class Rejected(
        val reason: StickyHeaderRejectReason,
        val retainedPhase: StickyHeaderPhase,
    ) : StickyHeaderDecision
}

/**
 * 判定常数：阈值 / 比例锚既有件行号，不另造魔法数。
 */
object StickyHeaderTokens {

    /**
     * 解除吸顶的滞回阈值占表头高度比例 0.15f。
     * 锚 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * （`DISMISS_THRESHOLD = 0.15f`，低段阈值口径：低于 fraction 即回弹）；本件镜像其比例口径，
     * 只作表头回落滞回带，不改面板关闭语义。
     */
    const val RELEASE_BACK_FRACTION: Float = 0.15f

    /**
     * 快速上甩解除速度阈值 600f（px/s，正值向下）。
     * 锚 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:98`
     * （`DISMISS_VELOCITY_PX_PER_SEC = 600f`）；本件镜像其速度阈值口径，向上快甩取负向后比较。
     */
    const val FLICK_VELOCITY_PX_PER_SEC: Float = 600f

    /**
     * 浮点比较容差 1e-6f。
     * 锚 `core/src/main/java/io/legado/app/core/render/TablePageState.kt:46`
     * （`HEIGHT_EPSILON = 1e-6f`，行高累计误差同口径）；本表头几何比较沿用同一容差。
     */
    const val GEOMETRY_EPSILON: Float = 1e-6f
}
