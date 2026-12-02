package io.legado.app.ui.replace

/**
 * 落文 · 替换规则冲突裁决与执行顺序状态机：规则模型、冲突模型、sealed 状态与事件、集中阈值定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：多条替换规则作用于同一批正文时，需要在「按序号升序执行 → 命中区间重叠谁优先 → 禁用 / 空串 / 超量 / 环替换」
 * 之间给出可穷尽的出口。若用一个有序列表加可空冲突串兜底，边界会藏进可空字段；本件把每个出口钉成 sealed 分支，
 * 执行序、冲突对清单、环替换标注随状态携带，消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；裁决与迁移规则见 [ReplaceRuleArbiter]。
 * 替换预览的渲染与高亮归 WB06（ReplacePreviewState / ReplacePreviewReducer），本件不引用其符号。
 */

/**
 * 待裁决规则的纯数据镜像：只携带裁决所需字段，不绑定实体、视图或平台类型。
 *
 * @property seq 规则序号：执行优先级，序号小者先执行；同序号按输入先后稳定排序
 * @property pattern 匹配串：字面扫描对象；空白规则在裁决期显式拒绝
 * @property replacement 替换串：仅随规则回挂供环替换判定，裁决件不执行替换
 * @property enabled 是否启用；禁用规则不参与执行序，也不参与冲突比对与冲突上报
 */
data class ReplaceRuleCandidate(
    val seq: Int,
    val pattern: String,
    val replacement: String,
    val enabled: Boolean,
)

/**
 * 单条规则在正文中的一段命中区间（字符下标，end 不含）。
 *
 * @property ruleSeq 命中规则的序号，回挂归属
 * @property start 起始下标（含）
 * @property end 结束下标（不含），与 [start] 之差即命中字面长度
 */
data class RuleHitInterval(
    val ruleSeq: Int,
    val start: Int,
    val end: Int,
)

/**
 * 两条规则命中区间重叠形成的冲突对；序号小者为优先方，冲突必须显式记录，不静默丢弃。
 *
 * @property winnerSeq 优先执行方：序号较小的规则
 * @property loserSeq 被让位方：序号较大的规则
 * @property overlapStart 重叠段起始下标（含）
 * @property overlapEnd 重叠段结束下标（不含）
 */
data class RuleConflict(
    val winnerSeq: Int,
    val loserSeq: Int,
    val overlapStart: Int,
    val overlapEnd: Int,
)

/**
 * 成对环替换风险标注：A 把 X 换成 Y，B 又把 Y 换回 X，成对往返；只标注不执行。
 *
 * @property firstSeq 环中第一条规则序号
 * @property secondSeq 环中第二条规则序号
 * @property firstPattern 第一条规则的匹配串
 * @property secondPattern 第二条规则的匹配串
 */
data class ReplaceRuleCycle(
    val firstSeq: Int,
    val secondSeq: Int,
    val firstPattern: String,
    val secondPattern: String,
)

/**
 * 规则被显式拒绝的原因码；与 sealed 拒绝分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class RuleRejectReason {
    /** 匹配串为空白：无扫描对象，不发起裁决。 */
    EMPTY_PATTERN,
}

/**
 * 裁决链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceRuleArbiterLimits {

    /**
     * 单批参与裁决的规则数上限（条，含本值）；超过后只保留前段并回传真实总数。
     *
     * 兜底说明：规格切片未给替换规则批量上限，此处兜底取 50；规则列表为有界执行队列，
     * 超量规则只计数不纳入执行序，避免一屏规则把裁决与后续替换留痕撑爆。取值与内核留痕
     * 上限同档：`core/src/main/java/io/legado/app/core/rule/CleanRuleMatcher.kt:31`
     * 的 `TRACE_LIMIT = 50`。
     */
    const val MAX_RULE_COUNT: Int = 50
}

/**
 * 裁决链路状态（sealed 五态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplaceRuleConflictState {

    /** 执行序：可执行规则的序号列表，按序号升序、同序号按输入先后稳定排列；拒绝态记空序。 */
    val executionOrder: List<Int>

    /**
     * 已排序：规则通过合法性校验、禁用规则已剔除，按序号升序排定执行序；本态不展开命中区间比对，
     * 供只需要执行序、不需要冲突结论的调用方使用。
     *
     * @property executionOrder 排定后的执行序
     * @property retained 进入执行序的规则镜像（按执行序排列）
     */
    data class Ordered(
        override val executionOrder: List<Int>,
        val retained: List<ReplaceRuleCandidate>,
    ) : ReplaceRuleConflictState

    /**
     * 无冲突：启用规则的命中区间两两不相交，执行序确定；环替换风险随态标注。
     *
     * @property executionOrder 执行序（环替换成员已剔除，不执行）
     * @property hits 各规则命中区间快照，按规则序号与正文先后排列
     * @property cycles 成对环替换风险标注清单；只标注，不纳入执行序
     */
    data class NoConflict(
        override val executionOrder: List<Int>,
        val hits: List<RuleHitInterval>,
        val cycles: List<ReplaceRuleCycle>,
    ) : ReplaceRuleConflictState

    /**
     * 有冲突：存在跨规则命中区间重叠；冲突对清单显式记录优先方与让位方，不静默丢弃。
     *
     * @property executionOrder 执行序（环替换成员已剔除，不执行）
     * @property conflicts 冲突对清单，按优先方序号、重叠段起始排列
     * @property cycles 成对环替换风险标注清单；只标注，不纳入执行序
     */
    data class Conflicted(
        override val executionOrder: List<Int>,
        val conflicts: List<RuleConflict>,
        val cycles: List<ReplaceRuleCycle>,
    ) : ReplaceRuleConflictState

    /**
     * 规则非法拒绝：匹配串空白等非法输入，带原因码交上层提示，不静默转空态或缓存兜底。
     *
     * @property rule 触发拒绝的规则；规则尚不可知时为 `null`
     * @property reason 拒绝原因码
     */
    data class Rejected(
        val rule: ReplaceRuleCandidate?,
        val reason: RuleRejectReason,
    ) : ReplaceRuleConflictState {
        override val executionOrder: List<Int> = emptyList()
    }

    /**
     * 超限截断：规则数超 [ReplaceRuleArbiterLimits.MAX_RULE_COUNT]；[retained] 仅保留前段，
     * [totalCount] 为真实规则总数，截断已显式标记，不静默丢候选。
     *
     * @property totalCount 提交规则真实总数
     * @property retained 截断后保留的前段规则
     * @property executionOrder 保留规则排定后的执行序
     */
    data class Truncated(
        val totalCount: Int,
        val retained: List<ReplaceRuleCandidate>,
        override val executionOrder: List<Int>,
    ) : ReplaceRuleConflictState
}

/**
 * 裁决链路事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceRuleArbiterEvent {

    /**
     * 提交一批规则并对正文展开裁决：归约器当场完成校验、排序、区间比对与环替换标注。
     *
     * @property rules 待裁决规则列表；只读入参，归约器绝不回写
     * @property text 比对用正文；只读入参，归约器绝不回写
     */
    data class RulesSubmitted(
        val rules: List<ReplaceRuleCandidate>,
        val text: String,
    ) : ReplaceRuleArbiterEvent

    /** 退出裁决，回到空基线态。 */
    data object Reset : ReplaceRuleArbiterEvent
}
