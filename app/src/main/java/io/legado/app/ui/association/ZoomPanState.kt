package io.legado.app.ui.association

/**
 * 关系图视口 · 缩放与平移状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图视口在「适配全图 → 已缩放 → 触边界 → 双指缩放中 → 拒绝」之间有五条出口。
 * 若用一个可变缩放值加可空平移量，越界方向与拒绝原因会藏进可空字段；本件把每条出口钉成
 * sealed 分支，当前帧（缩放 / 平移 / 内容尺寸 / 屏幕尺寸）随状态携带，消费方按态穷尽分支，
 * 禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义视口模型、五态、事件与集中阈值；锚定缩放、边界钳制、居中与吸附规则见
 * [ZoomPanPolicy]。WB11 的力导布局（节点坐标迭代）与本件正交：本件只管视图变换层，不碰节点力学。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/** 矩形尺寸：内容（未变换）宽高 [width]/[height] 或屏幕可视宽高；退化尺寸在入口被拒。 */
data class ViewportSize(
    val width: Double,
    val height: Double,
) {
    /** 宽高必须为正且有限；零、负、NaN、±Infinity 一律判非法，不进状态机。 */
    fun isValid(): Boolean =
        width.isFinite() && height.isFinite() && width > 0.0 && height > 0.0
}

/**
 * 一帧视口快照：当前 [scale] 与平移 [offsetX]/[offsetY]，以及本轮内容与屏幕尺寸。
 *
 * 坐标口径：屏幕坐标系，原点左上；[offsetX]/[offsetY] 为内容左上角在屏幕上的偏移，
 * 内容放大后偏移通常为负。快照不可变，策略每次迁移返回新帧，不改旧帧。
 */
data class ViewportFrame(
    val scale: Double,
    val offsetX: Double,
    val offsetY: Double,
    val content: ViewportSize,
    val screen: ViewportSize,
) {
    /** 内容在当前缩放下的可视宽。 */
    val visibleWidth: Double get() = content.width * scale

    /** 内容在当前缩放下的可视高。 */
    val visibleHeight: Double get() = content.height * scale
}

// ─────────────────────────── 原因码与方向码 ───────────────────────────

/** 视口拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class ZoomPanRejectReason {
    /** 目标缩放倍率落在 [ZoomPanLimits.MIN_SCALE]..[ZoomPanLimits.MAX_SCALE] 之外，未静默改写。 */
    SCALE_OUT_OF_RANGE,

    /** 内容宽高为零 / 负 / 非有限，无图可放；或屏幕尺寸非法。 */
    CONTENT_SIZE_INVALID,
}

/** 平移越界方向：钳制后内容贴住的屏幕边，多向同时贴边时携带集合，不静默吞掉任一方向。 */
enum class PanEdge {
    /** 内容左边贴屏幕左边（偏移到上界 0），继续向左拖动被挡住。 */
    LEFT,

    /** 内容右边贴屏幕右边（偏移到下界），继续向右拖动被挡住。 */
    RIGHT,

    /** 内容上边贴屏幕上边（偏移到上界 0），继续向上拖动被挡住。 */
    TOP,

    /** 内容下边贴屏幕下边（偏移到下界），继续向下拖动被挡住。 */
    BOTTOM,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 视口集中阈值：魔法数只在此处出现一次，改口径只改本对象，函数体与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的档位按兜底理由取值。
 */
object ZoomPanLimits {

    /** 缩放倍率下限：规格未给数值区间，兜底取 0.5（关系图常用最小缩到半幅，保证节点仍可辨）。 */
    const val MIN_SCALE: Double = 0.5

    /** 缩放倍率上限：规格未给数值区间，兜底取 3.0（放大三倍后节点标注仍可读，再大易糊）。 */
    const val MAX_SCALE: Double = 3.0

    /**
     * 双指结束吸附档位：规格未给档位表，兜底取 [1.0, 1.5, 2.0, 3.0] 四档——
     * 1.0 还原全图视觉基准，1.5 / 2.0 / 3.0 逐级放大；吸附按最近档落点，不跨档补间。
     */
    val SNAP_LEVELS: List<Double> = listOf(1.0, 1.5, 2.0, 3.0)

