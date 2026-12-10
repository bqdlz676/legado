package io.legado.app.ui.replace

/**
 * 落文 · 多规则命中预览状态机：规则镜像、命中区间、冲突对、sealed 状态与集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：规则编辑 / 批量预览期需要在「一批规则作用于同一段正文」时，当场给出三类留痕——
 * 各规则命中区间（回挂规则序号）、按保留命中展开后的替换后文本、跨规则区间重叠的冲突对。
 * 若用一个可空替换串加可空冲突列表兜底，空正文 / 空规则集 / 空白模式 / 零命中 / 命中超限 /
 * 反向引用不可解析这些边界会藏进可空字段；本件把每个出口钉成 sealed 分支，命中、替换后文本、
 * 冲突对与拒绝原因随状态携带，消费方按态穷尽分支，禁 `null` 兜底、禁静默降级、禁静默截断后段。
 *
 * 〔分工〕本件只定义模型、状态与阈值；扫描、引用校验、重叠裁决与替换文本展开见 [ReplacePreviewResolver]。
 * 单规则预览归类（Idle / Awaiting / Previewing 等事件机）归 WB06 [ReplacePreviewState] /
 * [ReplacePreviewReducer]；规则执行序与环替换标注归 [ReplaceRuleArbiter]；跨章批量切块与回滚归
 * [ReplaceBatchPlanner]；依赖拓扑排序归 [ReplaceOrderPlanner]；正文真实替换执行归内核
 * `core/rule/CleanRuleMatcher.kt`。本件不编译 JS、不接 Compose、不读写持久化。
 */

/**
 * 参与预览的一条规则：纯数据镜像，只携带命中预览所需字段，不绑定实体、视图或平台类型。
 *
 * @property seq 规则序号：同优先级重叠裁决时取序号小者；同时用于冲突对与命中区间回挂归属
 * @property pattern 规则模式：正则模式或字面串；空白模式在解析期显式拒绝
 * @property replacement 替换串；正则规则内的 `$n` / `${n}` 按捕获组展开，字面规则按原样保留
 * @property priority 重叠裁决权重：数值大者在区间重叠时优先保留；合法区间见 [ReplacePreviewHitLimits]
 * @property isRegex `true` 按正则扫描并校验反向引用；`false` 按纯字面串扫描，元字符按普通字符
 */
data class ReplacePreviewHitRule(
    val seq: Int,
    val pattern: String,
    val replacement: String,
    val priority: Int,
    val isRegex: Boolean = false,
)

/**
 * 一条被保留命中的区间切片：在预览正文中的起止下标、命中原文与该段展开后的替换文本。
 *
 * @property ruleSeq 命中规则的序号，回挂归属
 * @property start 命中段起始下标（含），按字符计
 * @property end 命中段结束下标（不含），与 [start] 之差即命中字面长度
 * @property matchedText 命中原文片段；原样保留换行、全半角与代理对，不做归一
 * @property replacedText 该段按 [ReplacePreviewHitRule.replacement] 展开后的文本；未被保留的让位命中不在此列
 */
data class ReplacePreviewHitInterval(
    val ruleSeq: Int,
    val start: Int,
    val end: Int,
    val matchedText: String,
    val replacedText: String,
)

/**
 * 两条规则命中区间重叠形成的冲突对；显式记录优先方与让位方，不静默丢弃。
 *
 * 裁决口径：优先级高者为优先方；同优先级取序号小者；被压方记入 [loserSeq]，其命中不进入替换后文本。
 *
 * @property winnerSeq 优先保留方规则序号
 * @property loserSeq 被让位方规则序号
 * @property overlapStart 重叠段起始下标（含）
 * @property overlapEnd 重叠段结束下标（不含）
 */
data class ReplacePreviewConflictPair(
    val winnerSeq: Int,
    val loserSeq: Int,
    val overlapStart: Int,
    val overlapEnd: Int,
)

/**
 * 预览被显式拒绝的原因码；与 [ReplacePreviewHitState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜状态。
 */
enum class ReplacePreviewRejectReason {

    /** 正文为空：无扫描对象，不发起预览。 */
    EMPTY_TEXT,

    /** 规则列表为空：没有可执行的预览规则。 */
    EMPTY_RULE_SET,

