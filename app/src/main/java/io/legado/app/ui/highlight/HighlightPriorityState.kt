package io.legado.app.ui.highlight

/**
 * 规则作用域封闭枚举：规则在哪个展示面上参与裁决；枚举之外的作用域标签一律拒绝，不静默兜底。
 *
 * 为什么存在：同一套高亮规则可能挂在阅读页正文、检索结果列表或笔记面板上，跨作用域的规则
 * 不应互相压制；把合法作用域钉进封闭枚举，序列化层归一时越界标签直接落拒绝，避免裸字符串
 * 导致「别处的规则压到本处」。
 */
enum class HighlightPriorityScope(
    /** 作用域持久化 / 传输用标签，与规则记录里存的字符串一一对应。 */
    val label: String,
) {
    /** 阅读页正文：选区与落档区间所在的阅读面。 */
    READER_PAGE("reader_page"),

    /** 检索结果列表：检索跳转命中条目的展示面。 */
    SEARCH_RESULT("search_result"),

    /** 笔记 / 标签面板：归类视图里规则条目的展示面。 */
    NOTE_PANEL("note_panel");

    companion object {
        /** 按标签反查作用域；标签不在封闭集内返回 null，不做默认兜底。 */
        fun fromLabel(label: String): HighlightPriorityScope? =
            entries.firstOrNull { it.label == label }
    }
}

/**
 * 同优先级并列裁决策略；策略必须由调用方显式传入，裁决器不替调用方臆断默认档。
 *
 * 为什么存在：两条规则优先级相同时谁生效没有唯一正确答案，必须把选择权留在调用方；
 * 裁决器只按本枚举三档之一执行，未传策略时整轮拒绝，不在内部藏一条「默认后者赢」的暗规则。
 */
enum class HighlightTieStrategy {
    /** 同优先级时输入规则列表中靠后的规则生效（后者压前者）。 */
    LAST_WINS,

    /** 同优先级时输入规则列表中靠前的规则生效（先到先得）。 */
    FIRST_WINS,

    /** 同优先级不臆断：并列规则原样回报明细并置并列标记，由上层决定如何展示。 */
    TIE_REPORT,
}

/**
 * 一条可参与裁决的高亮规则：键、优先级数值、作用域标签与启用位。
 *
 * 为什么存在：规则导入导出（[HighlightRuleTransferMachine]）负责规则模型校验与令牌摘要，
 * 本件只承接「一轮已落库规则在多个命中处谁生效」的裁决输入；规则本身不持有区间，区间解析归
 * [HighlightSpanResolver]，标签归类归 [HighlightTagBinding]。
 *
 * @property key 规则稳定标识；同一规则集内不允许重复，空白 / 纯空白键整轮拒绝。
 * @property priority 优先级数值，数值大者生效；NaN / 正无穷 / 负无穷整轮拒绝。
 * @property scope 作用域标签，须落在 [HighlightPriorityScope] 封闭集内；作用域不匹配的规则在对应命中处不参与裁决。
 * @property enabled 是否启用；未启用规则不参与任何命中处裁决，也不计入被压制清单。
 */
data class HighlightPriorityRule(
    val key: String,
    val priority: Double,
    val scope: String,
    val enabled: Boolean,
)

/**
 * 一处同时被若干规则命中的位置：同一处（章节 / 偏移由调用方定位）被哪些规则命中。
 *
 * 为什么存在：区间检索与落档只回答「这段文本落了哪条规则」，本件回答「在这一处多条命中之间
 * 谁压谁」；命中处本身不解析区间边界，边界合法性由 [HighlightSpanResolver] 先行保证。
 *
 * @property siteKey 命中处稳定标识（调用方给定，如章节下标 + 起止偏移）；同一处只建一条。
 * @property scope 该处所在展示面的作用域标签，须落在 [HighlightPriorityScope] 封闭集内。
 * @property matchedRuleKeys 该处命中的规则键原始清单；是否参与裁决由裁决器按启用位 / 作用域 / 规则集逐条过滤。
 */
data class HighlightPriorityHitSite(
    val siteKey: String,
    val scope: String,
    val matchedRuleKeys: List<String>,
)

/** 裁决拒绝原因；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。 */
enum class HighlightPriorityRejectReason {
    /** 规则集为空：没有任何规则可参与裁决。 */
    EMPTY_RULE_SET,

    /** 规则键空白：规则集内存在空白 / 纯空白键。 */
    EMPTY_RULE_KEY,

    /** 规则键重复：同一键在规则集内出现多次。 */
    DUPLICATE_RULE_KEY,

    /** 优先级非有限：存在 NaN / 正无穷 / 负无穷优先级。 */
    NON_FINITE_PRIORITY,

    /** 作用域未知：规则或命中处标签不在 [HighlightPriorityScope] 封闭集内。 */
    UNKNOWN_SCOPE,

