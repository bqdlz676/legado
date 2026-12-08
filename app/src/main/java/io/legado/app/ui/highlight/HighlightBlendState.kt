package io.legado.app.ui.highlight

/**
 * WB261 · 高亮区间重叠时的透明度乘性叠算与色阶档位归并状态机模型（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：阅读页同一正文位置叠了 N 条高亮区间时，渲染前需要一处可单测的中立规则，把
 * 「各层不透明度按 over 模型乘性叠合 `1 − ∏(1 − aᵢ)`、归并出一个生效色阶档、边界输入显式
 * 拒绝」收敛到 sealed 终态；本件只算透明度与色阶叠算，不解析区间、不做层归组、不接视图。
 *
 * 〔分工边界〕区间命中 / 重叠 / 跨段裁决归 [HighlightSpanResolver]；跨页偏移归
 * [CrossPageOffsetResolver]；标记归组与叠合次序归 `core.annotate.HighlightLayerGrouping`；
 * PDF 定位 / 缩放归 `HighlightPdf*`；本件不引用上述件的符号，区间解析与分组结果由外层喂入。
 */

/**
 * 单条叠合输入层：色阶档键 [tierKey] 与本层不透明度 [opacity]。
 *
 * @property tierKey 冻结五档 token 名；未知档在入口显式拒绝。
 * @property opacity 本层不透明度，闭区间 [0, 1]；越界在入口显式拒绝，不就近夹取。
 */
data class BlendLayer(
    val tierKey: String,
    val opacity: Double,
)

/**
 * 拒绝原因码：与 [HighlightBlendState.Rejected] 分支一一对应，供上层按码提示，不靠匹配
 * 字符串猜状态。
 */
enum class BlendRejectReason {

    /** 层透明度为负（< 0）；不就近夹到 0，不按 0 参与叠合。 */
    OPACITY_NEGATIVE,

    /** 层透明度越出上界（> 1）；不就近夹到 1。 */
    OPACITY_OUT_OF_RANGE,

    /** 叠合层数为零：无任何可叠合层，不按空默认集兜底。 */
    EMPTY_STACK,

    /** 叠合层数超过 [HighlightBlendLimits.MAX_BLEND_LAYERS]；整批拒绝，不裁切后段。 */
    EXCEEDS_CAPACITY,

    /** 色阶档键不在冻结五档表内；不就近取相邻档兜底。 */
    TIER_UNKNOWN,
}

/**
 * 叠合终态（调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 生命周期：入口校验 → [Composite]（未饱和叠合）/ [Saturated]（容差内饱和到全覆盖）/
 * [Rejected]（边界输入留痕）。
 */
sealed interface HighlightBlendState {

    /**
     * 未饱和叠合：合成不透明度仍在饱和线（容差）以下。
     *
     * @property tierKey 归并生效档键。
     * @property compositeOpacity 合成不透明度，闭区间 [0, 1)。
     * @property layerCount 参与叠合的层数，恒等于输入层数。
     * @property contributions 各层输入快照，按输入次序排列；不就地改动入参列表。
     */
    data class Composite(
        val tierKey: String,
        val compositeOpacity: Double,
        val layerCount: Int,
        val contributions: List<BlendLayer>,
    ) : HighlightBlendState

    /**
     * 饱和叠合：乘性叠合结果在容差内达到 1（全覆盖）；合成不透明度记 1.0，不再额外夹取。
     *
     * @property tierKey 归并生效档键。
     * @property compositeOpacity 饱和合成不透明度，恒为 1.0。
     * @property layerCount 参与叠合的层数，恒等于输入层数。
     * @property contributions 各层输入快照，按输入次序排列。
     */
    data class Saturated(
        val tierKey: String,
        val compositeOpacity: Double,
        val layerCount: Int,
        val contributions: List<BlendLayer>,
    ) : HighlightBlendState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认色 / 默认档。
     */
    data class Rejected(
        val reason: BlendRejectReason,
        val message: String,
    ) : HighlightBlendState
}

/** 叠合事件；本状态机无内存态，事件只携带本次输入，不携带上一态快照。 */
sealed interface HighlightBlendEvent {

    /**
     * 发起一次叠合归并：待叠合层清单 [layers]。
     *
     * @property layers 各层色阶档键与不透明度；空集 / 超上限 / 越界 / 未知档在校验分支显式拒绝。
     */
    data class Blend(val layers: List<BlendLayer>) : HighlightBlendEvent
}

/** 色阶档登记项：档键 [key] 与归并优先级 [rank]。 */
data class BlendTier(
    /** 档键名，须落在冻结五档 token 表内。 */
    val key: String,
    /** 归并优先级：数值大者压过小者；新增档位时须同步排好本序位。 */
    val rank: Int,
)

/**
 * 集中阈值与冻结色档表：层数上限、饱和容差、档表只在此处出现一次，改口径只改本对象。
 */
object HighlightBlendLimits {

    /**
     * 叠合层数上限：参与同一位置叠算的层数严格大于此值即整批拒绝。
     *
     * W21 锚点：层数上限沿用 core 归组件登记值，见
     * `core/src/main/java/io/legado/app/core/annotate/HighlightLayerGrouping.kt:38`
     * `DEFAULT_MAX_LAYERS = 12`；本件口径为「超限拒绝、不裁留」，与归组件「超限按跨度
     * 裁留并留记录」不同。WB118 登记的画板两层上限（待裁）属 core.ink 画板域，不锚本件。
     */
    const val MAX_BLEND_LAYERS: Int = 12

    /**
     * 饱和判定容差：合成不透明度 ≥ `1 − [OPAQUE_EPSILON]` 即落 [HighlightBlendState.Saturated]；
     * 比较方向与既有对比度容差口径一致，避免尾差把 1.0 误判成未饱和。
     */
    const val OPAQUE_EPSILON: Double = 1e-9

    /**
     * 冻结五档表：档键与 [HighlightMark.colorToken] 一一对应（`HighlightMark.kt:23-35`）；
     * 表内次序即归并优先级次序；本件不自造色值键，token 调整须同步本表。
     */
    val TIER_TABLE: List<BlendTier> = listOf(
        BlendTier("text-accent", 5),
        BlendTier("brand-gold", 4),
        BlendTier("brand-copper", 3),
        BlendTier("text-secondary", 2),
        BlendTier("text-tertiary", 1),
    )
}
