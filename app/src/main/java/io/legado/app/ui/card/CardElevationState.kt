package io.legado.app.ui.card

/**
 * WB250 · 卡片层级叠算状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「N 层卡片叠放时，逐层圆角递减、阴影强度随层级衰减、层数超上限
 * 拒绝」的封闭结论；不挂 Compose 绘制、不读系统时钟 / 网络、不构造 Bitmap / Canvas，
 * 不管导出位图尺寸（归 [CardExportSizeState] / [CardExportSizer]）、不管预览布局排布、
 * 不管单卡交互五态阴影（归 [CardBase] 与 [CardTokens]）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，普通 JVM
 * 单测可直接构造与断言；全部为纯算术，不持有平台句柄。
 */

/** 层级叠算阈值与几何系数集中处；上层只引用本对象，不在实现里散落魔法数（W21）。 */
object CardElevationBudget {

    /**
     * 叠放层数上限：请求层数严格大于该值即拒绝，不裁切、不静默压到上限。
     *
     * 兜底取值：`docs/落文-规格切片/切片-25-卡片设计规格.md:10-13` 只给单卡三档阴影与
     * 圆角 16dp，未给叠放层数条目；仓内既有件（`CardBase.kt:86-114`、`ui/widget/ShadowLayout.kt`）
     * 均为单卡 / 单影口径，亦无层数上限常量可锚。兜底取 6 层：常见卡片叠放（基座 + 摘要 +
     * 预览 + 浮层）不超过 4 层，留 2 层余量；B 段若规格补层数条目，只改本常量。
     */
    const val MAX_STACK_LAYERS: Int = 6

    /**
     * 阴影强度每层衰减系数：第 level 层强度 = 基础强度 × `(1 - 系数)^level`；圆角不走该比例，
     * 圆角内缩步长见 [LAYER_CORNER_STEP_DP]。
     *
     * 锚点：仓内契约 fraction 先例 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * `DISMISS_THRESHOLD = 0.15f`；规格切片未给卡片层级衰减条目，本系数沿用仓内同一 0.15f
     * 量级（每上一层阴影强度乘 0.85），避免卡片域另造一套比例。
     */
    const val SHADOW_DECAY_FRACTION: Float = 0.15f

    /**
     * 圆角每层内缩步长（dp 纯数）：第 level 层圆角 = 基础圆角 − level × 步长；递减后 < 0f
     * 落 [ElevationRejectReason.RADIUS_UNDERFLOW]，不夹到 0。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/card/CardTokens.kt:70` `hoverLift: Dp = 2.dp`；
     * 规格切片未给叠放内缩条目，步长对齐该 2dp 同量级（每层内缩一档，与悬浮轻抬同刻度）。
     */
    const val LAYER_CORNER_STEP_DP: Float = 2f

    /**
     * 基础圆角兜底值（dp 口径纯数，不挂 Dp 类型）：最底层卡片圆角；上层逐层递减。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/card/CardTokens.kt:81`
     * `cardRadius: Dp = 16.dp`；规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:13`
     * 圆角 16dp。本件为纯 JVM 算术，只取其数值 16f，密度换算归宿主接线层。
     */
    const val DEFAULT_BASE_CORNER_RADIUS: Float = 16f

    /**
     * 基础阴影强度兜底值（dp 口径纯数）：最底层卡片投影扩散；上层逐层乘性衰减。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/card/CardTokens.kt:61`
     * `shadowDefaultElevation: Dp = 12.dp`；规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:10`
     * 默认阴影 `0 0 12px`。本件不持有阴影色与偏移，只算强度档位数值。
     */
    const val DEFAULT_BASE_SHADOW_STRENGTH: Float = 12f
}

/**
 * 拒绝原因：六类边界分支显式登记，禁 null 兜底、禁静默降级；被拒请求原样回带，改输入后可重试。
 */
enum class ElevationRejectReason {

    /** 层数为零：请求层表为空，无可叠放的卡片。 */
    EMPTY_STACK,

