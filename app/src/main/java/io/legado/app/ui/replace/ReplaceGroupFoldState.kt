package io.legado.app.ui.replace

/**
 * 落文 · 替换规则分组折叠与展开序状态机：分组条目模型、折叠分组模型、sealed 状态与事件、集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：规则列表按分组键分块展示时，需要确定「分几组、每组挂哪些规则、组与组按什么次序排列、
 * 哪些组展开 / 折叠、全展开 / 全折叠切换落在哪」。若用一个可变展开标志加可空分组串兜底，空组、重复组键、
 * 超量组会藏进可空字段；本件把每个出口钉成 sealed 分支，分组序、组内规则序、组内计数与展开态随状态携带，
 * 消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔语义边界：六类入口各走 sealed 拒绝态或确定序，禁 `null`、禁静默降级〕
 * - 规则数为零：条目清单为空 → 落空规划态（确定空序），不编造空分组；
 * - 分组键为空：组键为空白串 → [ReplaceGroupFoldRejectReason.BLANK_GROUP_KEY] 整批拒绝；
 * - 组数超上限：不同分组键数超 [ReplaceGroupFoldLimits.MAX_GROUP_COUNT] → 整批拒绝，不静默截断后段组；
 * - 重复分组键：同一组键在条目清单出现不止一次 → [ReplaceGroupFoldRejectReason.DUPLICATE_GROUP_KEY] 整批拒绝；
 * - 全展开时已全展开：ExpandAll 落到本就全展开的规划态 → 确定无迁移，原样返回，不重排、不改标志；
 * - 组内规则数为零：某分组条目规则清单为空 → [ReplaceGroupFoldRejectReason.EMPTY_GROUP_MEMBERS] 整批拒绝，不渲染空组行。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；分组归并、组序 / 组内序排定与折叠事件迁移见 [ReplaceGroupFoldPlanner]。
 * 命中区间冲突裁决归 [ReplaceRuleConflictState]（[ReplaceRuleArbiter]），执行顺序与依赖环仲裁归
 * [ReplaceOrderState]（[ReplaceOrderPlanner]），多规则命中预览归 [ReplacePreviewResolver]，跨章批量切块归
 * [ReplaceBatchPlanner]；本件不算冲突裁决、不做顺序仲裁，也不引用上述件的符号。
 */

/**
 * 折叠分组内的一条规则镜像：纯数据，只携带折叠展示所需身份，不绑定实体、视图或平台类型。
 *
 * @property key 规则唯一键：同组内不得重复出现；组内排列与回挂均以键为准
 */
data class ReplaceGroupFoldRule(
    val key: String,
)

/**
 * 待折叠的一个分组条目：分组键与其组内规则清单；规划器当场校验空白键、重复键、空组与超量。
 *
 * @property groupKey 分组键：非空白；整批内不得重复
 * @property rules 组内规则清单；不得为空，空组在规划期显式拒绝
 */
data class ReplaceGroupFoldEntry(
    val groupKey: String,
    val rules: List<ReplaceGroupFoldRule>,
)

/**
 * 规划完成的一个折叠分组：组键、组内规则序、展开态与组内计数随态携带，供界面逐组渲染与折叠切换。
 *
 * @property groupKey 分组键，回挂归属
 * @property rules 组内规则清单，按规则键字典序稳定排列
 * @property expanded 本组当前展开态；`true` 展开、`false` 折叠
 */
data class ReplaceFoldGroup(
    val groupKey: String,
    val rules: List<ReplaceGroupFoldRule>,
    val expanded: Boolean,
) {
    /** 组内规则计数，恒等于 [rules] 大小；空组不可能进入本态（规划期已拒绝）。 */
    val memberCount: Int get() = rules.size
}

/**
 * 分组折叠链路被显式拒绝的原因码；与 [ReplaceGroupFoldState.Rejected] 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class ReplaceGroupFoldRejectReason {

    /** 分组键为空白：无分组身份，不发起折叠规划。 */
    BLANK_GROUP_KEY,

    /** 重复分组键：同一组键在整批条目里出现不止一次，身份不唯一，不静默合并或去重。 */
    DUPLICATE_GROUP_KEY,

    /** 组内规则数为零：分组条目没有任何规则，不渲染空组行、不按空态兜底。 */
    EMPTY_GROUP_MEMBERS,

    /** 组数超上限：不同分组键数超过 [ReplaceGroupFoldLimits.MAX_GROUP_COUNT]，不静默丢弃后段组。 */
    GROUP_COUNT_EXCEEDED,

    /** 规则数超上限：组内规则总数超过 [ReplaceGroupFoldLimits.MAX_RULE_COUNT]，不静默截断后段规则。 */
    RULE_COUNT_EXCEEDED,

    /** 折叠切换指向不存在的分组键：事件目标不在当前规划组清单内，不静默忽略该事件。 */
    UNKNOWN_GROUP_KEY,
}

