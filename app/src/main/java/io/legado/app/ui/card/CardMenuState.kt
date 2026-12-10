package io.legado.app.ui.card

/**
 * WB173 · 卡片长按菜单裁决状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「按卡片上下文与权限决定哪些菜单项可用、按权重排出顺序、不可用项按项自带
 * 降级策略进折叠或隐藏」的封闭结论与事件；不挂 Compose 手势、不读系统时钟 / 网络、不渲染半屏 Sheet
 * （归宿主组件），不做正文折叠展开（归 [CardFoldMachine]），不做分享水印位置（归 [ShareWatermarkPlacer]），
 * 不做元信息行拼装（归 [CardMetaPlanner]）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，普通 JVM 单测可直接构造与断言。
 */

/** 菜单裁决阈值常量集中处；上层只引用本对象，不在实现里散落魔法数（W21）。 */
object CardMenuBudget {

    /**
     * 可见条数上限：裁决后直接上屏的菜单项条数；超出此值的尾部按排序结果收进折叠项。
     *
     * 规格锚点：`docs/落文-规格切片/切片-25-卡片设计规格.md:20`「长按菜单＝置顶 / 导出批注 / 删除
     * （竖排三行）」主操作即三行，可见条数对齐该三行口径取 3。
     */
    const val MAX_VISIBLE_COUNT: Int = 3

    /**
     * 菜单项总数上限：单次裁决允许传入的菜单项条数；超出直接拒绝，不进降级分流。
     *
     * 兜底取值：切片-25 卡片条目（:18–:56）与 `docs/落文-设计规格.md` 卡片条目均未给长按菜单总项数
     * 上限；半屏 Sheet 竖排可收纳行数有限，按「可见 3 + 折叠余量 5」兜底取 8；B 段若规格补总项数，
     * 只改本常量。
     */
    const val MAX_ITEM_COUNT: Int = 8
}

/**
 * 菜单项所需能力封闭枚举集：每项能力由卡片上下文的一个布尔 / 计数维度判定；能力宇宙封闭在本枚举内，
 * 外部标签须经 [CardMenuCapability.fromTag] 命中，未命中落未知能力拒绝。
 */
enum class CardMenuCapability(
    /** 能力标签原文，供装配层配置串解析；与枚举一一对应。 */
    val tag: String,
) {
    /** 可编辑：上下文允许改卡内内容（置顶 / 导出批注 / 删除等编辑类动作前置）。 */
    EDITABLE("editable"),

    /** 本地：条目在本地书库，离线可执行；在线源条目不满足。 */
    LOCAL("local"),

    /** 网络：动作需在线网络（如在线源相关操作）。 */
    NETWORK("network"),

    /** 选中：上下文存在已选中项（selectedCount > 0），供批量类动作前置。 */
    SELECTION("selection");

    companion object {

        /** 已识别能力全集；裁决方据此判未知能力，不随外部标签静默扩充。 */
        val KNOWN: Set<CardMenuCapability> = entries.toSet()

        /** 按标签解析能力；未命中封闭枚举返回 `null`，由裁决方落未知能力拒绝，不兜底成默认能力。 */
        fun fromTag(tag: String): CardMenuCapability? = entries.firstOrNull { it.tag == tag }
    }
}

/** 能力不满足时的降级策略：由菜单项自带，裁决方不臆造去向。 */
enum class CardMenuDegrade {

    /** 折叠：次要动作收进「更多」折叠项列表，展开后可见。 */
    FOLD,

    /** 隐藏：能力不满足时直接隐藏，不进入折叠列表。 */
    HIDE,
}

/** 拒绝原因码；空集 / 键空 / 键重复 / 权重非有限 / 超上限 / 未知能力各占一档，不共用一条笼统失败。 */
enum class CardMenuRejectReason {

    /** 菜单项集为空：没有任何可裁决项，不产生空菜单。 */
    EMPTY_ITEMS,

    /** 项键为空（空串或纯空白）：无法稳定标识菜单项，排序与去重都会串项。 */
    BLANK_KEY,

    /** 项键重复：同一键出现多次，归属与点击动作歧义。 */
    DUPLICATE_KEY,

    /** 权重非有限：权重为 NaN 或正负无穷，排序口径非法。 */
    NON_FINITE_WEIGHT,

    /** 项数超上限：传入条数超过 [CardMenuBudget.MAX_ITEM_COUNT]。 */
    TOO_MANY_ITEMS,