    /** 层数超上限：层数严格大于 [CardElevationBudget.MAX_STACK_LAYERS]。 */
    EXCEEDS_CAPACITY,

    /** 基础圆角非正：基础圆角 ≤ 0 或为 NaN / 正负无穷，无法构成圆角。 */
    NON_POSITIVE_RADIUS,

    /** 阴影强度非正：基础阴影强度 ≤ 0 或为 NaN / 正负无穷，无投影可衰减。 */
    NON_POSITIVE_SHADOW,

    /** 衰减后圆角为负：某一层线性递减后圆角 < 0f，几何不合法；不夹到 0 兜底。 */
    RADIUS_UNDERFLOW,

    /** 叠放顺序重复：两个及以上层请求携带同一 order，叠放次序不唯一。 */
    DUPLICATE_ORDER,
}

/**
 * 单层叠放请求：只登记叠放次序标签；几何数值由栈入参的基础值逐层推算，层请求内不重复给圆角 / 阴影。
 *
 * @property order 叠放次序标签；同一次请求内不得重复，重复落 [ElevationRejectReason.DUPLICATE_ORDER]
 */
data class CardLayerRequest(
    val order: Int,
)

/**
 * 叠算请求：层表 + 基础圆角 + 基础阴影强度；全部数值为纯算术口径，不挂平台类型。
 *
 * @property layers 叠放层请求表；顺序不作为叠放次序，次序以 [CardLayerRequest.order] 为准
 * @property baseCornerRadius 最底层基础圆角（dp 纯数），必须为有限正值
 * @property baseShadowStrength 最底层基础阴影强度（dp 纯数），必须为有限正值
 */
data class CardElevationRequest(
    val layers: List<CardLayerRequest>,
    val baseCornerRadius: Float,
    val baseShadowStrength: Float,
) {

    /** 以阈值常量为基础值的便捷构造：层表必填，基础圆角 / 阴影取 [CardElevationBudget] 默认锚点值。 */
    constructor(layers: List<CardLayerRequest>) : this(
        layers = layers,
        baseCornerRadius = CardElevationBudget.DEFAULT_BASE_CORNER_RADIUS,
        baseShadowStrength = CardElevationBudget.DEFAULT_BASE_SHADOW_STRENGTH,
    )
}

/**
 * 单层叠算结果：次序、层级与该层几何值一一对应；层级 0 为最底层，向上逐层递增。
 *
 * @property order 请求层的次序标签，与输入 [CardLayerRequest.order] 对齐
 * @property level 叠放层级下标：0 = 最底层，每上一层 +1
 * @property cornerRadius 该层圆角（dp 纯数）；逐层线性递减，小于 0f 的输入在栈内已被拒绝
 * @property shadowStrength 该层阴影强度（dp 纯数）；逐层按 `(1 - fraction)` 乘性衰减
 */
data class ResolvedElevationLayer(
    val order: Int,
    val level: Int,
    val cornerRadius: Float,
    val shadowStrength: Float,
)

/**
 * 卡片层级叠算快照（sealed 两态）。
 *
 * 态族：输入通过全部校验落 [Stacked]，层表按 order 升序确定序、逐层推算几何；
 * 任一校验分支落 [Rejected]，携带原因码与拒绝前请求原样回带，不写入叠放结果。
 */
sealed class CardElevationState {

    /**
     * 叠放成立：层表已确定序，每层圆角 / 阴影强度推算完毕；层序即 [layers] 列表顺序。
     *
     * @property request 被接受的原始请求（原样回带，供宿主对账）
     * @property layers 叠算结果层表，按 order 升序，level 从 0 递增
     */
    data class Stacked(
        val request: CardElevationRequest,
        val layers: List<ResolvedElevationLayer>,
    ) : CardElevationState()

    /**
     * 拒绝：输入未通过校验，未产生叠放几何；请求原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码
     * @property request 拒绝前原始请求
     */
    data class Rejected(
        val reason: ElevationRejectReason,
        val request: CardElevationRequest,
    ) : CardElevationState()
}