/**
 * 分组折叠链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceGroupFoldLimits {

    /**
     * 整批规则数上限（条，含本值）；超过整批拒绝，不截断后段规则。
     *
     * 锚点：同域冲突裁决件 `app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt:93`
     * 的 `ReplaceRuleArbiterLimits.MAX_RULE_COUNT = 50`；本件同档取 50，保证展示分组与裁决执行队列的规则口径一致。
     */
    const val MAX_RULE_COUNT: Int = 50

    /**
     * 分组数上限（组，含本值）；超过整批拒绝，不静默折叠后段组。
     *
     * 兜底说明：规格切片与同域既有件（[ReplaceRuleConflictState] / [ReplaceOrderState] / [ReplacePreviewResolver] /
     * [ReplaceBatchPlanner]）均未给「规则分组折叠」的组数条目；此处兜底取 20——分组行与规则行同屏并列，
     * 组数过高会把一级折叠树撑成长清单，20 组为有界展示负载。本上限只管展示分组折叠，与正则捕获组数
     * （`CaptureRefLimits.MAX_GROUP_COUNT`，属模板反向引用域）不是同一口径，互不借用。
     */
    const val MAX_GROUP_COUNT: Int = 20
}

/**
 * 分组折叠链路状态（sealed 两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplaceGroupFoldState {

    /** 规划完成的分组清单，按分组键字典序确定序排列；拒绝态记空清单。 */
    val groups: List<ReplaceFoldGroup>

    /**
     * 已规划：条目通过全部合法性校验，分组归并、组序与组内序排定，展开态随组携带。
     *
     * @property groups 排定后的折叠分组清单，按分组键字典序稳定排列
     * @property allExpanded 是否全部展开；清单为空时按真空真处理
     * @property allCollapsed 是否全部折叠；清单为空时按真空真处理
     */
    data class Planned(
        override val groups: List<ReplaceFoldGroup>,
        val allExpanded: Boolean,
        val allCollapsed: Boolean,
    ) : ReplaceGroupFoldState

    /**
     * 分组批非法拒绝：空白组键 / 重复组键 / 空组 / 超组数 / 超规则数 / 切换目标不明，带原因码与涉事组键交上层提示，
     * 不静默转空态或缓存兜底。
     *
     * @property reason 拒绝原因码
     * @property detail 人机可读的拒绝说明，列明涉事组键与实测数值
     * @property offendingGroupKey 触发拒绝的分组键；尚不可知时为 `null`
     */
    data class Rejected(
        val reason: ReplaceGroupFoldRejectReason,
        val detail: String,
        val offendingGroupKey: String? = null,
    ) : ReplaceGroupFoldState {
        override val groups: List<ReplaceFoldGroup> = emptyList()
    }
}

/**
 * 分组折叠链路事件（sealed 五类）；规划器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceGroupFoldEvent {

    /**
     * 提交一批分组条目：规划器当场完成空白键、重复键、空组、超组数与超规则数校验，并归并排定组序与组内序。
     *
     * @property entries 待折叠条目清单；只读入参，规划器绝不回写
     */
    data class EntriesSubmitted(
        val entries: List<ReplaceGroupFoldEntry>,
    ) : ReplaceGroupFoldEvent

    /** 全展开：把规划态下全部分组置为展开；本就全展开时确定无迁移。 */
    data object ExpandAll : ReplaceGroupFoldEvent

    /** 全折叠：把规划态下全部分组置为折叠；本就全折叠时确定无迁移。 */
    data object CollapseAll : ReplaceGroupFoldEvent

    /**
     * 切换单个分组展开态：命中组翻转展开 / 折叠；目标组键不存在时显式拒绝，不静默忽略。
     *
     * @property groupKey 待切换的分组键
     */
    data class ToggleGroup(
        val groupKey: String,
    ) : ReplaceGroupFoldEvent

    /** 退出折叠规划，回到空基线态。 */
    data object Reset : ReplaceGroupFoldEvent
}
