package io.legado.app.ui.replace

/**
 * 落文 · 替换规则执行顺序与依赖环状态机：规则节点模型、排序因由模型、sealed 状态与事件、集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：多条替换规则之间除「优先级高低」外，还可能声明显式前置依赖（规则 B 必须在规则 A 之后执行）；
 * 若只按优先级排，依赖会被优先级冲突压乱，依赖成环又会让执行序无法穷尽。本件把「排执行序 + 捞依赖环」
 * 从 ViewModel 抽成无状态纯模型：每个出口钉成 sealed 分支，执行序、每步因由、环内键序列随状态携带，
 * 消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁部分放行。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；校验、拓扑排序与环提取见 [ReplaceOrderPlanner]。
 * 本件不编译正则、不执行替换、不改写正文（归内核 `core/rule/CleanRuleMatcher.kt`）；命中区间冲突裁决归
 * [ReplaceRuleArbiter]，跨章批量切块与回滚归 [ReplaceBatchPlanner]，本件不引用其符号。
 */

/**
 * 参与排序的一条替换规则节点：纯数据镜像，只携带排序与依赖判定所需字段，不绑定实体、视图或平台类型。
 *
 * @property key 规则唯一键：整批内不得重复，依赖边与执行序均以键回挂
 * @property priority 排序权重：数值大者先执行；同权重按键名字典序稳定排列；超出合法区间在规划期显式拒绝
 * @property predecessors 显式前置依赖键集合：集合内每条规则必须排在本规则之前；空集表示只受优先级约束
 */
data class ReplaceOrderRule(
    val key: String,
    val priority: Int,
    val predecessors: Set<String>,
)

/**
 * 单条规则进入执行序的因由：说明它凭什么落在当前位置，供上层留痕与排查，不靠位置反推。
 */
sealed interface ReplaceOrderReason {

    /**
     * 被前序提升：本规则声明了前置依赖，位置由依赖边强制（前置必须先于本规则），优先级只在同批可选项内仲裁。
     *
     * @property predecessorKeys 生效的前置依赖键清单，按键名字典序稳定排列；非空
     */
    data class PromotedByPredecessor(
        val predecessorKeys: List<String>,
    ) : ReplaceOrderReason

    /**
     * 被优先级决定：本规则无前置依赖，位置纯由优先级降序（同优先级按键名稳定序）决定。
     *
     * @property priority 决定本规则位置的优先级权重
     */
    data class DecidedByPriority(
        val priority: Int,
    ) : ReplaceOrderReason
}

/**
 * 执行序中的一步：规则键与该步落位因由一一回挂。
 *
 * @property key 规则键
 * @property reason 本步落位因由
 */
data class ReplaceOrderStep(
    val key: String,
    val reason: ReplaceOrderReason,
)

/**
 * 规则批被显式拒绝的原因码；与 [ReplaceOrderState.Rejected] 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class ReplaceOrderRejectReason {

    /** 键重复：同一规则键在整批内出现不止一次，无法确定唯一身份。 */
    DUPLICATE_KEY,

    /** 依赖指向不存在的键：前置依赖键不在本批规则键集合内。 */
    MISSING_PREDECESSOR,

    /** 依赖自环：规则把自己声明为自己的前置依赖。 */
    SELF_LOOP,

    /** 存在环：前置依赖边构成有向环，整批拒绝，不静默跳过环边、不部分放行。 */
    DEPENDENCY_CYCLE,

    /** 规则数超上限：条数超过 [ReplaceOrderLimits.MAX_RULE_COUNT]。 */
    RULE_COUNT_EXCEEDED,

    /** 优先级非法：优先级不在 [ReplaceOrderLimits] 声明的合法区间内。 */
    ILLEGAL_PRIORITY,
}

/**
 * 排序链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceOrderLimits {

    /**
     * 单批参与排序的规则数上限（条，含本值）；超过整批拒绝，不截断后段。
     *
     * 锚点：同域冲突裁决件 `app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt:93`
     * 的 `ReplaceRuleArbiterLimits.MAX_RULE_COUNT = 50`；本件同档取 50，保证两批规则口径一致。
     */
    const val MAX_RULE_COUNT: Int = 50

    /** 合法优先级下界（含本值）。 */
    const val MIN_PRIORITY: Int = 0

    /**
     * 合法优先级上界（含本值）。
     *
     * 兜底说明：规格切片 01–27 与 `docs/落文-原文/落文-原文-04-八项新功能.md` grep 实测均无替换规则优先级区间条目；
     * 此处兜底取 0–100（百分比权重口径）：优先级只承担「高者先执行」的排序比较，负值无排序意义，
     * 大于 100 无规格依据；越界整批拒绝，不在内部夹到边界值兜底。
     */
    const val MAX_PRIORITY: Int = 100
}

/**
 * 排序链路状态（sealed 两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplaceOrderState {

    /**
     * 已排序：规则通过全部合法性校验与依赖环检测，执行序确定；每步携带落位因由。
     *
     * @property steps 执行序步骤清单，顺序即建议执行顺序；因由逐项回挂
     */
    data class Sorted(
        val steps: List<ReplaceOrderStep>,
    ) : ReplaceOrderState

    /**
     * 规则批非法拒绝：带原因码、涉事键与（成环时）环内键序列交上层提示，不静默转空态或缓存兜底。
     *
     * @property reason 拒绝原因码
     * @property detail 人机可读的拒绝说明，列明涉事键与实测数值
     * @property offendingKey 触发拒绝的规则键；规则尚不可知时为 `null`
     * @property cycle 成环时的环内键序列（首尾不重复列两次）；非环拒绝为 `null`
     */
    data class Rejected(
        val reason: ReplaceOrderRejectReason,
        val detail: String,
        val offendingKey: String? = null,
        val cycle: List<String>? = null,
    ) : ReplaceOrderState
}

/**
 * 排序链路事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceOrderEvent {

    /**
     * 提交一批规则：归约器当场完成计数、重复键、优先级、悬空依赖、自环与成环校验，并排定执行序。
     *
     * @property rules 待排序规则列表；只读入参，归约器绝不回写
     */
    data class RulesSubmitted(
        val rules: List<ReplaceOrderRule>,
    ) : ReplaceOrderEvent

    /** 退出排序，回到空基线态。 */
    data object Reset : ReplaceOrderEvent
}