    /** 贴边判定容差：钳后偏移与边界之差小于此值即视为贴边，规避浮点抖动误判方向。兜底取 1e-6。 */
    const val BOUND_EPS: Double = 1e-6
}

// ─────────────────────────── 五态 ───────────────────────────

/** 视口状态机五态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface ZoomPanState {

    /**
     * 适配全图：内容整体收进屏幕，按短边等比缩放；内容小于屏幕时居中，不产生平移偏移。
     *
     * @property frame 适配后的视口帧（含适配倍率与居中偏移）。
     */
    data class Fit(val frame: ViewportFrame) : ZoomPanState

    /**
     * 已缩放：倍率与平移均落在内容边界内，未贴边。
     *
     * @property frame 当前视口帧。
     */
    data class Zoomed(val frame: ViewportFrame) : ZoomPanState

    /**
     * 触边界：平移（或锚定缩放后）贴住一条或多条屏幕边，钳后位置已写入帧；[edges] 显式标方向。
     *
     * @property frame 钳制后的视口帧。
     * @property edges 贴边方向集合；空集语义上不应出本态，钳制命中即至少一条。
     */
    data class AtBoundary(
        val frame: ViewportFrame,
        val edges: Set<PanEdge>,
    ) : ZoomPanState

    /**
     * 双指缩放中：捏合手势未抬手，帧随双指焦点与指距更新；抬手后由吸附事件落到 [Zoomed] / [AtBoundary]。
     *
     * @property frame 捏合过程中的当前视口帧。
     */
    data class Pinching(val frame: ViewportFrame) : ZoomPanState

    /**
     * 拒绝：入口非法（倍率越界 / 内容尺寸非法），按口径不改写输入、不出降级帧。
     *
     * @property reason 拒绝原因码。
     * @property detail 可展示的拒绝说明，带上限或非法尺寸数值。
     */
    data class Rejected(
        val reason: ZoomPanRejectReason,
        val detail: String,
    ) : ZoomPanState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 视口状态机事件：适配、焦点缩放、平移、捏合三段六类。 */
sealed interface ZoomPanEvent {

    /**
     * 适配全图：提交内容与屏幕尺寸，按短边等比收进屏幕；内容小于屏幕时居中。
     *
     * @property content 内容未变换尺寸。
     * @property screen 屏幕可视尺寸。
     */
    data class FitContent(
        val content: ViewportSize,
        val screen: ViewportSize,
    ) : ZoomPanEvent

    /**
     * 焦点缩放：以屏幕坐标 [focusX]/[focusY] 为锚放大或缩小到 [targetScale]，锚点下内容点保持不动。
     *
     * @property focusX 锚点屏幕 x 坐标。
     * @property focusY 锚点屏幕 y 坐标。
     * @property targetScale 目标倍率；越界走拒绝分支，不静默钳改。
     */
    data class ZoomAt(
        val focusX: Double,
        val focusY: Double,
        val targetScale: Double,
    ) : ZoomPanEvent

    /**
     * 平移：在当前帧上叠加位移 [dx]/[dy]（屏幕坐标增量），超出内容边界时钳到边界并标方向。
     *
     * @property dx 水平增量；正向右、负向左。
     * @property dy 垂直增量；正向下、负向上。
     */
    data class PanBy(
        val dx: Double,
        val dy: Double,
    ) : ZoomPanEvent

    /** 捏合开始：进入 [ZoomPanState.Pinching]，冻结当前帧作为手势起点。 */
    data object PinchStart : ZoomPanEvent

    /**
     * 捏合更新：双指过程中以焦点 [focusX]/[focusY] 为锚更新到 [scale]；结果仍留在捏合态。
     *
     * @property focusX 双指中点屏幕 x 坐标。
     * @property focusY 双指中点屏幕 y 坐标。
     * @property scale 当前指距推得的倍率；越界走拒绝分支。
     */
    data class PinchUpdate(
        val focusX: Double,
        val focusY: Double,
        val scale: Double,
    ) : ZoomPanEvent

    /** 捏合结束：抬手，当前倍率吸附到最近一档，落回已缩放或触边界态。 */
    data object PinchEnd : ZoomPanEvent
}
