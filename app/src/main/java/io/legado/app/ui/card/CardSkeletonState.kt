package io.legado.app.ui.card

/**
 * 骨架屏占位拒绝原因码：卡高非法 / 呼吸步长为负 / 条目数为负 / 空态文案键空白。
 * 每个原因码对应一条 sealed 分支，禁 `null` 兜底、禁静默降级。
 */
enum class SkeletonRejectCode {

    /** 单卡高 ≤ 0，几何非法，无法折算条数。 */
    InvalidCardHeight,

    /** 呼吸步进时长为负，时间不可回退。 */
    NegativeStep,

    /** 已填充条目数 < 0。 */
    NegativeItemCount,

    /** 空态提示文案键空白：空态禁留白，必须带可解析的文案键。 */
    BlankEmptyTextKey,
}

/**
 * 呼吸相位方向：上升段 0→1，回落段 1→0；方向在触顶 / 触底时翻转，禁跳变。
 */
enum class BreathDirection {

    /** 上升段：相位由 0 向 1 推进。 */
    RISING,

    /** 回落段：相位由 1 向 0 退回。 */
    FALLING,
}

/**
 * 骨架屏占位模型（不可变纯数据）：卡型、骨架块数、总行数与呼吸相位。
 *
 * @param kind 卡片类型，复用 [CardKind] 12 类口径，不另造卡型枚举。
 * @param blockCount 可视区内骨架块条数，钳在 [SkeletonTokens.MIN_BLOCKS]…[SkeletonTokens.MAX_BLOCKS]。
 * @param rowCount 骨架总行数 = 块数 × 单块行数；供接线层按行铺灰块。
 * @param phase 呼吸相位（线性三角波，0f…1f）；渲染层经 `easeInOut` 取缓入缓出值。
 * @param phaseClamped 本次相位是否因越界被钳回 `[0,1]`；未越界为 `false`。
 */
data class SkeletonLayout(
    val kind: CardKind,
    val blockCount: Int,
    val rowCount: Int,
    val phase: Float,
    val phaseClamped: Boolean,
)

/**
 * 卡片骨架屏占位封闭状态族：未请求 / 骨架中 / 已填充 / 空态占位 / 拒绝五族互斥，禁 `null`。
 *
 * 分层口径：本件只管数据未到时的骨架格数与呼吸动效相位；封面槽位降级归 WB28
 * [CoverFallbackState]，骨架灰块与斜光带视觉归 [CardBase]，本件不混用。
 */
sealed class CardSkeletonState {

    /** 未请求：尚未发起数据加载，不渲染骨架格。 */
    data object Idle : CardSkeletonState()

    /**
     * 骨架中：数据未到，按 [layout] 铺骨架灰块并跑呼吸相位。
     * @param layout 骨架模型（卡型 / 块数 / 行数 / 相位）。
     * @param direction 当前呼吸方向，触顶 / 触底时翻转。
     */
    data class Skeleton(
        val layout: SkeletonLayout,
        val direction: BreathDirection,
    ) : CardSkeletonState()

    /**
     * 已填充：数据到达，骨架数清零，保留条目数供接线层渲染真实列表。
     * @param itemCount 真实条目数（≥ 0）。
     */
    data class Filled(val itemCount: Int) : CardSkeletonState()

    /**
     * 空态占位：数据为空，渲染空态提示；必须携带文案键，禁留白、禁假数据。
     * @param emptyTextKey 提示文案资源键（非空）；接线层按键取字符串。
     */
    data class Empty(val emptyTextKey: String) : CardSkeletonState()

    /**
     * 拒绝：输入几何 / 步长 / 条目数 / 文案键不合法，不进入骨架测算；原因码 + 中文短句成对给出。
     * @param code 拒绝原因码。
     * @param reason 拒绝成因与数值（中文短句，含处置方向）。
     */
    data class Rejected(val code: SkeletonRejectCode, val reason: String) : CardSkeletonState()
}

/**
 * 骨架屏占位事件：请求骨架 / 数据到达 / 数据为空 / 呼吸步进；迁移由 [CardSkeletonPlanner] 纯函数归约。
 */
sealed class CardSkeletonEvent {

    /**
     * 请求骨架：给定卡型与可视区、卡高，进入骨架中。
     * @param kind 卡片类型。
     * @param viewportHeightDp 可视区高（dp）；≤ 0 降级铺 1 块，不塌缩。
     * @param cardHeightDp 单卡高（dp）；≤ 0 几何非法，落拒绝。
     */
    data class RequestSkeleton(
        val kind: CardKind,
        val viewportHeightDp: Float,
        val cardHeightDp: Float,
    ) : CardSkeletonEvent()

    /**
     * 数据到达：携带真实条目数；> 0 转已填充，= 0 须另发 [DataEmpty] 给文案键。
     * @param itemCount 真实条目数（≥ 0）。
     */
    data class DataArrived(val itemCount: Int) : CardSkeletonEvent()

    /**
     * 数据为空：携带空态提示文案键；键空白落拒绝，禁留白。
     * @param emptyTextKey 提示文案资源键（非空）。
     */
    data class DataEmpty(val emptyTextKey: String) : CardSkeletonEvent()

    /**
     * 呼吸步进：按经过时长推进相位；时长为负落拒绝。
     * @param elapsedMs 距上一帧经过毫秒数（≥ 0）。
     */
    data class AdvanceBreath(val elapsedMs: Float) : CardSkeletonEvent()
}

/**
 * 骨架屏阈值与常量唯一登记表：条数上下限、单块行数兜底、呼吸周期集中一处，禁散落魔法数。
 */
object SkeletonTokens {

    /** 骨架条数下限：可视区再小也至少铺 1 块，避免列表塌缩。 */
    const val MIN_BLOCKS: Int = 1

    /** 骨架条数上限：一屏最多铺 12 块；超出按可视区折算后钳回。 */
    const val MAX_BLOCKS: Int = 12

    /** 单块骨架行数兜底：绑定表三槽行数之和 ≤ 0 时，按标题行 + 描述行两行估算。 */
    const val FALLBACK_ROWS_PER_BLOCK: Int = 2

    /**
     * 呼吸全周期（ms）：0→1→0 一轮；与骨架斜光带同周期 1.5s。
     * 锚规格：docs/落文-规格切片/切片-25-卡片设计规格.md:24「骨架屏＝同尺寸灰块 + 暖金斜光带 1.5s 扫过」；
     * 同文件:67「骨架屏斜光带 1.5s 且无 delay 硬切」。
     */
    const val BREATH_PERIOD_MS: Float = 1500f

    /** 呼吸半周期（ms）：上升段 / 回落段各占半周期，相位 0→1 与 1→0 等长。 */
    val HALF_PERIOD_MS: Float = BREATH_PERIOD_MS / 2f
}