    /** 能力枚举未知：所需能力标签未命中 [CardMenuCapability.KNOWN] 封闭全集。 */
    UNKNOWN_CAPABILITY,
}

/**
 * 卡片菜单上下文（纯数据，不持平台句柄）：裁决只依据本快照，不回读实时界面状态。
 *
 * @property isEditable 卡片是否可编辑。
 * @property isLocal 条目是否在本地书库。
 * @property hasNetwork 当前是否有网络。
 * @property selectedCount 已选中项数；≤0 表示单卡上下文。
 * @property dangerousArmed 危险操作是否已显式放行（二次确认 / 开关开启）；危险项额外要求本开关为 true。
 */
data class CardMenuContext(
    val isEditable: Boolean,
    val isLocal: Boolean,
    val hasNetwork: Boolean,
    val selectedCount: Int,
    val dangerousArmed: Boolean,
)

/**
 * 裁决后的菜单项模型（不可变纯数据）。
 *
 * @property key 项键，非空且全集唯一，同权重稳定排序的次键。
 * @property label 展示名；文案本地化归接线层，本件不做翻译。
 * @property weight 排序权重，降序排列；同权重按 [key] 自然序升序。
 * @property requiredCapabilities 所需能力封闭枚举集；全部满足（且危险开关放行）才进可见池。
 * @property degrade 能力不满足时的去向：折叠或隐藏。
 * @property isDangerous 是否危险操作（删除等）；为 true 时额外要求 [CardMenuContext.dangerousArmed]。
 */
data class CardMenuItem(
    val key: String,
    val label: String,
    val weight: Float,
    val requiredCapabilities: Set<CardMenuCapability>,
    val degrade: CardMenuDegrade,
    val isDangerous: Boolean,
)

/**
 * 装配层原始菜单项（标签模型）：能力以配置标签串给出，裁决时解析进 [CardMenuCapability] 封闭枚举；
 * 未命中的标签落 [CardMenuRejectReason.UNKNOWN_CAPABILITY]，不在本件静默兜底。
 *
 * @property key 项键。
 * @property label 展示名。
 * @property weight 排序权重。
 * @property capabilityTags 所需能力标签原文集合。
 * @property degrade 降级策略。
 * @property isDangerous 是否危险操作。
 */
data class RawCardMenuItem(
    val key: String,
    val label: String,
    val weight: Float,
    val capabilityTags: Set<String>,
    val degrade: CardMenuDegrade,
    val isDangerous: Boolean,
)

/**
 * 菜单裁决封闭结论：已裁决 / 拒绝两族互斥，禁 `null` 兜底、禁静默降级。
 * 上层 `when(state)` 须穷尽两分支，不允许把任一结论读成默认空菜单。
 */
sealed class CardMenuState {

    /**
     * 已裁决：项集通过校验并按能力闸、权重序与可见条数上限分出三列。
     *
     * @property visible 可见项列表：能力满足且未被可见条数上限裁下，已按权重降序、同权重键名升序排定。
     * @property folded 折叠项列表：能力不满足且降级为 [CardMenuDegrade.FOLD] 的项，加上可见上限裁下的尾部。
     * @property hidden 隐藏项列表：能力不满足且降级为 [CardMenuDegrade.HIDE] 的项。
     * @property context 裁决所依据的上下文快照，供上层核对口径。
     */
    data class Resolved(
        val visible: List<CardMenuItem>,
        val folded: List<CardMenuItem>,
        val hidden: List<CardMenuItem>,
        val context: CardMenuContext,
    ) : CardMenuState()

    /**
     * 拒绝：输入未通过校验，不产生任何菜单列；原因码 + 非空定位说明成对留痕，改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕核对。
     */
    data class Rejected(
        val reason: CardMenuRejectReason,
        val detail: String,
    ) : CardMenuState()
}

/**
 * 菜单裁决事件：状态机唯一入口；宿主只发事件、不直接改 [CardMenuState]。
 * 归约规则见 `CardMenuResolver`，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface CardMenuEvent {

    /**
     * 裁决请求：按给定上下文对一组菜单项做可用性与顺序裁决。
     *
     * @param context 卡片上下文快照。
     * @param items 待裁决菜单项；空集 / 键非法 / 重复 / 权重非有限 / 超上限 / 未知能力落拒绝态。
     */
    data class Evaluate(
        val context: CardMenuContext,
        val items: List<CardMenuItem>,
    ) : CardMenuEvent
}