    /** 规则条数超 [ReplacePreviewHitLimits.MAX_RULE_COUNT]：整批拒绝，不截断后段兜底。 */
    RULE_COUNT_EXCEEDED,

    /** 优先级越界：不在 [ReplacePreviewHitLimits.MIN_PRIORITY]..[ReplacePreviewHitLimits.MAX_PRIORITY] 区间内。 */
    ILLEGAL_PRIORITY,

    /** 规则模式为空白串：无扫描对象，不按字面空匹配兜底。 */
    BLANK_PATTERN,

    /** 正则模式编译失败：模式非法，不退回字面串匹配。 */
    INVALID_REGEX,

    /** 替换串反向引用不可解析：引用组号超过正则捕获组数，运行期无法取组。 */
    UNRESOLVABLE_BACKREF,

    /** 全部合法规则零命中：进空态提示，不伪装成命中，也不回退模糊匹配。 */
    NO_MATCH,

    /** 命中总数超扫描上限：显式拒绝并记真实总数，不静默截断前段留痕。 */
    HIT_LIMIT_EXCEEDED,
}

/**
 * 预览链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplacePreviewHitLimits {

    /**
     * 单批参与预览的规则数上限（条，含本值）。
     *
     * 口径锚定：同域冲突裁决件 `app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt:93`
     * 的 `ReplaceRuleArbiterLimits.MAX_RULE_COUNT = 50`；本件同档取 50，保证预览批与裁决批规则条数口径一致。
     */
    const val MAX_RULE_COUNT: Int = 50

    /**
     * 合法优先级下界（含本值）。
     *
     * 口径锚定：排序件 `app/src/main/java/io/legado/app/ui/replace/ReplaceOrderState.kt:102`
     * 的 `ReplaceOrderLimits.MIN_PRIORITY = 0`；本件重叠裁决沿用同一区间。
     */
    const val MIN_PRIORITY: Int = 0

    /**
     * 合法优先级上界（含本值）。
     *
     * 口径锚定：排序件 `app/src/main/java/io/legado/app/ui/replace/ReplaceOrderState.kt:111`
     * 的 `ReplaceOrderLimits.MAX_PRIORITY = 100`；越界整批拒绝，不在内部夹到边界值兜底。
     */
    const val MAX_PRIORITY: Int = 100

    /**
     * 命中段扫描展开上限（段数，含本值）；超过后整批落拒绝态并回传真实总数。
     *
     * 口径锚定：单规则预览件 `app/src/main/java/io/legado/app/ui/replace/ReplacePreviewState.kt:78`
     * 的 `ReplacePreviewLimits.MAX_PREVIEW_HITS = 50`；本件多规则预览沿用同档，避免两套命中上限口径。
     */
    const val MAX_PREVIEW_HITS: Int = 50
}

/**
 * 预览链路状态（sealed 两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplacePreviewHitState {

    /**
     * 预览成功：规则通过合法性校验，命中区间、替换后文本与冲突对随态携带。
     *
     * @property hits 被保留命中的区间切片，按正文先后顺序排列；让位规则的命中不在此列
     * @property replacedText 按保留命中在正文上展开后的全文；未命中片段原样保留
     * @property conflicts 跨规则重叠冲突对清单，按优先方序号、重叠段起始排列
     * @property totalHits 扫描到的真实命中总数（含被压让位命中）；与 [hits] 长度不一致即发生过重叠裁决
     */
    data class Previewed(
        val hits: List<ReplacePreviewHitInterval>,
        val replacedText: String,
        val conflicts: List<ReplacePreviewConflictPair>,
        val totalHits: Int,
    ) : ReplacePreviewHitState

    /**
     * 显式拒绝：任一前置闸命中即整批拒绝，带原因码与明细交上层提示，不静默转空态或缓存兜底。
     *
     * @property reason 拒绝原因码，与 [ReplacePreviewRejectReason] 一一对应
     * @property detail 人机可读的拒绝说明，列明涉事规则序号与实测数值
     * @property offendingSeq 触发拒绝的规则序号；规则尚不可知（如空正文 / 空规则集）时为 `null`
     */
    data class Rejected(
        val reason: ReplacePreviewRejectReason,
        val detail: String,
        val offendingSeq: Int? = null,
    ) : ReplacePreviewHitState
}