    /** 并列未给裁决策略：同优先级并列场景下调用方未显式传入 [HighlightTieStrategy]。 */
    MISSING_TIE_STRATEGY,

    /** 规则数超上限：规则条数超过 [HighlightPriorityLimits.MAX_RULES]。 */
    RULE_SET_TOO_LARGE,

    /** 冲突处超上限：命中处数超过 [HighlightPriorityLimits.MAX_CONFLICT_SITES]。 */
    TOO_MANY_CONFLICT_SITES,
}

/**
 * 裁决阈值集中处：规则数上限、冲突处上限集中在此定义，禁在裁决器内散落魔法数。
 *
 * 兜底口径：`docs/落文-规格切片/` 各切片与 `docs/落文-规矩总纲.md` 均未单列高亮规则条数上限
 * 与同时命中处上限；规则数对齐同域 [HighlightRuleTransferMachine.MAX_ENTRIES] 的 200 条量级，
 * 冲突处对齐 [HighlightHitResolver.MAX_HITS] 的 200 条量级，超出整次裁决拒绝，避免面板被海量命中撑爆。
 */
object HighlightPriorityLimits {
    /** 参与一次裁决的规则条数上限（兜底：规格无条目；对齐 HighlightRuleTransferMachine.MAX_ENTRIES=200）。 */
    const val MAX_RULES: Int = 200

    /** 一次裁决纳入的冲突处上限（兜底：规格无条目；对齐 HighlightHitResolver.MAX_HITS=200）。 */
    const val MAX_CONFLICT_SITES: Int = 200
}

/**
 * 优先级裁决状态机事件；消费方把一轮规则集与命中集归一成事件后交给 resolver 收敛，
 * 状态机本身不监听规则编辑与选区变化。
 */
sealed interface HighlightPriorityEvent {

    /** 提交一轮规则集与命中集；resolver 据此逐处校验并裁决。 */
    data class RulesetProvided(
        /** 本轮待裁规则；启用位 / 作用域 / 合法性由 resolver 校验。 */
        val rules: List<HighlightPriorityRule>,
        /** 本轮待裁命中处；每处命中的规则键由 resolver 逐条过滤与裁决。 */
        val sites: List<HighlightPriorityHitSite>,
        /** 同优先级并列策略；null 表示未给策略，整轮落 [HighlightPriorityRejectReason.MISSING_TIE_STRATEGY]。 */
        val tieStrategy: HighlightTieStrategy?,
    ) : HighlightPriorityEvent
}

/**
 * 单处裁决结果：该处哪条规则生效、哪些规则被压制、是否并列。
 *
 * @property siteKey 命中处稳定标识，与输入 [HighlightPriorityHitSite.siteKey] 一致。
 * @property effectiveRuleKey 生效规则键；[tieReported] 为真或该处无任何可参与规则时为空串。
 * @property suppressedRuleKeys 被压制规则键列表，按规则键字典序稳定排列，不依赖 hash 遍历序。
 * @property tieRuleKeys 同优先级并列规则键列表（仅 TIE_REPORT 命中并列时非空）；其余策略下为空表，按键字典序排列。
 * @property tieReported 该处是否出现未分高下的并列并被策略如实回报。
 */
data class HighlightPriorityOutcome(
    val siteKey: String,
    val effectiveRuleKey: String,
    val suppressedRuleKeys: List<String>,
    val tieRuleKeys: List<String>,
    val tieReported: Boolean,
)

/**
 * 规则优先级裁决状态机的全部状态；消费方必须穷尽分支，禁漏分支后回退默认值。
 *
 * 生命周期：事件 [HighlightPriorityEvent.RulesetProvided] 进入后由 resolver 纯函数直接出终态
 * （[Adjudicated] / [Rejected]）；本件不设过渡态，异步编排占位由外层承担。
 */
sealed interface HighlightPriorityState {

    /** 已裁决：每个纳入裁决的命中处都定出了生效规则键，被压制规则键逐处列清。 */
    data class Adjudicated(
        /** 逐处裁决结果；按生效规则键、再按处标识稳定排序，不依赖 hash 遍历序。 */
        val outcomes: List<HighlightPriorityOutcome>,
        /** 冲突处总数：参与规则 ≥2 条、发生过压制或并列的命中处数。 */
        val conflictSiteCount: Int,
        /** 是否存在同优先级并列：任一命中处出现未分高下的并列即置真。 */
        val hasTie: Boolean,
    ) : HighlightPriorityState

    /** 拒绝：规则集 / 命中处 / 策略任一合法性不通过，带原因与人读明细，不回退默认裁决。 */
    data class Rejected(
        /** 失败归类。 */
        val reason: HighlightPriorityRejectReason,
        /** 人读明细，记录失败时的具体取值，供提示与日志。 */
        val detail: String,
    ) : HighlightPriorityState
}
